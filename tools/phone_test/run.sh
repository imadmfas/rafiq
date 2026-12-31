#!/usr/bin/env bash
# The phone app on an emulator against FakeCar, over the public relays: adds the car by its code, presses things, takes pictures.
set -x
O=phone-test; mkdir -p $O
shot() { adb exec-out screencap -p > $O/$1.png; }
tap() { # the middle of the first thing with this text
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml $O/u.xml
  local b; b=$(python3 - "$1" $O/u.xml <<'P'
import re,sys,html
for n in re.findall(r'<node [^>]*>',open(sys.argv[2],encoding='utf-8').read()):
    n=html.unescape(n)
    if f'text="{sys.argv[1]}"' in n or f'content-desc="{sys.argv[1]}"' in n:
        x=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n).groups())); print((x[0]+x[2])//2,(x[1]+x[3])//2); break
P
)
  [ -n "$b" ] && adb shell input tap $b || echo "NOT FOUND: $1"
}
curl -sfL -o json.jar https://repo1.maven.org/maven2/org/json/json/20240303/json-20240303.jar
javac -encoding UTF-8 -cp json.jar -d $O/classes link/src/com/imadbyd/link/*.java tools/phone_test/FakeCar.java
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp $O/classes:json.jar FakeCar $O/code.txt > $O/car.log 2>&1 &
CAR=$!
adb install -r phone/build/outputs/apk/release/phone-release.apk
adb shell pm grant com.imadbyd.phone android.permission.CAMERA
adb logcat -c
adb shell am start -W -n com.imadbyd.phone/.MainActivity; sleep 3; shot 1-welcome
tap "إضافة سيارة"; sleep 7; shot 2-scan; adb shell dumpsys activity activities | grep -m1 topResumedActivity; adb shell input keyevent 4; sleep 2
adb shell "am start -a android.intent.action.VIEW -d '$(cat $O/code.txt)'"; sleep 3; shot 3-ask
tap "نعم"; sleep 1; tap "نعم"; sleep 12; shot 4-connected
tap "رفع الحرارة"; tap "رفع الحرارة"; sleep 5; shot 5-warmer
tap "تشغيل"; sleep 4; shot 6-on
adb shell input swipe 500 1700 500 600 400; sleep 1; shot 7-below
tap "إغلاق الكل"; sleep 1; shot 8-sure; tap "نعم"; sleep 1; tap "نعم"; sleep 4
adb shell input swipe 500 1700 500 500 400; sleep 1; shot 9-end
for i in 1 2 3; do adb shell input keyevent 3; sleep 2; adb shell am start -n com.imadbyd.phone/.MainActivity; sleep 5; done; shot 9b-back
kill $CAR; sleep 22; adb shell input swipe 500 500 500 2200 200; sleep 1; adb shell input swipe 500 500 500 2200 200; sleep 1; shot 10-car-off
adb logcat -d -b crash > $O/crash.txt; adb logcat -d | grep -i -E "imadbyd|AndroidRuntime" | tail -60 > $O/log.txt
cat $O/car.log $O/crash.txt; rm -rf $O/classes $O/code.txt
