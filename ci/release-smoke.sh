#!/usr/bin/env bash
# Fresh-install smoke test on the disposable CI emulator only.
# The ephemeral certificate is never distributed or used for production signing.
set -euo pipefail
tools="${ANDROID_HOME:?}/build-tools/36.0.0"
tmp="$(mktemp -d "${RUNNER_TEMP:-/tmp}/ruletea-smoke.XXXXXXXX")"
trap 'rm -rf -- "$tmp"' EXIT
apk=app/build/outputs/apk/release/app-release-unsigned.apk
test -f "$apk"
export SMOKE_PASSWORD="$(openssl rand -hex 24)"
keytool -genkeypair -noprompt -alias smoke -keyalg RSA -keysize 2048 -validity 2 -dname "CN=Ephemeral CI Smoke" -storetype PKCS12 -keystore "$tmp/smoke.p12" -storepass:env SMOKE_PASSWORD >/dev/null 2>&1
"$tools/zipalign" -f -P 16 4 "$apk" "$tmp/aligned.apk"
"$tools/apksigner" sign --ks "$tmp/smoke.p12" --ks-key-alias smoke --ks-pass env:SMOKE_PASSWORD --key-pass env:SMOKE_PASSWORD --out "$tmp/release-smoke.apk" "$tmp/aligned.apk"
unset SMOKE_PASSWORD
"$tools/apksigner" verify "$tmp/release-smoke.apk"
# Refuse physical devices and multi-device sessions; uninstall only in the CI emulator.
serial="$(adb get-serialno)"
[[ "$serial" =~ ^emulator-[0-9]+$ ]]
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
if adb shell pm path pe.ruletea.app.test | grep -q '^package:'; then adb uninstall pe.ruletea.app.test; fi
if adb shell pm path pe.ruletea.app | grep -q '^package:'; then adb uninstall pe.ruletea.app; fi
adb install "$tmp/release-smoke.apk"
adb shell am start -W -n pe.ruletea.app/.MainActivity | tee "$tmp/start.txt"
grep -Eq '^Status: ok[[:space:]]*$' "$tmp/start.txt"
sleep 3
adb shell pidof pe.ruletea.app
adb shell am force-stop pe.ruletea.app
echo "Release fresh install and process launch smoke passed; ephemeral CI signature only."
