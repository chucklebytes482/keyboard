#!/usr/bin/env python3
"""Bangun bundel preview katalog Markdown detail untuk prompt perbaikan UI.

Keluaran: index.html (katalog rapi, tiap item tombol Salin prompt),
catalog.md, catalog.json, manifest.json. Salinan tiap item adalah prompt
Markdown lengkap: repo, ID/kategori, path:line dan fungsi utama, deskripsi
keadaan UI, subkomponen, logika terkait, test tag, kolom permintaan
perbaikan, dan batasan pengerjaan.

Sumber utama preview/src/data/*Catalog.ts. Semua field detail katalog
dipertahankan (deskripsi, fungsi utama, subkomponen, logika terkait, test
tag), bukan hanya judul dan path. Nomor baris disegarkan dari simbol di
berkas sumber bila ditemukan. Tanpa katalog, judul bagian
docs/panduan.id.md menjadi fallback.
"""
import argparse, datetime, html, json, re
from pathlib import Path

# --- Parser literal TypeScript sederhana (objek/array/string/angka/bool) ---

class _Parser:
    def __init__(self, teks, konstanta):
        self.t, self.i, self.konstanta = teks, 0, konstanta

    def _lewati(self):
        while self.i < len(self.t):
            if self.t[self.i].isspace():
                self.i += 1
            elif self.t.startswith("//", self.i):
                j = self.t.find("\n", self.i)
                self.i = len(self.t) if j < 0 else j + 1
            elif self.t.startswith("/*", self.i):
                j = self.t.find("*/", self.i + 2)
                self.i = len(self.t) if j < 0 else j + 2
            else:
                return

    def nilai(self):
        hasil = self._nilai_dasar()
        while True:
            self._lewati()
            if self.i < len(self.t) and self.t[self.i] == "+":
                self.i += 1
                hasil = str(hasil) + str(self._nilai_dasar())
            else:
                return hasil

    def _nilai_dasar(self):
        self._lewati()
        if self.i >= len(self.t):
            raise ValueError("akhir teks tak terduga")
        c = self.t[self.i]
        if c == "{":
            return self._objek()
        if c == "[":
            return self._array()
        if c in "'\"`":
            return self._string()
        m = re.match(r"-?\d+(?:\.\d+)?", self.t[self.i:])
        if m:
            self.i += len(m.group(0))
            return float(m.group(0)) if "." in m.group(0) else int(m.group(0))
        m = re.match(r"[A-Za-z_$][\w$]*", self.t[self.i:])
        if m:
            nama = m.group(0)
            self.i += len(nama)
            self._lewati()
            if self.i < len(self.t) and self.t[self.i] == "(":
                self.i += 1
                args = []
                while True:
                    self._lewati()
                    if self.i < len(self.t) and self.t[self.i] == ")":
                        self.i += 1
                        break
                    args.append(self.nilai())
                    self._lewati()
                    if self.i < len(self.t) and self.t[self.i] == ",":
                        self.i += 1
                if nama == "sub" and len(args) >= 9:
                    return {"id": args[0], "labelId": args[1], "labelEn": args[2],
                            "composable": args[3], "filePath": args[4],
                            "line": args[5], "testTags": args[6],
                            "noteId": args[7], "noteEn": args[8]}
                if nama == "logic" and len(args) >= 4:
                    return {"symbol": args[0], "filePath": args[1],
                            "roleId": args[2], "roleEn": args[3]}
                raise ValueError(f"panggilan katalog tak dikenal: {nama}")
            if nama == "true":
                return True
            if nama == "false":
                return False
            if nama in ("null", "undefined"):
                return None
            return self.konstanta.get(nama, nama)
        raise ValueError(f"token tak dikenal di posisi {self.i}: {c!r}")

    def _string(self):
        kutip = self.t[self.i]
        self.i += 1
        hasil = []
        while self.i < len(self.t):
            c = self.t[self.i]
            if c == "\\" and self.i + 1 < len(self.t):
                nxt = self.t[self.i + 1]
                hasil.append({"n": "\n", "t": "\t", "r": "\r"}.get(nxt, nxt))
                self.i += 2
            elif c == kutip:
                self.i += 1
                return "".join(hasil)
            else:
                hasil.append(c)
                self.i += 1
        raise ValueError("string tidak tertutup")

    def _objek(self):
        self.i += 1
        hasil = {}
        while True:
            self._lewati()
            if self.i < len(self.t) and self.t[self.i] == "}":
                self.i += 1
                return hasil
            if self.t[self.i] in "'\"`":
                kunci = self._string()
            else:
                m = re.match(r"[A-Za-z_$][\w$]*", self.t[self.i:])
                if not m:
                    raise ValueError(f"kunci objek tak valid di posisi {self.i}")
                kunci = m.group(0)
                self.i += len(kunci)
            self._lewati()
            if self.i >= len(self.t) or self.t[self.i] != ":":
                raise ValueError(f"titik dua hilang sesudah kunci {kunci}")
            self.i += 1
            hasil[kunci] = self.nilai()
            self._lewati()
            if self.i < len(self.t) and self.t[self.i] == ",":
                self.i += 1

    def _array(self):
        self.i += 1
        hasil = []
        while True:
            self._lewati()
            if self.i < len(self.t) and self.t[self.i] == "]":
                self.i += 1
                return hasil
            hasil.append(self.nilai())
            self._lewati()
            if self.i < len(self.t) and self.t[self.i] == ",":
                self.i += 1


