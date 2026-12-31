#!/usr/bin/env bash
set -u
mkdir -p report
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
status=0
# One suite at a time with a time limit, so a hang cannot hide the other results or the logs.
for suite in RendererTest NowBarPageTest NowBarHookTest; do
  adb logcat -c
  timeout 420 adb shell am instrument -w -e class com.liquidsystem.$suite com.liquidsystem.test/androidx.test.runner.AndroidJUnitRunner | tee report/$suite.log
  adb logcat -d -s LiquidSystem AndroidRuntime:E TestRunner > report/$suite-logcat.log || true
  adb shell am force-stop com.liquidsystem
  grep -qE "^OK \([0-9]+ tests?\)" report/$suite.log || { echo "$suite did not pass"; status=1; }
done
adb exec-out run-as com.liquidsystem tar c -C files shots | tar x -C report
exit $status
