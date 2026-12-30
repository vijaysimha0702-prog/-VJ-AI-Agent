#!/usr/bin/env bash
set -euo pipefail
if ! adb get-serialno | grep -q '^emulator-'; then echo "Emulator required" >&2; exit 2; fi
sdk="$ANDROID_HOME/build-tools/35.0.0"
prior=app/build/outputs/apk/guide/debug/app-guide-debug.apk
candidate=app/build/outputs/apk/guide/personal/app-guide-personal.apk
local_package=com.vj.agent.guide.local
preview_package=com.vj.agent.guide
# Simulate a previous install whose key differs from the current CI test key.
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
keytool -genkeypair -keystore "$tmp/previous.p12" -storetype PKCS12 -alias previous \
    -storepass disposable -keypass disposable -keyalg RSA -validity 1 -dname "CN=Disposable test"
"$sdk/apksigner" sign --ks "$tmp/previous.p12" --ks-pass pass:disposable --out "$tmp/prior.apk" "$prior"
adb install "$tmp/prior.apk"
if adb install -r "$prior" > "$tmp/conflict.txt" 2>&1; then
    echo "Android accepted two unrelated signers" >&2
    exit 1
fi
grep -E 'INSTALL_FAILED_UPDATE_INCOMPATIBLE|signatures do not match' "$tmp/conflict.txt"
echo 'PASS: Reproduced failure updating old Guide with a different certificate'
"$sdk/aapt" dump badging "$candidate" > "$tmp/badging"
grep -E "^package: name='com.vj.agent.guide.local'|^native-code:|^sdkVersion:|^application-label:" "$tmp/badging"
grep -q "^package: name='com.vj.agent.guide.local'" "$tmp/badging"
grep -q "^application-label:'VJ Guide Local'" "$tmp/badging"
grep -q "^native-code:.*arm64-v8a" "$tmp/badging"
if grep -Eq 'application-debuggable|android.permission.INTERNET|android.permission.SYSTEM_ALERT_WINDOW' "$tmp/badging"; then exit 1; fi
"$sdk/zipalign" -c -P 16 4 "$candidate"
"$sdk/apksigner" verify --verbose "$candidate"
if [[ "${1:-}" == upgrade ]]; then
    baseline=".baseline-beta3/$candidate"
    "$sdk/apksigner" verify "$baseline"
    adb install "$baseline"
    adb shell dumpsys package "$local_package" > "$tmp/before"
    grep -E "versionCode=10 " "$tmp/before"
    adb shell pm grant "$local_package" android.permission.POST_NOTIFICATIONS
    adb install -r "$candidate"
    adb shell dumpsys package "$local_package" > "$tmp/after"
    grep -E "versionCode=(1[1-9]|[2-9][0-9]|[1-9][0-9]{2,}) " "$tmp/after"
    grep -F 'android.permission.POST_NOTIFICATIONS: granted=true' "$tmp/after"
    echo 'PASS: Upgraded VJ Guide Local from beta 3 and kept its notification permission'
else
    adb install "$candidate"
fi
adb shell pm path "$local_package" | grep package:
adb shell pm path "$preview_package" | grep package:
echo 'PASS: Guide Local installed alongside beta signed with a different certificate'
adb shell am start -W -n "$local_package/com.vj.agent.MainActivity" | grep 'Status: ok'
sleep 3
adb shell dumpsys activity activities > "$tmp/apps.txt"
grep -E '(ResumedActivity|topResumedActivity|mCurrentFocus|mFocusedApp).*com.vj.agent.guide.local' "$tmp/apps.txt"
echo 'PASS: Non-debuggable Guide Local opened on Android SDK' "$(adb shell getprop ro.build.version.sdk)"
adb install -r "$candidate"
adb shell pm path "$preview_package" | grep package:
echo 'PASS: Same-signer reinstall succeeds with beta still present'