def _konstanta_string(teks):
    konstanta = dict(re.findall(
        r"\bconst\s+([A-Za-z_$][\w$]*)\s*(?::[^=]+)?=\s*'([^']*)'", teks))
    # Konstanta subkomponen/logika katalog: const x = sub(...) / logic(...).
    for m in re.finditer(
            r"\bconst\s+([A-Za-z_$][\w$]*)\s*=\s*(?:sub|logic)\s*\(", teks):
        parser = _Parser(teks, konstanta)
        parser.i = m.end() - len(m.group(0).split("=", 1)[1].lstrip())
        try:
            konstanta[m.group(1)] = parser.nilai()
        except ValueError:
            continue
    return konstanta


def _array_terexport(teks):
    """Semua array literal yang diekspor sebagai const, sebagai list Python."""
    konstanta = _konstanta_string(teks)
    hasil = []
    for m in re.finditer(r"\bexport\s+const\s+[A-Za-z_$][\w$]*\s*(?::[^=]+)?=\s*\[", teks):
        parser = _Parser(teks, konstanta)
        parser.i = m.end() - 1
        try:
            nilai = parser.nilai()
        except ValueError:
            continue
        if isinstance(nilai, list):
            hasil.append(nilai)
    return hasil


def _gabung_path(prefix, file_path):
    file_path = str(file_path or "").strip().lstrip("/")
    if not file_path:
        return ""
    if file_path.startswith(("app/", "docs/", "preview/")) or not prefix:
        return file_path
    return prefix.rstrip("/") + "/" + file_path


def _baris_simbol(root, path, simbol, bawaan):
    """Nomor baris definisi/penyebutan pertama simbol di berkas sumber."""
    berkas = root / path
    if not simbol or not berkas.is_file():
        return bawaan
    nama = re.split(r"[^A-Za-z0-9_]", str(simbol))[0]
    if not nama:
        return bawaan
    baris = berkas.read_text(encoding="utf-8", errors="ignore").splitlines()
    pola_def = re.compile(
        r"\b(?:fun|class|object|interface|val|var)\s+(?:<[^>]+>\s*)?"
        + re.escape(nama) + r"\b")
    for i, isi in enumerate(baris, 1):
        if pola_def.search(isi):
            return i
    pola = re.compile(r"\b" + re.escape(nama) + r"\b")
    for i, isi in enumerate(baris, 1):
        if pola.search(isi):
            return i
    return bawaan


