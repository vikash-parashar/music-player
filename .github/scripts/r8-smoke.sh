#!/usr/bin/env bash
# Smoke test for the R8 build on an emulator: launch, open Car mode with autoplay, check a song plays.
set -u
APK=$(ls Ampli-*-r8.apk | head -1)
PKG=com.vikash.ampli
adb install -r "$APK"

# --- Android Auto cold start --------------------------------------------------------------
# What a Play reviewer's car does: Ampli never opened, no music access, nothing in the library.
# autoprobe connects with the legacy MediaBrowser API (like Android Auto), browses, presses play.
adb install -r autoprobe.apk
adb shell am force-stop $PKG
adb logcat -c
adb shell am start -n com.vikash.autoprobe/.ProbeActivity
auto_ok=""
for i in $(seq 1 30); do
  sleep 1
  if timeout 20 adb logcat -d -s AUTOPROBE:* | grep -q "OK browsed"; then auto_ok=1; break; fi
done
sleep 3
timeout 60 adb logcat -d > logcat_auto.txt || true
echo "---- Android Auto probe ----"
grep "AUTOPROBE" logcat_auto.txt || true
if grep -q "FATAL EXCEPTION" logcat_auto.txt; then
  echo "::error::Ampli crashed when the car opened it"; grep -A40 "FATAL EXCEPTION" logcat_auto.txt; exit 1
fi
if grep -Eq "ANR in $PKG|Application is not responding|Input dispatching timed out.*$PKG" logcat_auto.txt; then
  echo "::error::Ampli froze (ANR) when the car opened it"; grep -B5 -A30 "ANR in" logcat_auto.txt | head -80; exit 1
fi
if [ -z "$auto_ok" ]; then
  echo "::error::The car could not load Ampli's library within 30 seconds"
  grep -E "$PKG|MediaBrowser|AUTOPROBE|media3|PlaybackService" logcat_auto.txt | tail -120; exit 1
fi
if ! adb shell pidof $PKG >/dev/null; then
  echo "::error::Ampli is not running after the car opened it"; tail -150 logcat_auto.txt; exit 1
fi
echo "Android Auto cold start: connected, browsed and pressed play without a crash."
adb shell am force-stop com.vikash.autoprobe
# -----------------------------------------------------------------------------------------
adb shell mkdir -p /sdcard/Music
adb push ampli_test_song.wav /sdcard/Music/ampli_test_song.wav
adb shell content call --method scan_volume --uri content://media --arg external_primary || true
sleep 5
adb shell pm grant $PKG android.permission.READ_MEDIA_AUDIO || true
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb logcat -c
# Stream the log as it happens, so it survives even if the emulator stops answering.
adb logcat -v time > logcat_live.txt 2>&1 &
adb shell am start -W -n $PKG/com.vikash.mp3player.MainActivity
sleep 12
adb shell am start -W -a com.vikash.ampli.action.CAR_MODE -p $PKG
sleep 15
# Every adb call below has a time limit: a frozen emulator fails the job with logs, not a 30-minute hang.
if ! timeout 60 adb logcat -d > logcat.txt; then
  echo "::error::Emulator stopped answering after Car mode opened"
  tail -300 logcat_live.txt
  exit 1
fi
timeout 60 adb shell dumpsys media_session > session.txt || true
timeout 60 adb exec-out screencap -p > screen.png || true
if grep -q "FATAL EXCEPTION" logcat.txt; then
  echo "::error::App crashed"; grep -A40 "FATAL EXCEPTION" logcat.txt; exit 1
fi
if ! adb shell pidof $PKG >/dev/null; then
  echo "::error::App is not running"; tail -200 logcat.txt; exit 1
fi
if ! grep -Eq "state=(PLAYING\(3\)|3)[,)]" session.txt; then
  echo "::error::Song did not start playing"; grep -B2 -A14 "$PKG" session.txt | head -80; exit 1
fi
echo "R8 build launched, opened Car mode and is playing."
