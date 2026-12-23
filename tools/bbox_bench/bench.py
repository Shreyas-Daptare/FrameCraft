"""FrameCraft VLM Bounding-Box & Composition Prompt Benchmark (zero extra deps).

Reads API keys ONLY at runtime from the file pointed to by FRAMECRAFT_ENV_FILE (never prints or logs keys).
Tests Google AI Studio (Gemini), NVIDIA Build, and OpenCode Go on any local image(s).

Usage:
    python tools/bbox_bench/bench.py path/to/photo.jpg
    python tools/bbox_bench/bench.py --list-models
"""

from __future__ import annotations

import argparse
import base64
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

ENV_PATH = Path(os.environ.get("FRAMECRAFT_ENV_FILE", "")) if os.environ.get("FRAMECRAFT_ENV_FILE") else None

SYSTEM_PROMPT = """You are an expert photography composition coach.
Analyze the scene and propose 1 to 2 compelling tighter crop compositions inside the image.
Return STRICT JSON ONLY (no markdown fences, no commentary) matching:
{
  "crops": [
    {
      "label": "short subject title",
      "aspect_ratio": "3:4",
      "box_2d": [ymin, xmin, ymax, xmax],
      "composition_rule": "rule_of_thirds | leading_lines | natural_framing | symmetry | negative_space",
      "recommended_lens": "1x | 2x | 3x",
      "confidence": 0.0,
      "tip": "max 10 word coaching cue"
    }
  ]
}
Rules:
- box_2d uses normalized integers from 0 to 1000 (origin top-left).
- ymin < ymax and xmin < xmax.
- Crop must be meaningfully tighter than full frame (area between 10% and 85%).
- Match the requested aspect ratio closely.
"""


def load_keys(env_path: Path | None = ENV_PATH) -> dict[str, str]:
    keys: dict[str, str] = {}
    if env_path is None or not env_path.exists():
        return keys
    lines = [ln.strip() for ln in env_path.read_text(encoding="utf-8").splitlines() if ln.strip()]
    i = 0
    while i < len(lines) - 1:
        label = lines[i].lower()
        val = lines[i + 1]
        if "google" in label or "gemini" in label:
            keys["gemini"] = val
            i += 2
        elif "nvidia" in label:
            keys["nvidia"] = val
            i += 2
        elif "opencode" in label:
            keys["opencode"] = val
            i += 2
        else:
            i += 1
    return keys


def http_json(url: str, headers: dict[str, str], body: dict | None = None, timeout: int = 30) -> tuple[int, dict, float]:
    t0 = time.perf_counter()
    data = json.dumps(body).encode("utf-8") if body is not None else None
    req = urllib.request.Request(url, data=data, headers=headers, method="POST" if data is not None else "GET")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8", errors="replace")
            return resp.status, json.loads(raw), (time.perf_counter() - t0) * 1000.0
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", errors="replace")
        try:
            parsed = json.loads(raw)
        except Exception:
            parsed = {"raw_error": raw[:400]}
        return e.code, parsed, (time.perf_counter() - t0) * 1000.0
    except Exception as e:
        return 0, {"exception": str(e)}, (time.perf_counter() - t0) * 1000.0


def extract_json_object(text: str) -> dict | None:
    cleaned = re.sub(r"^```(?:json)?\s*|\s*```$", "", text.strip(), flags=re.IGNORECASE | re.MULTILINE)
    try:
        return json.loads(cleaned)
    except Exception:
        m = re.search(r"\{[\s\S]*\}", cleaned)
        if m:
            try:
                return json.loads(m.group(0))
            except Exception:
                return None
    return None


def validate_crops(parsed: dict | None) -> tuple[bool, str]:
    if not parsed or not isinstance(parsed.get("crops"), list) or not parsed["crops"]:
        return False, "no crops array"
    c = parsed["crops"][0]
    box = c.get("box_2d")
    if not isinstance(box, list) or len(box) != 4:
        return False, f"bad box_2d: {box}"
    ymin, xmin, ymax, xmax = box
    if not (0 <= ymin < ymax <= 1000 and 0 <= xmin < xmax <= 1000):
        return False, f"inverted/out-of-range: {box}"
    area = ((ymax - ymin) * (xmax - xmin)) / 1_000_000.0
    if area < 0.05 or area > 0.95:
        return False, f"suspicious area={area:.2%}: {box}"
    return True, f"box={box} area={area:.1%} lens={c.get('recommended_lens')} tip={c.get('tip')!r}"


