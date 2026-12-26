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
tap "Bold"; sleep 1; tap "Start coach"; sleep 4; shot 3-consent
tap "(Start now|Start|Share screen|Next)"; sleep 5; shot 4-after-consent
for b in mate threat their mate; do
  n=$((n+1)); adb logcat -d -s ChessCoach > /dev/null
  adb shell am start -n $P/.TestBoard --es img $b.png; sleep 9; shot 5-$n-$b
done
adb shell input tap 720 1500; sleep 1
DUMP=--windows
adb shell am start -n $P/.TestBoard --es img threat.png; sleep 7
adb shell input tap 500 226; sleep 2; shot 6-panel-open
tap "Flip board"; sleep 6; shot 7-flipped
tap "Flip board"; sleep 6
tap "Switch turn"; sleep 6; shot 8-turn
tap "Flip board"; sleep 4; tap "Auto: on"; sleep 4; adb shell input tap 500 226; sleep 1; shot 9-manual
adb shell input swipe 500 226 700 1600 500; sleep 2
adb shell am start -n $P/.TestBoard --es img mate.png; sleep 5; shot 10-manual-new-board
adb shell input tap 760 1600; sleep 5; shot 11-scanned-panel-on-board
tap "Auto: off"; sleep 2; adb shell input tap 760 1600; sleep 1
adb shell input swipe 760 1600 640 226 500; sleep 1
style() { adb shell am start -n $P/.MainActivity; sleep 2; tap "$1"; sleep 1; [ -n "$2" ] && tap "$2"; sleep 1; }
style Thin; adb shell am start -n $P/.TestBoard --es img threat.png; sleep 7; shot 13-thin
style Whisper Faint; shot 14-settings; adb shell am start -n $P/.TestBoard --es img threat.png; sleep 7; shot 15-whisper-faint
style Soft; adb shell am start -n $P/.TestBoard --es img threat.png; sleep 7; shot 16-whisper-soft
style Clear; adb shell am start -n $P/.TestBoard --es img threat.png; sleep 7; shot 17-whisper-clear
style Soft; adb shell am start -n $P/.TestBoard --es img mate.png; sleep 7; shot 18-whisper-mate
adb shell uiautomator dump --windows /sdcard/u.xml; adb pull /sdcard/u.xml u.xml
DOT=$(python3 -c "
import re
a=re.search(r'content-desc=\"Chess Coach\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',open('u.xml').read())
a=list(map(int,a.groups())) if a else [0,0,0,0]; print((a[0]+a[2])//2,(a[1]+a[3])//2)")
echo "DOT $DOT" | tee $O/dot.txt
adb logcat -c -b events
adb shell input swipe $DOT $DOT 3000 & sleep 1.8; shot 19-peek; wait %2 2>/dev/null; sleep 2; shot 20-after-peek
adb shell input tap $DOT; sleep 2; shot 21-dot-open
tap "Bold"; adb shell input tap $DOT; sleep 1
show() { adb shell am start -n $P/.TestBoard --es img $1.png; sleep ${3:-4}; shot $2; }
adb logcat -d -s ChessCoach AndroidRuntime:E > $O/app-log-1.txt; adb logcat -c
show b0 30-black-start; show b1 31-black-after-e4; show b2 32-black-after-e5; show b3 33-black-after-nf3; show b4 34-black-castled
show w3 35-white-at-bottom
adb shell input tap $DOT; sleep 1; shot 36-panel; tap "I play: White"; sleep 4; shot 37-i-play-black
show b3 38-board-turned; show w3 39-turned-back
tap "Stop coach"; sleep 3; shot 12-stopped
adb logcat -d -s ChessCoach AndroidRuntime:E > $O/app-log.txt
adb logcat -d | grep -iE 'madhoun|untrusted' | tail -300 > $O/system-log.txt
adb shell dumpsys activity services $P > $O/services.txt
adb emu kill; sleep 2
exit 0
