set +e
PKG=com.joesharmtravel.app
ACT=$PKG/com.joesharm.travel.MainActivity
OUTD=out-shots
mkdir -p "$OUTD"
shot(){ adb exec-out screencap -p > "$OUTD/$1"; echo "shot $1"; }
adb shell wm size reset > /dev/null 2>&1
adb shell wm density reset > /dev/null 2>&1
adb shell settings put system font_scale 1.0 > /dev/null 2>&1
adb install -r "$OUTD/JoeSharm-Travel-release.apk" > "$OUTD/install.log" 2>&1
echo "install exit: $?"
adb shell am start -n "$ACT" --es jst_lang ar >> "$OUTD/start.log" 2>&1
sleep 16
shot b00-start.png
# onboarding: tap the bottom gold button three times, wherever it is
for k in 1 2 3; do adb shell input tap 160 578; sleep 3; shot b01-next-$k.png; done
# profile tab
adb shell input tap 288 591; sleep 7
shot b02-profile.png
for k in 1 2 3 4 5 6; do adb shell input swipe 160 500 160 200 600; sleep 2; shot b03-profile-$k.png; done
# reviews tab
adb shell input tap 224 591; sleep 7
shot b04-reviews.png
# bookings tab
adb shell input tap 160 591; sleep 7
shot b05-bookings.png
adb shell input tap 160 240; sleep 6
shot b06-booking-tap.png
ls -l "$OUTD"
