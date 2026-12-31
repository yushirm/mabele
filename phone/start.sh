#!/bin/bash
# Starts an Android phone on a Linux machine with KVM, such as a GitHub runner.
set -e
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
android=${1:-35}
image="system-images;android-$android;google_apis;x86_64"
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm.rules > /dev/null
sudo udevadm control --reload-rules
sudo udevadm trigger --name-match=kvm
tools="$ANDROID_HOME/cmdline-tools/latest/bin"
yes | "$tools/sdkmanager" --licenses > /dev/null || true
"$tools/sdkmanager" "$image" emulator platform-tools > /dev/null
echo no | "$tools/avdmanager" create avd --force -n phone -k "$image" -d pixel_6 > /dev/null
export PATH="$ANDROID_HOME/platform-tools:$PATH"
nohup "$ANDROID_HOME/emulator/emulator" -avd phone -no-window -no-audio -no-boot-anim -no-snapshot \
  -gpu swiftshader_indirect -memory 4096 -cores 4 -timezone Africa/Johannesburg -change-locale en-ZA \
  > emulator.log 2>&1 &
sleep 5
kill -0 $! || { cat emulator.log; exit 1; }
timeout 120 adb wait-for-device
timeout 300 bash -c 'until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d "\r")" = 1 ]; do sleep 2; done'
adb root || true
sleep 3
adb wait-for-device
# Booted isn't the same as ready
timeout 120 bash -c 'until adb shell dumpsys window 2>/dev/null | grep -q "mCurrentFocus.*[Ll]auncher"; do sleep 2; done'
sleep 8
# Sometimes the whole system starts a second time, right after it said it was ready
timeout 180 bash -c 'until adb shell settings get global device_name > /dev/null 2>&1 && adb shell pm path android > /dev/null 2>&1; do sleep 3; done'
sleep 5
# Animations that never stop would keep the screen from being read
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do
  adb shell settings put global $scale 0
done
# A slow machine makes the home screen "not respond", and that window would be in the way
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell input keyevent 82
adb shell getprop ro.build.version.release
adb shell getprop persist.sys.locale
