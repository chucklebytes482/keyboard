#!/usr/bin/env bash
# Uji smoke emulator: APK debug harus terpasang, berjalan, dan tidak crash.
# Dipanggil dari quality-gate.yml. android-emulator-runner menjalankan setiap baris
# script secara terpisah, jadi logika ada di sini, bukan di YAML.
set -euo pipefail

APP_PACKAGE="${APP_PACKAGE:-runee.fun.keyboard}"
APKS=(
  "debug app/build/outputs/apk/debug/app-debug.apk"
)

smoke_one() {
  local variant="$1" apk="$2"
  echo "--- smoke build: $variant ($apk)"

  adb install -r "$apk"
  adb logcat -c
  adb shell monkey -p "$APP_PACKAGE" -c android.intent.category.LAUNCHER 1
  sleep 20

  # Logcat lengkap disimpan dulu, sebelum cek proses. Versi lama hanya menyimpan
  # 200 baris terakhir saat gagal, sehingga penyebab crash yang terjadi lebih awal hilang.
  adb logcat -d > "logcat-$variant.txt" || true

  if ! adb shell pidof "$APP_PACKAGE" >/dev/null; then
    echo "::error::[$variant] Aplikasi tidak berjalan setelah diluncurkan"
    echo "--- penanda crash/kill dari logcat ($variant):"
    grep -E "FATAL EXCEPTION|AndroidRuntime|Process: $APP_PACKAGE|am_proc_died|am_kill|am_crash|signal [0-9]+|lowmemorykiller|lmkd" "logcat-$variant.txt" | tail -n 120 || true
    echo "--- 200 baris terakhir logcat ($variant):"
    tail -n 200 "logcat-$variant.txt" || true
    return 1
  fi

  if grep -q "Process: $APP_PACKAGE" "logcat-$variant.txt"; then
    echo "::error::[$variant] Crash terdeteksi di logcat"
    grep -A 20 "FATAL EXCEPTION" "logcat-$variant.txt" | head -n 80
    return 1
  fi

  adb exec-out screencap -p > "smoke-screenshot-$variant.png"
  adb shell pidof "$APP_PACKAGE" || true
  adb shell am force-stop "$APP_PACKAGE" || true
}

adb wait-for-device
for entry in "${APKS[@]}"; do
  read -r variant apk <<< "$entry"
  smoke_one "$variant" "$apk"
done