def _daftar_tag(nilai):
    if isinstance(nilai, list):
        return [str(v) for v in nilai if v]
    return [str(nilai)] if nilai else []


def _normalisasi(root, mentah, prefix):
    path = _gabung_path(prefix, mentah.get("filePath"))
    utama = mentah.get("primaryFunction") or mentah.get("composable") or ""
    item = {
        "id": str(mentah.get("id") or ""),
        "category": str(mentah.get("category") or ""),
        "title": str(mentah.get("titleId") or mentah.get("title") or ""),
        "titleEn": str(mentah.get("titleEn") or ""),
        "description": str(mentah.get("shortDesc")
                           or mentah.get("descriptionId")
                           or mentah.get("description") or ""),
        "primaryFunction": str(utama),
        "path": path,
        "line": _baris_simbol(root, path, utama, mentah.get("line")),
        "testTags": _daftar_tag(mentah.get("testTags") or mentah.get("testTag")),
        "subComponents": [],
        "relatedLogic": [],
    }
    for sub in mentah.get("subComponents") or []:
        if not isinstance(sub, dict):
            continue
        spath = _gabung_path(prefix, sub.get("filePath"))
        nama = sub.get("kotlinName") or sub.get("composable") or ""
        item["subComponents"].append({
            "id": str(sub.get("id") or ""),
            "label": str(sub.get("label") or sub.get("labelId") or ""),
            "kotlinName": str(nama),
            "path": spath,
            "line": _baris_simbol(root, spath, nama, sub.get("line")),
            "testTags": _daftar_tag(sub.get("testTags") or sub.get("testTag")),
            "role": str(sub.get("role") or sub.get("noteId") or sub.get("note") or ""),
        })
    for rel in mentah.get("relatedLogic") or []:
        if not isinstance(rel, dict):
            continue
        rpath = _gabung_path(prefix, rel.get("filePath"))
        nama = rel.get("kotlinName") or rel.get("symbol") or ""
        item["relatedLogic"].append({
            "kotlinName": str(nama),
            "path": rpath,
            "line": _baris_simbol(root, rpath, nama, rel.get("line")),
            "note": str(rel.get("note") or rel.get("roleId") or rel.get("role") or ""),
        })
    return item


def katalog(root: Path):
    root = Path(root)
    items, seen = [], set()
    data = root / "preview/src/data"
    if data.is_dir():
        for p in sorted(data.glob("*Catalog.ts")):
            if "guide" in p.name.lower():
                continue
            teks = p.read_text(encoding="utf-8", errors="ignore")
            m_prefix = re.search(r"sourcePrefix\s*:\s*'([^']*)'", teks)
            prefix = m_prefix.group(1) if m_prefix else ""
            for array in _array_terexport(teks):
                for mentah in array:
                    if not isinstance(mentah, dict):
                        continue
                    if not mentah.get("titleId") or not mentah.get("filePath"):
                        continue
                    item = _normalisasi(root, mentah, prefix)
                    kunci = item["id"] or (item["title"], item["path"])
                    if kunci not in seen:
                        seen.add(kunci)
                        items.append(item)
    if not items:
        panduan = root / "docs/panduan.id.md"
        if panduan.is_file():
            for line in panduan.read_text(encoding="utf-8", errors="ignore").splitlines():
                m = re.match(r"##\s+(.+)", line)
                if m and m.group(1).strip():
                    judul = m.group(1).strip()
                    items.append({
                        "id": re.sub(r"[^a-z0-9]+", "-", judul.lower()).strip("-"),
                        "category": "panduan", "title": judul, "titleEn": "",
                        "description": f"Bagian panduan pengguna: {judul}.",
                        "primaryFunction": "", "path": "docs/panduan.id.md",
                        "line": None, "testTags": [],
                        "subComponents": [], "relatedLogic": []})
    return items or [{
        "id": "tampilan-utama", "category": "screen",
        "title": "Tampilan utama", "titleEn": "",
        "description": "Tampilan utama aplikasi.",
        "primaryFunction": "", "path": "docs/panduan.id.md", "line": None,
        "testTags": [], "subComponents": [], "relatedLogic": []}]


