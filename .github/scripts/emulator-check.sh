#!/usr/bin/env bash
set -u
mkdir -p report
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.liquidsystem.test/androidx.test.runner.AndroidJUnitRunner | tee report/emulator-tests.log
adb exec-out run-as com.liquidsystem tar c -C files shots | tar x -C report
adb logcat -d -s LiquidSystem AndroidRuntime:E > report/logcat.log || true
grep -qE "^OK \([0-9]+ tests?\)" report/emulator-tests.log
