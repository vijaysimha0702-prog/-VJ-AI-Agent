#!/usr/bin/env bash
set -euo pipefail
FLAVOR="${1:-base}"
case "$FLAVOR" in guide) PACKAGE=com.vj.agent.guide;; base) PACKAGE=com.vj.agent;; offline) PACKAGE=com.vj.agent.offline;; starter) PACKAGE=com.vj.agent.starter;; *) exit 2;; esac
# Instrumentation intentionally clears the app vault. Never run on a personal device.
if ! adb get-serialno | grep -q '^emulator-'; then
    echo "Use a disposable Android emulator for these tests." >&2
    exit 2
fi
if [[ "$FLAVOR" == guide && "${2:-}" == personal ]]; then
    PACKAGE=com.vj.agent.guide.local
    bash tests/test-guide-local.sh
    adb shell am force-stop "$PACKAGE"
    adb install -r app/build/outputs/apk/androidTest/guide/personal/app-guide-personal-androidTest.apk
elif [[ "$FLAVOR" == offline && "${2:-}" == personal ]]; then
    adb install -r app/build/outputs/apk/offline/release/app-offline-release.apk
    adb install -r app/build/outputs/apk/androidTest/offline/release/app-offline-release-androidTest.apk
else
    adb install -r "app/build/outputs/apk/$FLAVOR/debug/app-$FLAVOR-debug.apk"
    adb install -r "app/build/outputs/apk/androidTest/$FLAVOR/debug/app-$FLAVOR-debug-androidTest.apk"
fi
adb shell pm grant "$PACKAGE" android.permission.POST_NOTIFICATIONS
EXTRA=()
if [[ "${GITHUB_ACTIONS:-}" == true ]]; then EXTRA=(-e vj_ci emulator); fi
echo "Emulator test mode ${EXTRA[*]}"
timeout 330s adb shell am instrument -w -r "${EXTRA[@]}" "$PACKAGE.test/com.vj.agent.AgentInstrumentation" | tee "android-test-output-$FLAVOR.txt"
grep -q 'VJ_TESTS_PASSED' "android-test-output-$FLAVOR.txt"
! grep -q 'VJ_TESTS_FAILED' "android-test-output-$FLAVOR.txt"
if [[ "$FLAVOR" == guide && -n "${GITHUB_ACTIONS:-}" ]]; then
  grep -q "Live MediaProjection locates Battery" android-test-output-guide.txt
fi

if [[ "$FLAVOR" == offline && "${2:-}" == personal ]]; then
    grep -q "Android test menu uses real text entry" android-test-output-offline.txt
    grep -q "Simulated final voice result opens actual Android Wi-Fi settings" android-test-output-offline.txt
fi
