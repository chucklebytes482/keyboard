#!/usr/bin/env python3
"""Render @Preview Compose asli via Android CLI (`android preview`) ke bundel preview-dist.

Dipanggil workflow preview-sync (manual). Selalu keluar 0: kegagalan mesin render
tidak boleh menggagalkan bundel web interaktif (fallback). Hasil ditulis ke
<dist>/compose-previews/ (PNG + component-tree JSON) dan ringkasan
<dist>/compose-previews.json untuk digabung ke manifest schema v2.
"""
import hashlib
import json
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DIST = ROOT / "preview" / "dist"
OUT_DIR = DIST / "compose-previews"
SUMMARY = DIST / "compose-previews.json"


def discover_previews() -> list[str]:
    """FQN preview dari sumber: package + <File>Kt.<fun> untuk tiap @Preview."""
    fqns = []
    src = ROOT / "app" / "src" / "main" / "java"
    for kt in sorted(src.rglob("*.kt")):
        text = kt.read_text(encoding="utf-8", errors="ignore")
        if "@Preview" not in text:
            continue
        pkg = re.search(r"^package\s+([\w.`]+)", text, re.M)
        if not pkg:
            continue
        package = pkg.group(1).replace("`", "")
        for m in re.finditer(r"@Preview\b[^\n]*\n(?:\s*@\w+[^\n]*\n)*\s*(?:private\s+|internal\s+)?fun\s+(\w+)\s*\(", text):
            fqns.append(f"{package}.{kt.stem}Kt.{m.group(1)}")
    return fqns


def write_summary(status: str, previews: list, detail: str = "") -> None:
    DIST.mkdir(parents=True, exist_ok=True)
    SUMMARY.write_text(json.dumps(
        {"status": status, "detail": detail, "previews": previews}, indent=2) + "\n",
        encoding="utf-8")
    print(f"compose-previews: {status} ({len(previews)} preview) {detail}")


def main() -> int:
    fqns = discover_previews()
    if not fqns:
        write_summary("no-previews", [], "tidak ada @Preview di app/src/main")
        return 0
    android = shutil.which("android")
    if not android:
        write_summary("unavailable", [], "Android CLI tidak terpasang")
        return 0
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    cmd = [android, "preview", "render", ":app", "--component-tree",
           "--format=json", f"--output={OUT_DIR}"]
    for fqn in fqns:
        cmd.append(f"--fqn={fqn}")
    try:
        proc = subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True, timeout=900)
    except Exception as e:  # fallback: bundel web tetap terbit
        write_summary("failed", [], str(e)[:300])
        return 0
    if proc.returncode != 0:
        write_summary("failed", [], (proc.stderr or proc.stdout)[-300:])
        return 0
    previews = []
    for fqn in fqns:
        name = fqn.rsplit(".", 1)[-1]
        png = next((p for p in sorted(OUT_DIR.rglob("*.png")) if name in p.name), None)
        tree = next((p for p in sorted(OUT_DIR.rglob("*.json")) if name in p.name), None)
        if png is None:
            continue
        previews.append({
            "fqn": fqn,
            "name": name,
            "png": png.relative_to(DIST).as_posix(),
            "componentTree": tree.relative_to(DIST).as_posix() if tree else "",
            "sha256": hashlib.sha256(png.read_bytes()).hexdigest(),
        })
    write_summary("ok" if previews else "failed", previews,
                  "" if previews else "render selesai tanpa PNG yang cocok")
    return 0


if __name__ == "__main__":
    sys.exit(main())
