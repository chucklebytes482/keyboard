#!/usr/bin/env python3
"""Bangun bundel preview screenshot statis (tanpa klik/JS) dari screenshot emulator.

Keluaran: index.html (katalog + inspektor statis + screenshot), screenshot.png,
catalog.json, manifest.json. Katalog dibaca dari preview/src/data/*Catalog.ts
(label/title) bila ada, selain itu judul bagian docs/panduan.id.md.
"""
import argparse, datetime, html, json, re, shutil
from pathlib import Path

def katalog(root: Path):
    items = []
    data = root / "preview/src/data"
    if data.is_dir():
        for p in sorted(data.glob("*Catalog.ts")):
            if "guide" in p.name.lower():
                continue
            for m in re.finditer(r"\b(?:label|title)\s*:\s*'([^']{2,80})'", p.read_text(encoding="utf-8", errors="ignore")):
                if m.group(1) not in items:
                    items.append(m.group(1))
    if not items:
        panduan = root / "docs/panduan.id.md"
        if panduan.is_file():
            for line in panduan.read_text(encoding="utf-8", errors="ignore").splitlines():
                m = re.match(r"##\s+(.+)", line)
                if m and m.group(1).strip() not in items:
                    items.append(m.group(1).strip())
    return items[:8]  # katalog ringkas: preview ringan

def bangun(root, screenshot, out, repo, sha, package):
    screenshot = Path(screenshot)
    if not screenshot.is_file() or screenshot.stat().st_size == 0:
        raise SystemExit(f"screenshot emulator tidak ada/kosong: {screenshot}")
    if screenshot.read_bytes()[:8] != b"\x89PNG\r\n\x1a\n":
        raise SystemExit("screenshot emulator bukan PNG")
    out = Path(out); out.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(screenshot, out / "screenshot.png")
    items = katalog(Path(root))
    nama = repo.split("/")[-1]
    katalog_html = "".join(f"<li>{html.escape(i)}</li>" for i in items) or "<li>Tampilan utama</li>"
    (out / "index.html").write_text(f"""<!doctype html>
<html lang="id"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>{html.escape(nama)} — preview</title>
<style>body{{margin:0;font-family:system-ui,sans-serif;background:#111;color:#f5f5f5}}
main{{display:grid;grid-template-columns:260px 1fr 260px;gap:16px;padding:16px;max-width:1200px;margin:auto}}
img{{width:100%;height:auto;border-radius:24px}}h2{{font-size:15px}}li{{margin:6px 0;color:#d4d4d4}}
@media(max-width:800px){{main{{grid-template-columns:1fr}}}}</style></head>
<body><main>
<section><h2>Katalog</h2><ul>{katalog_html}</ul></section>
<section><h2>Preview</h2><img src="screenshot.png" alt="Screenshot {html.escape(nama)} dari emulator"></section>
<section><h2>Inspektor</h2><ul><li>Repo: {html.escape(repo)}</li>
<li>Paket: {html.escape(package)}</li><li>Commit: {html.escape(sha[:7])}</li>
<li>Sumber: screenshot emulator</li></ul></section>
</main></body></html>
""", encoding="utf-8")
    (out / "catalog.json").write_text(json.dumps({"items": items}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    manifest = {"schemaVersion": 2, "kind": "screenshot", "owner": repo.split("/")[0],
                "repo": nama, "branch": "main", "sourceSha": sha, "sourceShortSha": sha[:7],
                "previewCommit": sha[:7], "synced": True, "packageName": package,
                "builtAt": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
                "entry": "index.html", "screenshot": "screenshot.png", "catalog": "catalog.json"}
    (out / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    return manifest

if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--screenshot", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--repo", required=True)
    ap.add_argument("--sha", required=True)
    ap.add_argument("--package", default="")
    a = ap.parse_args()
    print(json.dumps(bangun(a.root, a.screenshot, a.out, a.repo, a.sha, a.package)))
