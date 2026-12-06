#!/bin/bash
# Jalankan setelah buka folder project. Butuh Android Studio / SDK/NDK r26.
set -e
gradle wrapper --gradle-version 8.4 --distribution-type bin || true
./gradlew :app:assembleRelease
echo "[+] APK: app/build/outputs/apk/release/app-release-unsigned.apk"
