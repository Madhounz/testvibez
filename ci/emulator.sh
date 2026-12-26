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
show b0 30-black-start; show b1 31-pulse-rest 7
adb shell screenrecord --time-limit 10 --bit-rate 12000000 /sdcard/p.mp4; adb pull /sdcard/p.mp4 $O/pulse.mp4
show b2 32-their-turn; show b3 33-b3; show b4 34-b4 7
adb shell input swipe $D $D 3000 & sleep 1.8; shot 35-hold; sleep 3
adb shell input tap $D; sleep 2; shot 36-panel
for i in 1 2 3; do adb shell uiautomator dump --windows /sdcard/u.xml >/dev/null; adb pull /sdcard/u.xml u.xml >/dev/null
  X=$(python3 -c "
import re
a=re.search(r'content-desc=\"Weaker\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',open('u.xml').read()); a=list(map(int,a.groups())) if a else [0,0,0,0]
print((a[0]+a[2])//2,(a[1]+a[3])//2)"); echo "WEAKER $X"; adb shell input tap $X; sleep 2; done
shot 37-panel-1200; adb shell input tap $D; sleep 1
set_level() { adb shell am start -n $P/.MainActivity; sleep 2; adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb pull /sdcard/u.xml u.xml >/dev/null
  X=$(python3 -c "
import re
a=list(map(int,re.search(r'class=\"android.widget.SeekBar\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',open('u.xml').read()).groups()))
print(int(a[0]+42+(a[2]-a[0]-84)*($1-400)/2800),(a[1]+a[3])//2)"); adb shell input tap $X; sleep 1; }
shot 38-x
set_level 2200; shot 39-settings-2200; show threat 40-t-2200 6; show b4 41-b4-2200 6
set_level 3200; shot 42-settings-max; show threat 43-t-max 6
set_level 400; shot 43-settings-400; show threat 44-t-400 6; show b4 45-b4-400 6; set_level 1000; show b4 46-b4-1000 6
adb shell am start -n $P/.MainActivity; sleep 2; tap Whisper; sleep 1; tap Soft
adb shell am start -n $P/.TestBoard --es img b1.png; for i in 1 2 3 4 5 6 7 8; do sleep .2; shot 5$i-w; done
adb logcat -d -s ChessCoach AndroidRuntime:E > $O/app-log-1.txt; adb logcat -c
adb shell am start -n $P/.MainActivity; sleep 2; tap Lite; sleep 1; shot 70-lite-settings
show b0 71-x; adb shell screenrecord --time-limit 9 --bit-rate 16000000 /sdcard/l.mp4 & sleep 1.5; adb shell am start -n $P/.TestBoard --es img b1.png; sleep 9.5; adb pull /sdcard/l.mp4 $O/lite.mp4
show b2 72-lite-their-turn; show b3 73-lite; show mate 74-lite-mate
adb shell input tap $D; sleep 2; shot 75-lite-panel; adb shell input tap $D; sleep 1
set_level 2200; show threat 76-lite-2200; set_level 3200; show threat 77-lite-max
adb shell input tap $D; sleep 1; tap "Stop coach"; sleep 3; shot 60-stopped
adb logcat -d -s ChessCoach AndroidRuntime:E > $O/app-log.txt
adb logcat -d | grep -iE 'madhoun|untrusted' | tail -300 > $O/system-log.txt
adb shell dumpsys activity services $P > $O/services.txt
adb emu kill; sleep 2
exit 0