def _path_line(path, line):
    return f"{path}:{line}" if line else path


def markdown_item(item, repo, package=""):
    """Prompt perbaikan UI lengkap untuk satu item katalog."""
    baris = [f"# Prompt perbaikan UI — {item['title']}", "", "## Target", ""]
    baris.append(f"- Repo: `{repo}`")
    if package:
        baris.append(f"- Paket aplikasi: `{package}`")
    if item.get("id"):
        baris.append(f"- ID katalog: `{item['id']}`")
    if item.get("category"):
        baris.append(f"- Kategori: `{item['category']}`")
    if item.get("titleEn"):
        baris.append(f"- Judul Inggris: {item['titleEn']}")
    baris.append(f"- Path utama: `{_path_line(item['path'], item.get('line'))}`")
    if item.get("primaryFunction"):
        baris.append(f"- Fungsi/composable utama: `{item['primaryFunction']}`")
    if item.get("description"):
        baris += ["", "## Keadaan UI saat ini", "", item["description"]]
    if item.get("subComponents"):
        baris += ["", "## Subkomponen", ""]
        for sub in item["subComponents"]:
            kepala = f"- **{sub['label']}**" if sub.get("label") else "-"
            if sub.get("kotlinName"):
                kepala += f" — `{sub['kotlinName']}`"
            kepala += f" (`{_path_line(sub['path'], sub.get('line'))}`)"
            baris.append(kepala)
            if sub.get("role"):
                baris.append(f"  - Peran: {sub['role']}")
            if sub.get("testTags"):
                tags = ", ".join(f"`{t}`" for t in sub["testTags"])
                baris.append(f"  - Test tag: {tags}")
    if item.get("relatedLogic"):
        baris += ["", "## Logika terkait", ""]
        for rel in item["relatedLogic"]:
            kepala = f"- `{rel['kotlinName']}`" if rel.get("kotlinName") else "-"
            kepala += f" (`{_path_line(rel['path'], rel.get('line'))}`)"
            baris.append(kepala)
            if rel.get("note"):
                baris.append(f"  - Catatan: {rel['note']}")
    if item.get("testTags"):
        baris += ["", "## Test tag", ""]
        baris += [f"- `{t}`" for t in item["testTags"]]
    baris += [
        "", "## Permintaan perbaikan", "",
        "[Tulis perubahan UI yang diinginkan di sini: bagian yang diubah, "
        "hasil akhir yang diharapkan, dan contoh/tangkapan layar bila ada.]",
        "", "## Batasan pengerjaan", "",
        "- Baca kode pada path utama, subkomponen, dan logika terkait sebelum mengubah.",
        "- Pertahankan perilaku dan fungsi yang tidak diminta berubah; jangan ubah logika bisnis hanya untuk tampilan.",
        "- Jaga tema terang/gelap, teks Bahasa Indonesia/Inggris, aksesibilitas, dan target sentuh yang sudah ada.",
        "- Pertahankan test tag yang ada kecuali perubahan memang mengharuskan; samakan uji yang terdampak dalam perubahan yang sama.",
        "- Perbarui katalog preview dan panduan pengguna bila tampilan atau alur yang terlihat pengguna berubah.",
        "- Verifikasi dengan uji terkait dan laporkan hasil terverifikasi terpisah dari yang belum diuji.",
    ]
    return "\n".join(baris) + "\n"


def markdown_katalog(items, repo, package=""):
    nama = repo.split("/")[-1]
    isi = "\n---\n\n".join(markdown_item(i, repo, package) for i in items)
    return (f"# Katalog prompt perbaikan UI {nama}\n\n"
            f"- Repo: `{repo}`\n- Jumlah katalog: {len(items)}\n\n{isi}")


