package com.framecraft.core.editor

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.HardwareBuffer
import android.media.ImageReader

/**
 * High-speed cached GPU film pipeline using AGSL RuntimeShader (Android 13+ / API 33).
 * Caches compiled RuntimeShader, HardwareRenderer, RenderNode, and ImageReader per resolution
 * so interactive Adjust/Effects slider drags run in a few milliseconds without recompiling shaders!
 * Uses Bitmap.wrapHardwareBuffer() + copy() for safe Mali/Adreno/Tensor AFBC readback.
 */
object AgslFilmRenderer {
    private const val FILM_SHADER_SRC = """
        uniform shader src;
        uniform shader lutTex;
        uniform float hasLut;
        uniform float lutSize;
        uniform float lutIntensity;
        uniform float hasLookMix;
        uniform float lookIntensity;
        uniform float2 imgSize;
        uniform float exposure;
        uniform float contrast;
        uniform float highlights;
        uniform float shadows;
        uniform float whites;
        uniform float blacks;
        uniform float fade;
        uniform float temperature;
        uniform float tint;
        uniform float saturation;
        uniform float grain;
        uniform float halation;
        uniform float glow;
        uniform float lightLeak;
        uniform float vignette;
        uniform float scratches;
        uniform float dust;
        uniform float monochrome;

        float hash11(float p) {
            p = fract(p * 0.1031);
            p *= p + 33.33;
            p *= p + p;
            return fract(p);
        }

        float hash21(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float scratchLine(float2 uv, float seed, float strength) {
            float xPos = hash11(seed * 17.31 + 3.7) * 0.86 + 0.07;
            float wobble = sin(uv.y * (7.0 + seed * 3.1) + seed * 2.4) * 0.0012;
            float dist = abs(uv.x - (xPos + wobble));
            float width = 0.00075 + 0.00055 * hash11(seed * 9.2 + 1.1);
            float line = 1.0 - smoothstep(width * 0.25, width, dist);
            float seg = smoothstep(0.32, 0.72, sin(uv.y * (4.2 + seed * 2.7) + seed * 5.3) * 0.5 + 0.5);
            float visible = step(0.12 + seed * 0.20, strength);
            return line * seg * visible * (0.45 + 0.35 * hash11(seed * 4.1 + 0.8));
        }

        float dustLayer(float2 uv, float scale, float aspect, float seed, float density) {
            float2 p = uv * float2(scale * aspect, scale);
            float2 cell = floor(p);
            float2 f = fract(p) - 0.5;
            float r = hash21(cell + seed);
            float present = step(1.0 - density, r);
            float2 jitter = (float2(hash21(cell + seed + 13.1), hash21(cell + seed + 29.7)) - 0.5) * 0.62;
            float rad = mix(0.032, 0.10, hash21(cell + seed + 7.3));
            float d = length(f - jitter);
            return present * (1.0 - smoothstep(rad * 0.35, rad, d));
        }

        float3 sample3DLut(float3 c) {
            float maxIdx = lutSize - 1.0;
            float bSlice = clamp(c.b, 0.0, 1.0) * maxIdx;
            float b0 = floor(bSlice);
            float b1 = min(b0 + 1.0, maxIdx);
            float fracB = bSlice - b0;
            float r = clamp(c.r, 0.0, 1.0) * maxIdx + 0.5;
            float g = clamp(c.g, 0.0, 1.0) * maxIdx + 0.5;
            float3 col0 = lutTex.eval(float2(b0 * lutSize + r, g)).rgb;
            float3 col1 = lutTex.eval(float2(b1 * lutSize + r, g)).rgb;
            return mix(col0, col1, fracB);
        }

        half4 main(float2 coord) {
            half4 base = src.eval(coord);
            float3 orig = float3(base.rgb);
            float3 c = orig;

            c *= pow(2.0, exposure * 1.4);

            c.r += temperature * 0.14 + tint * 0.05;
            c.g += -tint * 0.08;
            c.b += -temperature * 0.14 + tint * 0.05;

            float lum = dot(c, float3(0.2126, 0.7152, 0.0722));
            float hiMask = smoothstep(0.45, 1.0, lum);
            float shMask = 1.0 - smoothstep(0.0, 0.55, lum);
            c += highlights * 0.25 * hiMask;
            c += shadows * 0.28 * shMask;
            c += whites * 0.18 * smoothstep(0.75, 1.0, lum);
            c += blacks * 0.18 * (1.0 - smoothstep(0.0, 0.25, lum));

            float ct = 1.0 + contrast * 0.65;
            c = (c - 0.5) * ct + 0.5;
            c = mix(c, c * 0.88 + 0.09, clamp(fade, 0.0, 1.0));

            lum = dot(c, float3(0.2126, 0.7152, 0.0722));
            float satFactor = monochrome > 0.5 ? 0.0 : (1.0 + saturation);
            c = mix(float3(lum), c, max(satFactor, 0.0));
            c = clamp(c, 0.0, 1.0);

            if (hasLut > 0.5) {
                float3 lutCol = sample3DLut(c);
                c = mix(c, lutCol, clamp(lutIntensity, 0.0, 1.0));
            }

            float2 safeSize = max(imgSize, float2(1.0, 1.0));
            float minDim = max(min(safeSize.x, safeSize.y), 1.0);
            float2 uv = coord / safeSize;

            if (halation > 0.001 || glow > 0.001) {
                float stepPx = max(minDim * 0.0045, 1.0);
                float diagPx = stepPx * 1.65;
                float3 blur = (
                    float3(src.eval(coord + float2(stepPx, 0.0)).rgb) +
                    float3(src.eval(coord - float2(stepPx, 0.0)).rgb) +
                    float3(src.eval(coord + float2(0.0, stepPx)).rgb) +
                    float3(src.eval(coord - float2(0.0, stepPx)).rgb) +
                    float3(src.eval(coord + float2(diagPx, diagPx)).rgb) +
                    float3(src.eval(coord + float2(-diagPx, diagPx)).rgb) +
                    float3(src.eval(coord + float2(diagPx, -diagPx)).rgb) +
                    float3(src.eval(coord + float2(-diagPx, -diagPx)).rgb)
                ) * 0.125;
                float bLum = dot(blur, float3(0.2126, 0.7152, 0.0722));
                float bright = smoothstep(0.62, 1.0, bLum);
                c += float3(1.0, 0.30, 0.10) * bright * halation * 0.42;
                c += blur * bright * glow * 0.35;
            }

            if (lightLeak > 0.001) {
                float primaryLeak = smoothstep(0.42, 1.0, uv.y) * smoothstep(0.0, 0.78, 1.0 - abs(uv.x - 0.30));
                float secondaryGlow = smoothstep(0.56, 1.0, uv.y) * smoothstep(0.0, 0.52, 1.0 - abs(uv.x - 0.12));
                float3 leakColor = mix(float3(0.95, 0.40, 0.11), float3(1.0, 0.68, 0.28), secondaryGlow);
                c += leakColor * (primaryLeak * 0.46 + secondaryGlow * 0.24) * lightLeak;
            }

            if (vignette > 0.001) {
                float d = length((uv - 0.5) * float2(1.15, 1.0));
                float vMask = smoothstep(0.32, 0.85, d);
                c *= 1.0 - vMask * vignette * 0.65;
            }

            if (grain > 0.001) {
                float2 grainUv = (coord / minDim) * 720.0;
                float n1 = hash21(floor(grainUv)) - 0.5;
                float n2 = hash21(floor(grainUv * 0.5) + 19.3) - 0.5;
                float n = (n1 * 0.70 + n2 * 0.30) * grain * 0.16;
                c += float3(n);
            }

            if (scratches > 0.001) {
                float sMask = scratchLine(uv, 0.0, scratches) +
                    scratchLine(uv, 1.0, scratches) +
                    scratchLine(uv, 2.0, scratches) +
                    scratchLine(uv, 3.0, scratches);
                c = mix(c, float3(0.95, 0.92, 0.88), clamp(sMask * scratches * 0.58, 0.0, 0.55));
            }

            if (dust > 0.001) {
                float aspect = safeSize.x / safeSize.y;
                float coarse = dustLayer(uv, 36.0, aspect, 5.1, 0.010 + dust * 0.028);
                float fine = dustLayer(uv, 74.0, aspect, 23.7, 0.014 + dust * 0.036);
                float dMask = clamp((coarse + fine * 0.75) * dust * 0.72, 0.0, 0.65);
                c = mix(c, float3(0.96, 0.94, 0.90), dMask);
            }

            if (hasLookMix > 0.5) {
                c = mix(orig, c, clamp(lookIntensity, 0.0, 1.0));
            }

            return half4(clamp(c, 0.0, 1.0), base.a);
        }
    """

