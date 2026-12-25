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
tap "Start coach"; sleep 4; shot 3-consent
tap "(Start now|Start|Share screen|Next)"; sleep 5; shot 4-after-consent
for b in mate threat their mate; do
  n=$((n+1)); adb logcat -d -s ChessCoach > /dev/null
  adb shell am start -n $P/.TestBoard --es img $b.png; sleep 9; shot 5-$n-$b
done
adb shell input tap 720 1500; sleep 1
DUMP=--windows
adb shell am start -n $P/.TestBoard --es img threat.png; sleep 7
adb shell input tap 500 226; sleep 2; shot 6-panel-open
tap "Flip side"; sleep 6; shot 7-flipped
tap "Flip side"; sleep 6
tap "Switch turn"; sleep 6; shot 8-turn
tap "Flip side"; sleep 4; tap "Auto: on"; sleep 4; adb shell input tap 500 226; sleep 1; shot 9-manual
adb shell input swipe 500 226 700 1600 500; sleep 2
adb shell am start -n $P/.TestBoard --es img mate.png; sleep 5; shot 10-manual-new-board
adb shell input tap 760 1600; sleep 1; tap "Scan now"; sleep 6; shot 11-scanned-panel-on-board
adb shell input tap 760 1600; sleep 1; tap "Stop coach"; sleep 3; shot 12-stopped
adb logcat -d -s ChessCoach AndroidRuntime:E > $O/app-log.txt
adb logcat -d | grep -iE 'madhoun|untrusted' | tail -300 > $O/system-log.txt
adb shell dumpsys activity services $P > $O/services.txt
adb emu kill; sleep 2
exit 0