def bangun(root, out, repo, sha, package):
    root = Path(root)
    out = Path(out); out.mkdir(parents=True, exist_ok=True)
    items = katalog(root)
    nama = repo.split("/")[-1]
    baris = []
    for i in items:
        salin = html.escape(markdown_item(i, repo, package), quote=True)
        meta = " · ".join(x for x in [
            i.get("category") or "",
            _path_line(i["path"], i.get("line")),
            f"{len(i['subComponents'])} subkomponen" if i["subComponents"] else "",
        ] if x)
        baris.append(
            f'<li><div><strong>{html.escape(i["title"])}</strong>'
            f'<code>{html.escape(meta)}</code>'
            + (f'<p>{html.escape(i["description"])}</p>' if i["description"] else "")
            + f'</div><button type="button" data-salin="{salin}" '
            f'aria-label="Salin prompt {html.escape(i["title"], quote=True)}">'
            f'Salin prompt</button></li>')
    (out / "index.html").write_text(f"""<!doctype html>
<html lang="id"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>{html.escape(nama)} — katalog prompt perbaikan UI</title>
<style>body{{margin:0;font-family:system-ui,sans-serif;background:#fff;color:#111827}}
@media(prefers-color-scheme:dark){{body{{background:#121417;color:#f3f4f6}}code,p{{color:#9ca3af}}li{{border-color:#272a30}}button{{border-color:#272a30;color:#f3f4f6}}}}
main{{max-width:760px;margin:auto;padding:20px 16px 48px}}h1{{font-size:24px;font-weight:500}}
.repo{{font-family:ui-monospace,monospace;font-size:13px}}ul{{list-style:none;margin:0;padding:0}}
li{{display:flex;justify-content:space-between;align-items:flex-start;gap:12px;padding:14px 0;border-bottom:1px solid #e5e7eb}}
strong{{display:block;font-weight:500}}code{{display:block;font-family:ui-monospace,monospace;font-size:12px;color:#52525b;margin-top:3px;overflow-wrap:anywhere}}
p{{margin:6px 0 0;font-size:13px;line-height:1.5;color:#52525b}}
button{{flex:none;min-height:48px;padding:0 16px;border:1px solid #e5e7eb;border-radius:999px;background:transparent;font:inherit;cursor:pointer}}</style></head>
<body><main>
<h1>Katalog {html.escape(nama)}</h1>
<p class="repo">Repo: {html.escape(repo)} · {len(items)} katalog</p>
<ul>{''.join(baris)}</ul>
</main>
<script>
document.querySelectorAll('[data-salin]').forEach(function(b){{
  b.addEventListener('click',function(){{
    var teks=b.getAttribute('data-salin');
    if(window.AndroidPreviewBridge&&window.AndroidPreviewBridge.copyText){{
      window.AndroidPreviewBridge.copyText(teks);
    }}else if(navigator.clipboard){{navigator.clipboard.writeText(teks);}}
    b.textContent='Tersalin';setTimeout(function(){{b.textContent='Salin prompt';}},1500);
  }});
}});
</script>
</body></html>
""", encoding="utf-8")
    (out / "catalog.md").write_text(
        markdown_katalog(items, repo, package), encoding="utf-8")
    (out / "catalog.json").write_text(json.dumps(
        {"repo": repo, "packageName": package, "items": items},
        ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    manifest = {"schemaVersion": 3, "kind": "catalog", "owner": repo.split("/")[0],
                "repo": nama, "branch": "main", "sourceSha": sha,
                "sourceShortSha": sha[:7], "previewCommit": sha[:7],
                "synced": True, "packageName": package,
                "builtAt": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
                "entry": "index.html", "catalog": "catalog.json",
                "catalogMarkdown": "catalog.md", "catalogCount": len(items)}
    (out / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    return manifest

if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--out", required=True)
    ap.add_argument("--repo", required=True)
    ap.add_argument("--sha", required=True)
    ap.add_argument("--package", default="")
    a = ap.parse_args()
    print(json.dumps(bangun(a.root, a.out, a.repo, a.sha, a.package)))
