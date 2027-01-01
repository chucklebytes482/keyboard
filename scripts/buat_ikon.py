#!/usr/bin/env python3
"""Salin ulang ikon launcher unik keyboard (glif Phosphor keyboard).

Sumber: plan/brand/assets/ikon/keyboard/ (dihasilkan
plan/brand/buat-ikon-aplikasi.py, aturan plan/stddev/06-ui.md §5):
ikon unik sesuai fungsi aplikasi, lapisan adaptif 432px, PNG legacy
48-192px, round = sama.

Butuh Pillow. Jalankan dari root repo (repo plan sejajar di ../plan,
atau set BRAND_ASSETS ke folder brand/assets):
    python3 scripts/buat_ikon.py
"""
import os
import shutil

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
ASSETS = os.path.join(
    os.environ.get("BRAND_ASSETS", os.path.join(ROOT, "..", "plan", "brand", "assets")),
    "ikon",
    "keyboard",
)


def main():
    res = os.path.join(ROOT, "app", "src", "main", "res")
    layers = {
        "icon-adaptive-bg.png": "ic_launcher_background.png",
        "icon-adaptive-fg.png": "ic_launcher_foreground.png",
        "icon-adaptive-mono.png": "ic_launcher_monochrome.png",
    }
    out_dir = os.path.join(res, "drawable-xxxhdpi")
    os.makedirs(out_dir, exist_ok=True)
    for src_name, dst_name in layers.items():
        shutil.copyfile(os.path.join(ASSETS, src_name), os.path.join(out_dir, dst_name))

    master = Image.open(os.path.join(ASSETS, "icon-master-1024.png")).convert("RGB")
    legacy = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    for dpi, px in legacy.items():
        icon = master.resize((px, px), Image.LANCZOS)
        for name in ("ic_launcher.png", "ic_launcher_round.png"):
            icon.save(os.path.join(res, f"mipmap-{dpi}", name))
    docs_icon = os.path.join(ROOT, "docs", "ikon.png")
    if os.path.exists(docs_icon):
        master.resize((512, 512), Image.LANCZOS).save(docs_icon)
    print("ok")


if __name__ == "__main__":
    main()
