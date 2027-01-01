import json, struct, sys, tempfile, unittest, zlib
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
from buat_preview_screenshot import bangun

def png(path):
    def chunk(t, d):
        c = struct.pack(">I", len(d)) + t + d
        return c + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    ihdr = struct.pack(">IIBBBBB", 1, 1, 8, 2, 0, 0, 0)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
                     + chunk(b"IDAT", zlib.compress(b"\x00\x00\x00\x00")) + chunk(b"IEND", b""))

class TestPreviewScreenshot(unittest.TestCase):
    def test_bundle_screenshot_tanpa_klik(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td); (root / "preview/src/data").mkdir(parents=True)
            (root / "preview/src/data/appCatalog.ts").write_text("export const x=[{label:'Beranda'}]")
            shot = root / "smoke.png"; png(shot)
            out = root / "dist"
            m = bangun(root, shot, out, "chucklebytes482/inspect", "abcdef123456", "runee.fun.inspect")
            html_text = (out / "index.html").read_text()
            self.assertEqual(m["kind"], "screenshot")
            self.assertIn("Katalog", html_text); self.assertIn("Inspektor", html_text)
            self.assertIn("Beranda", html_text); self.assertIn("screenshot.png", html_text)
            for terlarang in ("<script", "<button", "<a ", "onclick"):
                self.assertNotIn(terlarang, html_text)
            self.assertEqual(json.loads((out / "catalog.json").read_text())["items"], ["Beranda"])
    def test_workflow_screenshot_di_luar_workspace(self):
        # Regresi: unduhan ke workspace sebelum actions/checkout terhapus
        # saat checkout membersihkan workspace, sehingga find sesudahnya
        # kosong. Screenshot wajib di $RUNNER_TEMP (di luar workspace).
        import re
        workflow = (Path(__file__).parent.parent
                    / ".github/workflows/preview-sync.yml").read_text()
        unduh = re.search(r"gh run download .*?-D\s+(\S+)", workflow)
        self.assertIsNotNone(unduh, "langkah gh run download tidak ditemukan")
        tujuan = unduh.group(1).strip('"')
        checkout = workflow.index("actions/checkout@")
        if unduh.start() < checkout:
            self.assertTrue(
                tujuan.startswith("$RUNNER_TEMP/"),
                f"unduhan sebelum checkout harus ke $RUNNER_TEMP, bukan {tujuan!r}")
        self.assertNotIn("-D emulator-screenshot", workflow)
        self.assertNotIn("find emulator-screenshot", workflow)
        self.assertIn('find "$RUNNER_TEMP/emulator-screenshot"', workflow)
    def test_katalog_ringkas_maks_delapan(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td); (root / "preview/src/data").mkdir(parents=True)
            labels = ",".join("{label:'Item%d'}" % i for i in range(20))
            (root / "preview/src/data/appCatalog.ts").write_text("export const x=["+labels+"]")
            shot = root / "smoke.png"; png(shot); out = root / "dist"
            bangun(root, shot, out, "o/r", "abcdef123456", "p")
            self.assertEqual(len(json.loads((out / "catalog.json").read_text())["items"]), 8)
    def test_screenshot_hilang_gagal(self):
        with tempfile.TemporaryDirectory() as td:
            with self.assertRaises(SystemExit):
                bangun(td, Path(td) / "x.png", Path(td) / "o", "o/r", "abc", "p")
if __name__ == "__main__":
    unittest.main()
