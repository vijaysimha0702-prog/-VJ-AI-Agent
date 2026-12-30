#!/usr/bin/env bash
set -euo pipefail
FLAVOR="${1:-base}"
case "$FLAVOR" in guide) PACKAGE=com.vj.agent.guide;; base) PACKAGE=com.vj.agent;; offline) PACKAGE=com.vj.agent.offline;; starter) PACKAGE=com.vj.agent.starter;; *) exit 2;; esac
adb install -r "app/build/outputs/apk/$FLAVOR/debug/app-$FLAVOR-debug.apk"
adb install -r "app/build/outputs/apk/androidTest/$FLAVOR/debug/app-$FLAVOR-debug-androidTest.apk"
adb shell pm grant "$PACKAGE" android.permission.POST_NOTIFICATIONS
EXTRA=()
if [[ "${GITHUB_ACTIONS:-}" == true && "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == "1" ]]; then EXTRA=(-e vj_ci emulator); fi
echo "Emulator test mode ${EXTRA[*]}"
timeout 185s adb shell am instrument -w -r "${EXTRA[@]}" "$PACKAGE.test/com.vj.agent.AgentInstrumentation" | tee "android-test-output-$FLAVOR.txt"
grep -q 'VJ_TESTS_PASSED' "android-test-output-$FLAVOR.txt"
! grep -q 'VJ_TESTS_FAILED' "android-test-output-$FLAVOR.txt"
