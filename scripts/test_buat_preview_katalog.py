import json, sys, tempfile, unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
from buat_preview_katalog import bangun, katalog, markdown_item

class TestPreviewKatalog(unittest.TestCase):
    def test_prompt_detail_salin_path_repo(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            (root / "preview/src/data").mkdir(parents=True)
            sumber = root / "app/src/main/java/runee/fun/inspect/ui/screens"
            sumber.mkdir(parents=True)
            (sumber / "GithubBrowserScreen.kt").write_text(
                "package x\n\nfun GithubBrowserScreen() {}\nfun RepoRow() {}\n")
            (root / "preview/src/data/appCatalog.ts").write_text(
                "export const REPO_INFO={sourcePrefix:'app/src/main/java/runee/fun/inspect/'};\n"
                "export const x=[{id:'repo',category:'screen',"
                "titleId:'Tab Repo — Daftar Repo',titleEn:'Repo Tab',"
                "shortDesc:'Daftar repo dengan chip dan tombol segarkan.',"
                "primaryFunction:'GithubBrowserScreen',"
                "filePath:'ui/screens/GithubBrowserScreen.kt',line:99,"
                "testTags:['repo_list','repo_refresh'],"
                "subComponents:[{id:'row',label:'Baris Repo',kotlinName:'RepoRow',"
                "filePath:'ui/screens/GithubBrowserScreen.kt',line:98,"
                "testTag:'repo_row',role:'Menampilkan nama dan bahasa repo.'}],"
                "relatedLogic:[{kotlinName:'GithubBrowserScreen',"
                "filePath:'ui/screens/GithubBrowserScreen.kt',line:97,"
                "note:'Memuat daftar repo.'}]}]")
            out = root / "dist"
            m = bangun(root, out, "chucklebytes482/inspect", "abcdef123456", "runee.fun.inspect")
            html_text = (out / "index.html").read_text()
            self.assertEqual(m["kind"], "catalog")
            self.assertEqual(m["catalogCount"], 1)
            self.assertNotIn("screenshot", html_text.lower())
            self.assertIn("Salin prompt", html_text)
            self.assertIn("Daftar repo dengan chip", html_text)
            for potongan in (
                "# Prompt perbaikan UI — Tab Repo — Daftar Repo",
                "- Repo: `chucklebytes482/inspect`",
                "- Paket aplikasi: `runee.fun.inspect`",
                "- ID katalog: `repo`",
                "- Path utama: `app/src/main/java/runee/fun/inspect/ui/screens/GithubBrowserScreen.kt:3`",
                "- Fungsi/composable utama: `GithubBrowserScreen`",
                "## Keadaan UI saat ini",
                "## Subkomponen",
                "**Baris Repo** — `RepoRow`",
                "Peran: Menampilkan nama dan bahasa repo.",
                "## Logika terkait",
                "## Test tag",
                "- `repo_list`",
                "## Permintaan perbaikan",
                "[Tulis perubahan UI yang diinginkan di sini",
                "## Batasan pengerjaan",
                "AndroidPreviewBridge.copyText",
            ):
                self.assertIn(potongan, html_text)
            items = json.loads((out / "catalog.json").read_text())["items"]
            self.assertEqual(items[0]["description"],
                             "Daftar repo dengan chip dan tombol segarkan.")
            self.assertEqual(items[0]["subComponents"][0]["testTags"], ["repo_row"])
            self.assertEqual(items[0]["relatedLogic"][0]["note"], "Memuat daftar repo.")
            md = (out / "catalog.md").read_text()
            self.assertTrue(md.startswith("# Katalog prompt perbaikan UI inspect"))
            self.assertIn(markdown_item(items[0], "chucklebytes482/inspect",
                                        "runee.fun.inspect"), md)
            self.assertFalse((out / "screenshot.png").exists())

    def test_fallback_panduan_path_repo(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td); (root / "docs").mkdir()
            (root / "docs/panduan.id.md").write_text("# Coder\n\n## Mulai\n\nIsi.\n")
            out = root / "dist"
            bangun(root, out, "chucklebytes482/coder", "abcdef123456", "runee.fun.coder")
            items = json.loads((out / "catalog.json").read_text())["items"]
            self.assertEqual(items[0]["title"], "Mulai")
            self.assertEqual(items[0]["path"], "docs/panduan.id.md")
            self.assertIn("## Permintaan perbaikan",
                          markdown_item(items[0], "chucklebytes482/coder"))

    def test_katalog_repo_lengkap_dan_detail(self):
        # Katalog repo ini sendiri: lengkap menunjuk berkas UI aktual dan
        # cukup detail untuk prompt perbaikan UI.
        root = Path(__file__).parent.parent
        items = katalog(root)
        self.assertGreaterEqual(len(items), 5)
        ids = [i["id"] for i in items]
        self.assertEqual(len(ids), len(set(ids)), "ID katalog duplikat")
        dirujuk = set()
        for i in items:
            self.assertTrue(i["title"], i)
            self.assertTrue(i["description"], i["id"])
            self.assertTrue(i["primaryFunction"], i["id"])
            self.assertTrue(i["subComponents"], i["id"])
            self.assertTrue(i["relatedLogic"], i["id"])
            for ref in [i] + i["subComponents"] + i["relatedLogic"]:
                self.assertTrue((root / ref["path"]).is_file(),
                                f"{i['id']}: path tidak ada {ref['path']}")
                dirujuk.add(ref["path"])
            prompt = markdown_item(i, "chucklebytes482/repo", "runee.fun.repo")
            for bagian in ("## Target", "## Keadaan UI saat ini",
                           "## Subkomponen", "## Logika terkait",
                           "## Permintaan perbaikan", "## Batasan pengerjaan"):
                self.assertIn(bagian, prompt, i["id"])
        # Setiap berkas UI aktual dirujuk katalog (utama/sub/logika).
        ui = []
        for p in (root / "app/src/main/java").rglob("*.kt"):
            rel = p.relative_to(root).as_posix()
            if "/ui/" in rel or rel.endswith(("MainActivity.kt",
                                              "PasskeyActivity.kt",
                                              "ime/KeyboardView.kt")):
                ui.append(rel)
        belum = [p for p in ui if p not in dirujuk]
        self.assertEqual(belum, [], f"berkas UI belum masuk katalog: {belum}")

    def test_workflow_tanpa_screenshot(self):
        wf = Path(__file__).parent.parent / ".github/workflows"
        for nama in ("preview-sync.yml", "release.yml"):
            teks = (wf / nama).read_text()
            self.assertIn("buat_preview_katalog.py", teks)
            self.assertNotIn("buat_preview_screenshot", teks)
            self.assertNotIn("emulator-screenshot", teks)
            self.assertNotIn("download-artifact", teks)
if __name__ == "__main__":
    unittest.main()