def test_gemini(key: str, b64_img: str, mime: str, model: str) -> None:
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
    body = {
        "system_instruction": {"parts": [{"text": SYSTEM_PROMPT}]},
        "contents": [{
            "role": "user",
            "parts": [
                {"text": "Suggest the best 3:4 tighter crop composition. Available lens stops: 1x, 2x, 3x."},
                {"inline_data": {"mime_type": mime, "data": b64_img}},
            ],
        }],
        "generationConfig": {
            "responseMimeType": "application/json",
            "temperature": 0.2,
            "maxOutputTokens": 256,
        },
    }
    status, resp, ms = http_json(url, {"Content-Type": "application/json", "x-goog-api-key": key}, body)
    if status != 200:
        print(f"[Gemini {model}] HTTP {status} ({ms:.0f} ms): {str(resp)[:240]}")
        return
    txt = resp["candidates"][0]["content"]["parts"][0].get("text", "")
    usage = resp.get("usageMetadata", {})
    ok, msg = validate_crops(extract_json_object(txt))
    print(f"[Gemini {model}] OK={ok} {ms:.0f}ms in={usage.get('promptTokenCount')} out={usage.get('candidatesTokenCount')} | {msg}")


def test_openai_compat(name: str, base_url: str, key: str, model: str, b64_img: str, mime: str) -> None:
    url = base_url.rstrip("/") + "/chat/completions"
    headers = {"Content-Type": "application/json", "Authorization": f"Bearer {key}"}
    body = {
        "model": model,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {
                "role": "user",
                "content": [
                    {"type": "text", "text": "Suggest the best 3:4 tighter crop composition. Available lens stops: 1x, 2x, 3x."},
                    {"type": "image_url", "image_url": {"url": f"data:{mime};base64,{b64_img}"}},
                ],
            },
        ],
        "max_tokens": 256,
        "temperature": 0.2,
    }
    status, resp, ms = http_json(url, headers, body, timeout=45)
    if status != 200:
        print(f"[{name} {model}] HTTP {status} ({ms:.0f} ms): {str(resp)[:240]}")
        return
    txt = resp["choices"][0]["message"].get("content", "")
    usage = resp.get("usage", {})
    ok, msg = validate_crops(extract_json_object(txt))
    print(f"[{name} {model}] OK={ok} {ms:.0f}ms in={usage.get('prompt_tokens')} out={usage.get('completion_tokens')} | {msg}")


def list_models(keys: dict[str, str]) -> None:
    if "gemini" in keys:
        st, data, _ = http_json("https://generativelanguage.googleapis.com/v1beta/models", {"x-goog-api-key": keys["gemini"]})
        names = [m["name"].replace("models/", "") for m in data.get("models", []) if "flash" in m["name"].lower()][:12] if st == 200 else [f"HTTP {st}"]
        print("Gemini Flash models:", ", ".join(names))
    if "nvidia" in keys:
        st, data, _ = http_json("https://integrate.api.nvidia.com/v1/models", {"Authorization": f"Bearer {keys['nvidia']}"})
        names = [m["id"] for m in data.get("data", []) if any(k in m["id"].lower() for k in ("vl", "vision", "nemotron", "gemma", "qwen", "llama-4"))][:15] if st == 200 else [f"HTTP {st}"]
        print("NVIDIA vision-ish models:", ", ".join(names))
    if "opencode" in keys:
        st, data, _ = http_json("https://opencode.ai/inference/go/v1/models", {"Authorization": f"Bearer {keys['opencode']}"})
        names = [m["id"] for m in data.get("data", [])][:15] if st == 200 else [f"HTTP {st}"]
        print("OpenCode Go models:", ", ".join(names))


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("image", nargs="?", help="Path to local JPEG/PNG image")
    parser.add_argument("--list-models", action="store_true")
    parser.add_argument("--gemini-model", default="gemini-2.5-flash-lite")
    parser.add_argument("--nvidia-model", default="nvidia/nemotron-3.5-super-vl-free")
    args = parser.parse_args()

    keys = load_keys()
    print(f"Loaded provider keys: {sorted(keys.keys())}")
    if args.list_models or not args.image:
        list_models(keys)
        return 0

    img_path = Path(args.image)
    mime = "image/png" if img_path.suffix.lower() == ".png" else "image/jpeg"
    b64_img = base64.b64encode(img_path.read_bytes()).decode("ascii")
    if "gemini" in keys:
        test_gemini(keys["gemini"], b64_img, mime, args.gemini_model)
    if "nvidia" in keys:
        test_openai_compat("NVIDIA", "https://integrate.api.nvidia.com/v1", keys["nvidia"], args.nvidia_model, b64_img, mime)
    return 0


if __name__ == "__main__":
    sys.exit(main())
