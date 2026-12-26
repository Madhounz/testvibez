#!/bin/bash
# Installs the debug build, shows test boards and records what the coach says and draws.
set -x
O=$PWD/out; SDK=$ANDROID_HOME; P=com.madhoun.chesscoach
export PATH=$SDK/platform-tools:$SDK/emulator:$SDK/cmdline-tools/latest/bin:$PATH
IMG="system-images;android-35;google_apis;x86_64"
yes | sdkmanager --install "$IMG" emulator platform-tools > /dev/null
export ANDROID_AVD_HOME=$HOME/avd; mkdir -p $ANDROID_AVD_HOME
echo no | avdmanager create avd -n t -k "$IMG" -d pixel_6 --force
emulator -avd t -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 4096 -cores 4 > $O/emulator.txt 2>&1 &
timeout 420 adb wait-for-device
for i in $(seq 100); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done
adb shell settings put global window_animation_scale 0; adb shell settings put global transition_animation_scale 0
adb shell wm size 1440x3168; adb shell wm density 560; sleep 8
adb install -g app/build/outputs/apk/debug/app-debug.apk
adb logcat -c
shot() { adb exec-out screencap -p > $O/$1.png; }
adb shell am start -n $P/.MainActivity; sleep 5; shot 1-first-open
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell input keyevent HOME; sleep 1; adb shell am start -n $P/.MainActivity; sleep 3; shot 2-ready
tap() { # tap a label
  adb shell uiautomator dump $DUMP /sdcard/u.xml > /dev/null; adb pull /sdcard/u.xml u.xml > /dev/null
  XY=$(python3 - "$1" <<'PY'
import re,sys
for m in re.finditer(r'<node [^>]*>',open('u.xml').read()):
  n=m.group(0)
  if re.search(r' text="'+sys.argv[1]+'"',n):
    a=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups())); print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
)
  echo "TAP $1 -> $XY"; [ -n "$XY" ] && adb shell input tap $XY
}
DUMP=--windows
show() { adb shell am start -n $P/.TestBoard --es img $1.png; sleep ${3:-5}; shot $2; }
tap "Start coach"; sleep 4; tap "(Start now|Start|Share screen|Next)"; sleep 6
D="399 217"
set_opt() { adb shell am start -n $P/.MainActivity; sleep 2; for o in "$@"; do tap "$o"; sleep 1; done; }
rec() { adb shell am start -n $P/.TestBoard --es img b0.png; sleep 4; adb shell screenrecord --time-limit 9 --bit-rate 16000000 /sdcard/v.mp4 & sleep 1.5; adb shell am start -n $P/.TestBoard --es img b1.png; sleep 10; adb pull /sdcard/v.mp4 $O/$1.mp4; }
rec soft; shot 31-rest; show b2 32-their-turn; show b3 33-b3 6
adb shell input swipe $D $D 3000 & sleep 1.8; shot 35-hold; sleep 3
adb shell input tap $D; sleep 2; shot 36-panel; adb shell input tap $D; sleep 1
set_opt; shot 37-settings; adb shell input swipe 700 2600 700 1300 400; sleep 1; shot 38-settings2; set_opt Faint; rec faint
set_opt Classic Soft; show b1 41-classic 6
set_opt Both; show threat 42-moves-threats 6
set_opt "Threats only"; show threat 43-threats 6
set_opt Hint; show threat 44-hint 6
set_opt "Moves only" "Bold arrows"; show threat 45-bold-moves-only 6
set_opt Fast; show b3 46-bold-quick 5; show mate 47-quick-mate 5
set_opt Normal Whisper; show b1 70-before-kill 6
adb logcat -d -s ChessCoach | tail -2 > $O/kill.txt
adb shell pidof libstockfish.so >> $O/kill.txt; adb shell run-as $P kill -9 $(adb shell pidof libstockfish.so) >> $O/kill.txt 2>&1; echo "--- killed while idle" >> $O/kill.txt
adb logcat -c; show b3 71-after-kill 8; adb logcat -d -s ChessCoach >> $O/kill.txt
echo "--- killed while thinking" >> $O/kill.txt; set_opt Deep "Both" ; set_level 3200; adb logcat -c
adb shell am start -n $P/.TestBoard --es img b2.png; sleep 6; adb shell am start -n $P/.TestBoard --es img threat.png; sleep 2
adb shell run-as $P kill -9 $(adb shell pidof libstockfish.so); sleep 12; shot 72-after-kill2; adb logcat -d -s ChessCoach >> $O/kill.txt
adb shell input tap $D; sleep 1; shot 73-panel; tap "Report problem"; sleep 4
adb pull /sdcard/Pictures/ChessCoach $O/report; adb shell am start -n $P/.MainActivity; sleep 3; shot 74-cross
adb shell input tap $D; sleep 1; tap "Stop coach"; sleep 3; shot 60-stopped
adb logcat -d -s ChessCoach AndroidRuntime:E > $O/app-log.txt
adb logcat -d | grep -iE 'madhoun|untrusted' | tail -300 > $O/system-log.txt
adb shell dumpsys activity services $P > $O/services.txt
adb emu kill; sleep 2
exit 0
