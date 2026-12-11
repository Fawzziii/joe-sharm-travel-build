set +e
export LC_ALL=C.UTF-8
export PYTHONUTF8=1
export LANG=C.UTF-8
PKG=com.joesharmtravel.app
ACT=$PKG/com.joesharm.travel.MainActivity
OUTD=out-shots
SUM="$OUTD/shots-results.txt"
mkdir -p "$OUTD"; : > "$SUM"
say(){ echo "$@" | tee -a "$SUM"; }
tap_text() {
  for try in 1 2 3; do
    adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1
    adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1 && break
    sleep 2
  done
  xy=$(python3 - "$1" <<'PYX'
import re,sys
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: raise SystemExit
q=" ".join(sys.argv[1].split()).lower()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    t=" ".join(m.group(1).split()).lower()
    if q in t:
        a,b,c,d=map(int,m.groups()[1:]); print((a+c)//2,(b+d)//2); break
PYX
)
  echo "tap '$1' at: [$xy]" | tee -a "$SUM"
  [ -n "$xy" ] && adb shell input tap $xy
}
tap_scroll() {
  for i in 1 2 3 4 5 6 7 8; do
    out=$(tap_text "$1" | tail -1)
    case "$out" in *"at: []"*) adb shell input swipe 160 520 160 160 700; sleep 2 ;; *) return 0 ;; esac
  done
  return 1
}
shot(){ adb exec-out screencap -p > "$OUTD/$1"; say "shot $1"; }
adb shell wm size reset > /dev/null 2>&1
adb shell wm density reset > /dev/null 2>&1
adb shell settings put system font_scale 1.0 > /dev/null 2>&1
adb install -r "$OUTD/JoeSharm-Travel-release.apk" > "$OUTD/install.log" 2>&1
say "install exit: $?"
adb shell am start -n "$ACT" --es jst_lang en --es jst_cur USD >> "$SUM" 2>&1
sleep 16
tap_text "Allow"; sleep 2
tap_text "Don't allow"; sleep 2
tap_text "While using the app"; sleep 2
shot p0-after-permission.png
tap_text "Skip"; sleep 3
tap_text "Account"; sleep 4
tap_scroll "=Sign out"; sleep 6
tap_text "=Sign in"; sleep 5
tap_text "Email"; sleep 2
adb shell input text "zezofawzi1+zzadmin@gmail.com"; sleep 1
tap_text "Password"; sleep 1
adb shell input text "${ZZ_PASS}"; sleep 1
adb shell input keyevent 4; sleep 2
tap_text "=Sign in"; sleep 14
tap_text "Skip"; sleep 5
tap_text "Skip"; sleep 3
say "-- signed in as admin, restarting in Arabic"
adb shell am force-stop $PKG; sleep 1
adb shell am start -n "$ACT" --es jst_lang ar >> "$SUM" 2>&1; sleep 12
tap_text "تخطي"; sleep 2
tap_text "تخطي"; sleep 2
adb shell input tap 288 591; sleep 6
shot a1-profile-top.png
tap_scroll "إشعار جماعي"; sleep 2
shot a2-broadcast-card.png
tap_text "رحلة جديدة"; sleep 3
shot a3-broadcast-filled.png
tap_scroll "حركة الفلوس"; sleep 2
shot a4-money-card.png
tap_text "افتح السجل"; sleep 4
shot a5-money-log.png
tap_text "إغلاق"; sleep 2
adb shell input tap 224 591; sleep 6
shot a6-reviews.png
tap_text "رد"; sleep 4
shot a7-review-reply.png
tap_text "إغلاق"; sleep 2
adb shell input tap 160 591; sleep 6
shot a8-bookings.png
tap_text "استلام"; sleep 5
shot a9-collect-sheet.png
tap_text "تحويل لتاريخ تاني"; sleep 4
shot a10-move-booking.png
say "done"
ls -l "$OUTD" | tee -a "$SUM"
