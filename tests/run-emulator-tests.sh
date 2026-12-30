#!/usr/bin/env bash
set -euo pipefail
FLAVOR="${1:-base}"
case "$FLAVOR" in guide) PACKAGE=com.vj.agent.guide;; base) PACKAGE=com.vj.agent;; offline) PACKAGE=com.vj.agent.offline;; starter) PACKAGE=com.vj.agent.starter;; *) exit 2;; esac
adb install -r "app/build/outputs/apk/$FLAVOR/debug/app-$FLAVOR-debug.apk"
adb install -r "app/build/outputs/apk/androidTest/$FLAVOR/debug/app-$FLAVOR-debug-androidTest.apk"
adb shell pm grant "$PACKAGE" android.permission.POST_NOTIFICATIONS
adb shell am instrument -w -r "$PACKAGE.test/com.vj.agent.AgentInstrumentation" | tee "android-test-output-$FLAVOR.txt"
grep -q 'VJ_TESTS_PASSED' "android-test-output-$FLAVOR.txt"
! grep -q 'VJ_TESTS_FAILED' "android-test-output-$FLAVOR.txt"
