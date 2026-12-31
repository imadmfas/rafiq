#!/usr/bin/env bash
# The two real apps on one emulator: the car's app shows its code, the code is read off the picture of its screen, the phone's app adds it.
set -x
O=both-test; mkdir -p $O
shot() { adb exec-out screencap -p > $O/$1.png; }
adb root; sleep 3; adb wait-for-device
adb install -r -g car.apk; adb install -r -g phone.apk
adb shell settings put global hide_error_dialogs 1; adb shell am force-stop com.google.android.apps.nexuslauncher; sleep 25
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS
adb logcat -c
adb shell settings put system accelerometer_rotation 0; adb shell wm size 1920x1080; adb shell wm density 240; sleep 6
CAR=com.bydassistantng.mosul.dev
adb shell monkey -p $CAR -c android.intent.category.LAUNCHER 1; sleep 1; shot a-first-second; sleep 14; shot b-home
adb shell am start -n $CAR/com.bydassistantng.shell.PhoneLinkActivity; sleep 12; shot c-pair
CODE=$(python3 -c "
import cv2,sys
d,_,_=cv2.QRCodeDetector().detectAndDecode(cv2.imread('$O/c-pair.png')); print(d)")
case "$CODE" in imadbyd://add*) echo "CODE READ OFF THE SCREEN, ${#CODE} characters";; *) echo "NO CODE";; esac
adb shell wm size reset; adb shell wm density reset; sleep 3
set +x; adb shell "am start -a android.intent.action.VIEW -p com.imadbyd.phone -d '$CODE'"; set -x
sleep 4; shot d-ask
tap() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml $O/u.xml
  local b; b=$(python3 -c "
import re,html
for n in re.findall(r'<node [^>]*>',open('$O/u.xml',encoding='utf-8').read()):
    n=html.unescape(n)
    if 'text=\"$1\"' in n:
        x=list(map(int,re.search(r'bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n).groups())); print((x[0]+x[2])//2,(x[1]+x[3])//2); break")
  [ -n "$b" ] && adb shell input tap $b || echo "NOT FOUND: $1"; }
tap "نعم"; sleep 15; shot e-connected
tap "تشغيل"; sleep 9; shot f-ac
tap "إغلاق الكل"; sleep 2; tap "نعم"; sleep 9; shot g-windows
adb shell input keyevent 3; sleep 2; adb shell am start -n com.imadbyd.phone/.MainActivity; sleep 8; shot g2-back
adb shell wm size 1920x1080; adb shell wm density 240; sleep 2
adb shell am start -n $CAR/com.bydassistantng.shell.PhoneLinkActivity; sleep 3; adb shell input swipe 900 900 900 300; sleep 2; shot h-phones
adb shell cat /sdcard/Android/data/$CAR/files/app_log.txt | grep -E "PhoneHost|FATAL|crash" | tail -40 | tee $O/car.txt
adb logcat -d -b crash | tee $O/crash.txt | head -60; rm -f $O/u.xml $O/c-pair.raw
