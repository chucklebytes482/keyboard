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
    def test_screenshot_hilang_gagal(self):
        with tempfile.TemporaryDirectory() as td:
            with self.assertRaises(SystemExit):
                bangun(td, Path(td) / "x.png", Path(td) / "o", "o/r", "abc", "p")
if __name__ == "__main__":
    unittest.main()
