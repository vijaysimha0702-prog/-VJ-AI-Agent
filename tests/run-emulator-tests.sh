#!/usr/bin/env bash
set -euo pipefail
adb install -r app/build/outputs/apk/base/debug/app-base-debug.apk
adb install -r app/build/outputs/apk/androidTest/base/debug/app-base-debug-androidTest.apk
adb shell pm grant com.vj.agent android.permission.POST_NOTIFICATIONS
adb shell am instrument -w -r com.vj.agent.test/com.vj.agent.AgentInstrumentation | tee android-test-output.txt
grep -q 'VJ_TESTS_PASSED' android-test-output.txt
! grep -q 'VJ_TESTS_FAILED' android-test-output.txt
