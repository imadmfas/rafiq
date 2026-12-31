#!/usr/bin/env bash
# The whole way for a locked car, on a locked Android (it asks before it allows ADB): the cable setup, then an order from the phone app
# that ends as a press on the climate screen, with the car app's own ADB refused.
set -x
O=cable-test; mkdir -p $O; CAR=com.bydassistantng.mosul.dev
shot() { adb exec-out screencap -p > $O/$1.png; }
tap() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml $O/u.xml
  local b; b=$(python3 - "$1" $O/u.xml <<'P'
import re,sys,html
for n in re.findall(r'<node [^>]*>',open(sys.argv[2],encoding='utf-8').read()):
    n=html.unescape(n)
    if re.search(r'text="(?:%s)"'%sys.argv[1],n) or f'content-desc="{sys.argv[1]}"' in n:
        x=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n).groups())); print((x[0]+x[2])//2,(x[1]+x[3])//2); break
P
)
  [ -n "$b" ] && adb shell input tap $b || echo "NOT FOUND: $1"; }
adb shell getprop ro.adb.secure; adb shell getprop ro.build.type
adb install -r -g car.apk; adb install -r -g phone.apk; adb install -r fake.apk
adb shell wm size 1920x1080; adb shell wm density 240; adb shell settings put global hide_error_dialogs 1; adb shell setprop debug.bydassistant.dilink2 1
adb shell pm revoke $CAR android.permission.READ_LOGS; adb shell pm revoke $CAR android.permission.WRITE_SECURE_SETTINGS
echo "BEFORE:"; adb shell dumpsys package $CAR | grep -E "READ_LOGS|WRITE_SECURE" ; adb shell settings get secure enabled_accessibility_services
log_car() { adb shell "log -p d -t BYDAutoStatisticDevice 'getElecPercentageValue value is: 81.0'; log -p d -t BYDAutoStatisticDevice 'getElecDrivingRangeValue value is: 82'; log -p d -t BYDAutoSpeedDevice 'getCurrentSpeed: speed is 0.0'; log -p d -t BYDAutoGearboxDevice 'getGearboxAutoModeType type is: 1'"; }
log_car
mkdir -p $O/c; javac -encoding UTF-8 -d $O/c phone/src/main/java/com/imadbyd/phone/Adb.java phone/src/main/java/com/imadbyd/phone/CarSetup.java tools/phone_test/com/imadbyd/phone/CableTest.java
java -Dfile.encoding=UTF-8 -cp $O/c com.imadbyd.phone.CableTest 5555 > $O/cable.log 2>&1 &
J=$!; sleep 7; shot 1-asks; tap "Always allow.*"; sleep 1; tap "Allow|ALLOW|OK"; wait $J; cat $O/cable.log
sleep 6; shot 2-after; tap "Cancel|CANCEL"; sleep 2; tap "Allow one-time access"; sleep 1; shot 3-home
(while true; do log_car; sleep 4; done) >/dev/null 2>&1 & L=$!
sleep 6; shot 4-home-with-readings
adb shell am start -n com.imadbyd.phone/.MainActivity; sleep 3; tap "تفعيل السيارة بالكابل .DiLink 2."; sleep 2; shot 5-cable-page; adb shell input keyevent 4
kill $L; adb logcat -d | grep -E "FAKEAC" ; adb shell cat /sdcard/Android/data/$CAR/files/app_log.txt | tail -40 > $O/car1.txt
adb shell am start -a android.intent.action.MAIN -n $CAR/com.bydassistantng.features.SplashActivity; sleep 3; tap "التطبيقات"; sleep 2; tap "ربط هاتف"; sleep 6; tap "Cancel|CANCEL"; sleep 1; shot 6-pair
CODE=$(python3 -c "
import cv2
i=cv2.imread('$O/6-pair.png')
for k in (1,2,3):
    d,_,_=cv2.QRCodeDetector().detectAndDecode(cv2.resize(i,None,fx=k,fy=k,interpolation=cv2.INTER_NEAREST))
    if d: print(d); break")
case "$CODE" in imadbyd://add*) echo "CODE READ";; *) echo "NO CODE";; esac
(while true; do log_car; sleep 4; done) >/dev/null 2>&1 & L=$!
set +x; adb shell "am start -a android.intent.action.VIEW -p com.imadbyd.phone -d '$CODE'"; set -x
sleep 4; tap "نعم"; sleep 12; shot 7-phone
tap "تشغيل"; sleep 8; shot 8-pressed
adb shell am start -n com.imadbyd.phone/.MainActivity; sleep 5; tap "إطفاء"; sleep 8; shot 9-off
adb logcat -d | grep FAKEAC | tee $O/pressed.txt
kill $L; adb shell cat /sdcard/Android/data/$CAR/files/app_log.txt | grep -v TapSound | tail -90 > $O/car.txt; cat $O/car.txt | cut -c1-260
adb logcat -d -b crash | tee $O/crash.txt | head -40; rm -rf $O/c $O/u.xml