    private val dummyLut: Bitmap by lazy { Bitmap.createBitmap(4, 2, Bitmap.Config.ARGB_8888) }
    private val compiledShader: RuntimeShader by lazy { RuntimeShader(FILM_SHADER_SRC) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Cached offscreen GPU pipeline (rebuilt only when dimensions change!)
    private var cachedW = 0
    private var cachedH = 0
    private var cachedReader: ImageReader? = null
    private var cachedRenderer: HardwareRenderer? = null
    private var cachedNode: RenderNode? = null

    // Cached source BitmapShader to avoid re-uploading unchanged proxy texture every slider tick
    private var cachedSrcRef: Bitmap? = null
    private var cachedSrcGen = -1
    private var cachedSrcShader: BitmapShader? = null

    private var cachedLutRef: CubeLutData? = null
    private var cachedLutBmp: Bitmap? = null
    private var cachedLutShader: BitmapShader? = null

    private fun ensurePipeline(w: Int, h: Int): Triple<ImageReader, HardwareRenderer, RenderNode> {
        val r = cachedReader
        val hr = cachedRenderer
        val rn = cachedNode
        if (cachedW == w && cachedH == h && r != null && hr != null && rn != null) {
            return Triple(r, hr, rn)
        }
        r?.close()
        hr?.destroy()
        val newReader = ImageReader.newInstance(
            w, h, PixelFormat.RGBA_8888, 2,
            HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT,
        )
        val newNode = RenderNode("FrameCraftFilmPass")
        val newRenderer = HardwareRenderer().apply {
            setSurface(newReader.surface)
            setContentRoot(newNode)
        }
        cachedW = w; cachedH = h
        cachedReader = newReader
        cachedRenderer = newRenderer
        cachedNode = newNode
        return Triple(newReader, newRenderer, newNode)
    }

    @Synchronized
    fun releaseCaches() {
        cachedReader?.close()
        cachedReader = null
        cachedRenderer?.destroy()
        cachedRenderer = null
        cachedNode = null
        cachedW = 0
        cachedH = 0
        cachedSrcRef = null
        cachedSrcGen = -1
        cachedSrcShader = null
        cachedLutRef = null
        cachedLutBmp?.let { if (it !== dummyLut) it.recycle() }
        cachedLutBmp = null
        cachedLutShader = null
    }

    @Synchronized
    fun render(source: Bitmap, recipe: EditRecipe, customLut: CubeLutData? = null): Bitmap {
        val noEdits = recipe.exposure == 0f && recipe.contrast == 0f && recipe.highlights == 0f &&
            recipe.shadows == 0f && recipe.whites == 0f && recipe.blacks == 0f &&
            recipe.fade == 0f && recipe.temperature == 0f && recipe.tint == 0f &&
            recipe.saturation == 0f && recipe.grain == 0f && recipe.halation == 0f &&
            recipe.glow == 0f && recipe.lightLeak == 0f && recipe.vignette == 0f &&
            recipe.scratches == 0f && recipe.dust == 0f && !recipe.monochrome
        if ((customLut == null && noEdits) ||
            (customLut == null && recipe.lookId != "original" && recipe.lookIntensity <= 0.001f) ||
            (customLut != null && noEdits && recipe.lookIntensity <= 0.001f)
        ) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val w = source.width.coerceAtLeast(1)
        val h = source.height.coerceAtLeast(1)
        val swSrc = if (source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false)
        } else source

        val srcShader = if (cachedSrcRef === swSrc && cachedSrcGen == swSrc.generationId && cachedSrcShader != null) {
            cachedSrcShader!!
        } else {
            BitmapShader(swSrc, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                if (swSrc === source) {
                    cachedSrcRef = swSrc
                    cachedSrcGen = swSrc.generationId
                    cachedSrcShader = it
                }
            }
        }

        val lutShader = if (cachedLutRef === customLut && cachedLutShader != null) {
            cachedLutShader!!
        } else {
            cachedLutBmp?.let { if (it !== dummyLut) it.recycle() }
            val newLutBmp = customLut?.toStripAtlasBitmap() ?: dummyLut
            cachedLutRef = customLut
            cachedLutBmp = newLutBmp
            BitmapShader(newLutBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                cachedLutShader = it
            }
        }

        val (reader, renderer, node) = ensurePipeline(w, h)
        try {
            val shader = compiledShader
            shader.setInputShader("src", srcShader)
            shader.setInputShader("lutTex", lutShader)
            shader.setFloatUniform("hasLut", if (customLut != null) 1f else 0f)
            shader.setFloatUniform("lutSize", (customLut?.size ?: 2).toFloat())
            shader.setFloatUniform("lutIntensity", recipe.lookIntensity)
            val useLookMix = customLut == null && recipe.lookId != "original"
            shader.setFloatUniform("hasLookMix", if (useLookMix) 1f else 0f)
            shader.setFloatUniform("lookIntensity", recipe.lookIntensity)
            shader.setFloatUniform("imgSize", w.toFloat(), h.toFloat())
            shader.setFloatUniform("exposure", recipe.exposure)
            shader.setFloatUniform("contrast", recipe.contrast)
            shader.setFloatUniform("highlights", recipe.highlights)
            shader.setFloatUniform("shadows", recipe.shadows)
            shader.setFloatUniform("whites", recipe.whites)
            shader.setFloatUniform("blacks", recipe.blacks)
            shader.setFloatUniform("fade", recipe.fade)
            shader.setFloatUniform("temperature", recipe.temperature)
            shader.setFloatUniform("tint", recipe.tint)
            shader.setFloatUniform("saturation", recipe.saturation)
            shader.setFloatUniform("grain", recipe.grain)
            shader.setFloatUniform("halation", recipe.halation)
            shader.setFloatUniform("glow", recipe.glow)
            shader.setFloatUniform("lightLeak", recipe.lightLeak)
            shader.setFloatUniform("vignette", recipe.vignette)
            shader.setFloatUniform("scratches", recipe.scratches)
            shader.setFloatUniform("dust", recipe.dust)
            shader.setFloatUniform("monochrome", if (recipe.monochrome) 1f else 0f)

            paint.shader = shader
            node.setPosition(0, 0, w, h)
            val canvas = node.beginRecording(w, h)
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            node.endRecording()

            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()

            val img = reader.acquireLatestImage()
                ?: return swSrc.copy(Bitmap.Config.ARGB_8888, false)
            return img.use { image ->
                val hwBuf = image.hardwareBuffer
                    ?: return@use swSrc.copy(Bitmap.Config.ARGB_8888, false)
                hwBuf.use { buf ->
                    val hwBmp = Bitmap.wrapHardwareBuffer(buf, ColorSpace.get(ColorSpace.Named.SRGB))
                        ?: return@use swSrc.copy(Bitmap.Config.ARGB_8888, false)
                    val swResult = hwBmp.copy(Bitmap.Config.ARGB_8888, false)
                    hwBmp.recycle()
                    swResult
                }
            }
        } finally {
            if (swSrc !== source) swSrc.recycle()
        }
    }
}
