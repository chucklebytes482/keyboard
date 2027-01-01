#!/usr/bin/env python3
"""Verifikasi kebijakan jaringan Keyboard.

Aturan:
- Izin manifest hanya boleh INTERNET, ACCESS_NETWORK_STATE, dan izin biometrik
  passkey (USE_BIOMETRIC, USE_FINGERPRINT sampai API 27).
- Dependensi Firebase, Auth, OkHttp, Retrofit, Ktor, Volley, dan SDK iklan dilarang.
- Kode SDK iklan (com.google.android.gms.ads, MobileAds, paket keyboard.ads) tidak boleh ada
  di sumber aplikasi mana pun.
- Kode ime/ (keyboard) tidak boleh memakai jaringan sama sekali.

Gagal (exit 1) bila salah satu aturan dilanggar.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
APP = ROOT / "app"
MANIFEST = APP / "src" / "main" / "AndroidManifest.xml"
GRADLE_FILE = APP / "build.gradle.kts"
TOML_FILE = ROOT / "gradle" / "libs.versions.toml"
SRC_MAIN = APP / "src" / "main"
IME_DIR = APP / "src" / "main" / "java" / "runee" / "fun" / "keyboard" / "ime"

ALLOWED_PERMISSIONS = {
    "android.permission.INTERNET",
    "android.permission.ACCESS_NETWORK_STATE",
    # Verifikasi biometrik/PIN passkey (androidx.biometric).
    "android.permission.USE_BIOMETRIC",
    "android.permission.USE_FINGERPRINT",
}
FORBIDDEN_DEPENDENCY_PATTERNS = [
    r"firebase",
    r"play-services-auth",
    r"google-services",
    r"okhttp",
    r"retrofit",
    r"ktor",
    r"volley",
    r"play-services-ads|play\.services\.ads|playservicesads",
]
ADS_CODE_PATTERNS = [
    r"com\.google\.android\.gms\.ads",
    r"com\.google\.ads\.mediation",
    r"\bMobileAds\b",
    r"keyboard\.ads\b",
]
IME_FORBIDDEN_PATTERNS = [
    r"java\.net\b",
    r"javax\.net\b",
    r"HttpURLConnection",
] + ADS_CODE_PATTERNS
PERMISSION_TAG = re.compile(r"<uses-permission\b[^>]*>")


def check_manifest(errors: list[str]) -> None:
    manifest = MANIFEST.read_text(encoding="utf-8")
    for tag in PERMISSION_TAG.findall(manifest):
        name = re.search(r'android:name="([^"]+)"', tag)
        if name and name.group(1) not in ALLOWED_PERMISSIONS:
            errors.append(f"Izin tidak diizinkan: {name.group(1)} ({MANIFEST.relative_to(ROOT)})")


def check_gradle(errors: list[str]) -> None:
    for gradle in [GRADLE_FILE, TOML_FILE]:
        for line in gradle.read_text(encoding="utf-8").lower().splitlines():
            stripped = line.strip()
            if stripped.startswith("//"):
                continue
            for pattern in FORBIDDEN_DEPENDENCY_PATTERNS:
                if re.search(pattern, stripped):
                    errors.append(f"Dependensi terlarang: '{stripped}' ({gradle.relative_to(ROOT)})")
                    break


def check_ads_code(errors: list[str]) -> None:
    for source in sorted(p for p in SRC_MAIN.rglob("*") if p.is_file() and p.suffix in {".kt", ".java", ".xml"}):
        text = source.read_text(encoding="utf-8")
        for pattern in ADS_CODE_PATTERNS:
            if re.search(pattern, text):
                errors.append(f"Kode iklan terdeteksi: /{pattern}/ ({source.relative_to(ROOT)})")
                break


def check_ime(errors: list[str]) -> None:
    if not IME_DIR.is_dir():
        errors.append(f"Folder ime tidak ditemukan: {IME_DIR.relative_to(ROOT)}")
        return
    for source in sorted(IME_DIR.rglob("*.kt")):
        text = source.read_text(encoding="utf-8")
        for pattern in IME_FORBIDDEN_PATTERNS:
            if re.search(pattern, text):
                errors.append(f"Kode jaringan/iklan di keyboard: /{pattern}/ ({source.relative_to(ROOT)})")


def main() -> int:
    errors: list[str] = []
    check_manifest(errors)
    check_gradle(errors)
    check_ads_code(errors)
    check_ime(errors)

    if errors:
        print("Verifikasi kebijakan jaringan GAGAL:")
        for e in errors:
            print(f"  - {e}")
        return 1

    print("Verifikasi kebijakan jaringan OK: izin dibatasi, tanpa SDK iklan, dan kode ime bebas jaringan.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
