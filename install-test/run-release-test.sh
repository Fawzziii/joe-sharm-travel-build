#!/usr/bin/env bash
# Installs the signed release APK (package com.joesharm.travel) on the emulator, enters as a guest,
# and screenshots the first screens. Runs inside the emulator action (one file, one shell).
set +e
PKG=com.joesharmtravel.app
ACT=$PKG/com.joesharm.travel.MainActivity
OUTD=out-release
SUM="$OUTD/release-install-results.txt"
: > "$SUM"
say() { echo "$@" | tee -a "$SUM"; }
if [ -z "$ZZ_PASS" ]; then say "ZZ_PASS is not set - the test account password must come from a repository secret"; exit 1; fi
APK="$OUTD/JoeSharm-Travel-release.apk"
tap_text() {
  for try in 1 2 3; do
    adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1
    adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1 && break
    sleep 2
  done
  xy=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/u.xml',encoding='utf-8').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    q=" ".join(sys.argv[1].split()).lower(); t=" ".join(m.group(1).split()).lower()
    if (t==q[1:]) if q.startswith('=') else (q in t):
        a,b,c,d=map(int,m.groups()[1:]); print((a+c)//2,(b+d)//2); break
PY
)
  echo "tap '$1' at: [$xy]" | tee -a "$SUM"
  [ -n "$xy" ] && adb shell input tap $xy
}

FAILS=0
fail(){ echo "FAIL: $*" | tee -a "$SUM"; }
# Taps a real android.widget.Button whose text matches exactly (a dialog title with the same
# words is a TextView, so a plain text match would hit the title and do nothing).
tap_btn() {
  adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1
  adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1
  TARGET="$1" python3 - <<'PYBTN'
import os, re
q = " ".join(os.environ["TARGET"].split()).lower()
try:
    x = open('/tmp/u.xml', encoding='utf-8').read()
except Exception:
    raise SystemExit
for m in re.finditer(r'<node[^>]*>', x):
    s = m.group(0)
    if 'android.widget.Button' not in s:
        continue
    t = re.search(r'text="([^"]*)"', s)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s)
    if not t or not b:
        continue
    if " ".join(t.group(1).split()).lower() == q:
        n = [int(v) for v in b.groups()]
        print((n[0] + n[2]) // 2, (n[1] + n[3]) // 2)
        break
PYBTN
  echo "tap_btn '$1' at: [$xy]" | tee -a "$SUM"
  [ -n "$xy" ] && adb shell input tap $xy
}
tap_btn_last() {
  adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1
  adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1
  TARGET="$1" python3 - <<'PYBTNL'
import os, re
q = " ".join(os.environ["TARGET"].split()).lower()
try:
    x = open('/tmp/u.xml', encoding='utf-8').read()
except Exception:
    raise SystemExit
hits = []
for m in re.finditer(r'<node[^>]*>', x):
    s = m.group(0)
    if 'android.widget.Button' not in s:
        continue
    t = re.search(r'text="([^"]*)"', s)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s)
    if not t or not b:
        continue
    if " ".join(t.group(1).split()).lower() == q:
        n = [int(v) for v in b.groups()]
        hits.append(((n[0] + n[2]) // 2, (n[1] + n[3]) // 2))
if hits:
    print(hits[-1][0], hits[-1][1])
PYBTNL
}
fg(){ adb shell dumpsys activity activities 2>/dev/null | grep -m1 -E 'mResumedActivity|topResumedActivity' | grep -q "$PKG"; }
ensure_app(){ if fg; then return 0; fi; fail "app not foreground at: $1"; adb shell am start -n "$ACT" >> "$SUM" 2>&1; sleep 10; if fg; then return 0; fi; fail "restart did not bring the app back at: $1"; return 1; }
tap_edit() {
  adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1
  adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1
  xy=$(python3 - <<'PY'
x=open('/tmp/u.xml',encoding='utf-8').read()
i=x.find('class="android.widget.EditText"')
if i>0:
    j=x.find('bounds="',i)
    if j>0:
        k=x.find('"',j+8)
        b=x[j+8:k]
        for ch in '[],':
            b=b.replace(ch,' ')
        n=[int(t) for t in b.split()]
        if len(n)==4: print((n[0]+n[2])//2,(n[1]+n[3])//2)
PY
)
  echo "tap_edit at: [$xy]" | tee -a "$SUM"
  [ -n "$xy" ] && adb shell input tap $xy
}
field_text() {
  for ftry in 1 2 3 4; do
    adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1
    adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1
    v=$(python3 - <<'PY'
try:
    x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception:
    raise SystemExit
i=x.find('class="android.widget.EditText"')
if i>0:
    j=x.find('text="',i)
    if j>0:
        k=x.find('"',j+6)
        print(x[j+6:k])
PY
)
    if [ -n "$v" ]; then echo "$v"; return 0; fi
    sleep 2
  done
  echo ""
}
# Types 40 and only reports success when the field really reads 40 (an empty field reports its hint text).
set_amount_checked() {
  for attempt in 1 2 3; do
    tap_edit; sleep 2
    adb shell input keyevent 123; sleep 1
    i=0
    while [ $i -lt 20 ]; do adb shell input keyevent 67; i=$((i+1)); done
    sleep 1
    adb shell input text "40"; sleep 2
    adb shell input keyevent 4; sleep 2
    t=$(field_text | head -1)
    say "amount attempt $attempt reads: [$t]"
    [ "$t" = "40" ] && return 0
    sleep 1
  done
  return 1
}
set_amount() {
  tap_edit; sleep 2
  adb shell input keyevent 123; sleep 1
  i=0
  while [ $i -lt 12 ]; do adb shell input keyevent 67; i=$((i+1)); done
  sleep 1
  adb shell input text "40"; sleep 2
  # the keypad covers the confirm button, so a tap on it lands on a digit: hide the keypad
  adb shell input keyevent 4; sleep 3
}
# Scrolls the page down until the label is on screen, then taps it.
tap_scroll() {
  for i in 1 2 3 4 5 6 7 8; do
    out=$(tap_text "$1" | tail -1)
    case "$out" in
      *"at: []"*) adb shell input swipe 160 520 160 160 700; sleep 2 ;;
      *) return 0 ;;
    esac
  done
  return 1
}
say "device: $(adb shell getprop ro.build.version.release | tr -d '\r') api $(adb shell getprop ro.build.version.sdk | tr -d '\r')"
adb uninstall "$PKG" > /dev/null 2>&1
adb logcat -c
adb install "$APK" > "$OUTD/rel-install.log" 2>&1
say "adb install exit: $?"
head -3 "$OUTD/rel-install.log" | tee -a "$SUM"
say "installed: $(adb shell pm path "$PKG" | tr -d '\r')"
say "$(adb shell dumpsys package "$PKG" | grep -E 'versionCode|versionName' | head -2 | tr '\n' ' ')"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>&1 | tee -a "$SUM"
# the launch logo, in the app itself (pinned so a screenshot can catch it)
adb shell am force-stop $PKG; sleep 1
adb shell am start -n "$ACT" --es jst_screen loading > /dev/null 2>&1
sleep 2
adb exec-out screencap -p > "$OUTD/s00-loading-a.png"
( adb shell screenrecord --time-limit 4 --bit-rate 3000000 /sdcard/loading.mp4 > /dev/null 2>&1 || true ) &
sleep 1
adb exec-out screencap -p > "$OUTD/s00-loading-b.png"
sleep 1
adb exec-out screencap -p > "$OUTD/s00-loading-c.png"
wait
adb pull /sdcard/loading.mp4 "$OUTD/loading.mp4" > /dev/null 2>&1 || true
adb shell rm -f /sdcard/loading.mp4 > /dev/null 2>&1 || true
adb shell am force-stop $PKG; sleep 1
adb shell am start -W -n "$ACT" > "$OUTD/rel-start.log" 2>&1
say "am start exit: $?"
head -6 "$OUTD/rel-start.log" | tee -a "$SUM"
sleep 8
say "process alive: $(adb shell pidof "$PKG" | tr -d '\r')"
adb exec-out screencap -p > "$OUTD/rel-1-first.png"
adb shell am force-stop com.google.android.googlesdksetup
tap_text "Wait"; tap_text "Close app"; sleep 1
adb shell settings put global animator_duration_scale 1; sleep 2
adb exec-out screencap -p > "$OUTD/s01-welcome.png"
sleep 1
adb exec-out screencap -p > "$OUTD/s01b-welcome-later.png"
adb shell settings put global animator_duration_scale 0
tap_text "=Sign in"; sleep 3
adb exec-out screencap -p > "$OUTD/s02-signin.png"
tap_text "Forgot"; sleep 3
adb exec-out screencap -p > "$OUTD/s02b-forgot.png"
adb shell am force-stop $PKG; sleep 1; adb shell am start -n "$ACT" > /dev/null 2>&1; sleep 6
tap_text "Sign Up"; sleep 3
adb exec-out screencap -p > "$OUTD/s03-signup.png"
tap_text "Sign Up"; sleep 2
adb exec-out screencap -p > "$OUTD/s03b-signup-error.png"
adb shell am force-stop $PKG; sleep 1; adb shell am start -n "$ACT" > /dev/null 2>&1; sleep 6
tap_text "guest"; sleep 6
adb exec-out screencap -p > "$OUTD/s04-onboarding.png"
tap_text "Next"; sleep 2
adb exec-out screencap -p > "$OUTD/s05-onboarding2.png"
tap_text "Skip"; sleep 6
adb exec-out screencap -p > "$OUTD/s06-home.png"
sleep 25
adb exec-out screencap -p > "$OUTD/s07-home-loaded.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07-home-scroll1.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07-home-scroll2.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07-home-scroll3.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07-home-scroll4.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07-home-scroll5.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07-home-scroll6.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07-home-scroll7.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07-home-scroll8.png"
adb shell am force-stop $PKG; sleep 1; adb shell am start -n "$ACT" --es jst_lang ar > /dev/null 2>&1; sleep 12
tap_text "كضيف"; sleep 6
tap_text "تخطي"; sleep 6
tap_text "تخطي"; sleep 8
adb exec-out screencap -p > "$OUTD/s07ar-home-loaded.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07ar-home-scroll1.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07ar-home-scroll2.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07ar-home-scroll3.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07ar-home-scroll4.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07ar-home-scroll5.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07ar-home-scroll6.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07ar-home-scroll7.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s07ar-home-scroll8.png"
# Arabic settings (Home stays in the same session)
tap_text "حسابي"; sleep 4
adb exec-out screencap -p > "$OUTD/s16ar-settings.png"
for n in 2 3 4; do adb shell input swipe 160 500 160 150 400; sleep 2; adb exec-out screencap -p > "$OUTD/s16ar-settings-$n.png"; done
tap_text "استكشف"; sleep 4
adb exec-out screencap -p > "$OUTD/s19ar-explore.png"
tap_text "حجوزاتي"; sleep 4
adb exec-out screencap -p > "$OUTD/s19ar-bookings.png"
tap_text "الرئيسية"; sleep 4
for n in 1 2 3; do adb shell input swipe 160 520 160 160 900; sleep 2; done
tap_text "=تفاصيل"; sleep 4
adb exec-out screencap -p > "$OUTD/s18ar-trip-loaded.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s18ar-trip-scroll1.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s18ar-trip-scroll2.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s18ar-trip-scroll3.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s18ar-trip-scroll4.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s18ar-trip-scroll5.png"
for n in 1 2 3; do adb shell input swipe 160 160 160 520 400; sleep 1; done
tap_scroll "احجز الآن"; sleep 4
adb exec-out screencap -p > "$OUTD/s20ar-book.png"
tap_text "=+"; sleep 3
adb exec-out screencap -p > "$OUTD/s20ar-book-2.png"
adb shell input swipe 160 520 160 200 500; sleep 2
adb exec-out screencap -p > "$OUTD/s20ar-book-3.png"
adb shell input swipe 160 520 160 200 500; sleep 2
adb exec-out screencap -p > "$OUTD/s20ar-book-4.png"
for n in 1 2 3; do adb shell input swipe 160 200 160 560 400; sleep 1; done
tap_text "رجوع"; sleep 4
adb exec-out screencap -p > "$OUTD/s20ar-book-back.png"
# English settings with EGP, then real taps on Details and on a card
adb shell am force-stop $PKG; sleep 1; adb shell am start -n "$ACT" --es jst_lang en --es jst_cur EGP > /dev/null 2>&1; sleep 12
tap_text "guest"; sleep 6
tap_text "Skip"; sleep 6
tap_text "Account"; sleep 4
adb exec-out screencap -p > "$OUTD/s16-settings-egp.png"
for n in 2 3 4; do adb shell input swipe 160 500 160 150 400; sleep 2; adb exec-out screencap -p > "$OUTD/s16-settings-egp-$n.png"; done
adb shell am force-stop $PKG; sleep 1; adb shell am start -n "$ACT" --es jst_lang en --es jst_cur USD >> "$SUM" 2>&1; sleep 12; ensure_app "after en restart"
tap_text "guest"; sleep 6
tap_text "Skip"; sleep 6
for n in 1 2 3; do adb shell input swipe 160 520 160 160 900; sleep 2; done
adb exec-out screencap -p > "$OUTD/s17-list-before-tap.png"
tap_text "=Details"; sleep 4
adb exec-out screencap -p > "$OUTD/s17-after-details-tap.png"
adb exec-out screencap -p > "$OUTD/s18-trip-loaded.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s18-trip-scroll1.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s18-trip-scroll2.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s18-trip-scroll3.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s18-trip-scroll4.png"
adb shell input swipe 160 520 160 160 900; sleep 2
adb exec-out screencap -p > "$OUTD/s18-trip-scroll5.png"
for n in 1 2 3 4 5 6 7; do adb shell input swipe 160 160 160 520 300; sleep 1; done
tap_text "Back"; sleep 4
for n in 1 2 3; do adb shell input swipe 160 520 160 160 900; sleep 2; done
tap_text "Evening cruise"; sleep 4
adb exec-out screencap -p > "$OUTD/s17-after-card-tap.png"
tap_text "Back"; sleep 3
tap_text "=Explore"; sleep 4
adb exec-out screencap -p > "$OUTD/s08-trips.png"
tap_text "Sea excursions"; sleep 4
adb exec-out screencap -p > "$OUTD/s08b-results.png"
tap_text "Ras Mohammed"; sleep 5
adb exec-out screencap -p > "$OUTD/s09-trip-details.png"
adb shell input swipe 160 500 160 150 300; sleep 2
adb exec-out screencap -p > "$OUTD/s10-trip-details-2.png"
adb shell input swipe 160 500 160 150 300; sleep 2
adb exec-out screencap -p > "$OUTD/s11-trip-details-3.png"
tap_text "Book"; sleep 4
adb exec-out screencap -p > "$OUTD/s12-book.png"
tap_text "=+"; sleep 3
adb exec-out screencap -p > "$OUTD/s12b-book-2.png"
adb shell input swipe 160 520 160 200 500; sleep 2
adb exec-out screencap -p > "$OUTD/s12b-book-3.png"
adb shell input swipe 160 520 160 200 500; sleep 2
adb exec-out screencap -p > "$OUTD/s12b-book-4.png"
adb shell am force-stop $PKG; sleep 1; adb shell am start -n "$ACT" > /dev/null 2>&1; sleep 6
tap_text "guest"; sleep 5
tap_text "Skip"; sleep 4
tap_text "My Bookings"; sleep 4
adb exec-out screencap -p > "$OUTD/s13-my-bookings.png"
tap_text "Account"; sleep 4
adb exec-out screencap -p > "$OUTD/s14-settings.png"
adb shell input swipe 160 500 160 150 300; sleep 2
adb exec-out screencap -p > "$OUTD/s15-settings-2.png"
# ---------- signed in as the test account: a real booking, the confirmation, then My Bookings ----------
# Arabic
adb shell am force-stop $PKG; sleep 1
adb shell am start -n "$ACT" --es jst_lang ar --es jst_cur USD >> "$SUM" 2>&1; sleep 12; ensure_app "after ar restart"
tap_text "تسجيل الدخول"; sleep 4
adb exec-out screencap -p > "$OUTD/s21ar-signin.png"
tap_text "الإيميل"; sleep 1
adb shell input text "zezofawzi1+zzbook@gmail.com"; sleep 1
tap_text "كلمة السر"; sleep 1
adb shell input text "${ZZ_PASS}"; sleep 1
adb shell input keyevent 4; sleep 1
tap_text "=تسجيل الدخول"; sleep 10
tap_text "تخطي"; sleep 5
tap_text "تخطي"; sleep 5
adb exec-out screencap -p > "$OUTD/s21ar-signed-in-home.png"
for n in 1 2 3; do adb shell input swipe 160 520 160 160 900; sleep 2; done
tap_text "=تفاصيل"; sleep 5
tap_scroll "احجز الآن"; sleep 5
tap_text "=+"; sleep 2
for n in 1 2 3; do adb shell input swipe 160 520 160 200 500; sleep 2; done
tap_text "اسم الفندق أو العنوان"; sleep 2
adb shell input text "ZZTEST Hotel"; sleep 2
adb shell input keyevent 4; sleep 2
tap_scroll "=تأكيد الحجز"; sleep 10
ensure_app "ar confirm"; adb exec-out screencap -p > "$OUTD/s21ar-confirm.png"
for n in 2 3; do adb shell input swipe 160 500 160 150 400; sleep 2; adb exec-out screencap -p > "$OUTD/s21ar-confirm-$n.png"; done
tap_text "حجوزاتي"; sleep 7
ensure_app "ar bookings"; adb exec-out screencap -p > "$OUTD/s22ar-bookings-real.png"
for n in 2 3; do adb shell input swipe 160 500 160 150 400; sleep 2; adb exec-out screencap -p > "$OUTD/s22ar-bookings-real-$n.png"; done
# English (same session, language switched at launch)
adb shell am force-stop $PKG; sleep 1
adb shell am start -n "$ACT" --es jst_lang en --es jst_cur USD >> "$SUM" 2>&1; sleep 12; ensure_app "after en restart"
# the session may or may not survive a cold start: check the screen before typing anything
signed_out() {
  adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1
  adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1
  grep -q 'Sign in' /tmp/u.xml || grep -q 'تسجيل الدخول' /tmp/u.xml
}
if signed_out; then
  say "welcome screen: signing in as zzbook"
  tap_text "=Sign in"; sleep 4
  tap_text "Email"; sleep 1
  adb shell input text "zezofawzi1+zzbook@gmail.com"; sleep 1
  tap_text "Password"; sleep 1
  adb shell input text "${ZZ_PASS}"; sleep 1
  adb shell input keyevent 4; sleep 1
  tap_text "=Sign in"; sleep 12
  tap_text "Skip"; sleep 4
else
  say "session survived the restart: already signed in"
fi
ensure_app "en after sign-in"
adb exec-out screencap -p > "$OUTD/s21-signed-in-home.png"
# capture the bookings list straight away, before the booking flow can disturb the session
tap_text "My Bookings"; sleep 8
ensure_app "en bookings early"
adb exec-out screencap -p > "$OUTD/s22a-bookings-early.png"
for n in 2 3; do adb shell input swipe 160 500 160 150 400; sleep 2; adb exec-out screencap -p > "$OUTD/s22a-bookings-early-$n.png"; done
tap_text "Home"; sleep 5
for n in 1 2 3; do adb shell input swipe 160 520 160 160 900; sleep 2; done
tap_text "=Details"; sleep 5
tap_scroll "Book now"; sleep 5
tap_text "=+"; sleep 2
for n in 1 2 3; do adb shell input swipe 160 520 160 200 500; sleep 2; done
tap_text "Hotel name or address"; sleep 2
adb shell input text "ZZTEST Hotel"; sleep 2
adb shell input keyevent 4; sleep 2
tap_scroll "=Confirm booking"; sleep 10
ensure_app "en confirm"; adb exec-out screencap -p > "$OUTD/s21-confirm.png"
for n in 2 3; do adb shell input swipe 160 500 160 150 400; sleep 2; adb exec-out screencap -p > "$OUTD/s21-confirm-$n.png"; done
tap_text "My Bookings"; sleep 7
ensure_app "en bookings"; adb exec-out screencap -p > "$OUTD/s22-bookings-real.png"
for n in 2 3; do adb shell input swipe 160 500 160 150 400; sleep 2; adb exec-out screencap -p > "$OUTD/s22-bookings-real-$n.png"; done
# ---------- a real phone width (360dp) with large system font (1.3) ----------
adb shell wm size 1080x2160 > /dev/null 2>&1
adb shell wm density 480 > /dev/null 2>&1
adb shell settings put system font_scale 1.3 > /dev/null 2>&1
adb shell am force-stop $PKG; sleep 1
adb shell am start -n "$ACT" --es jst_lang en --es jst_cur USD > /dev/null 2>&1; sleep 14
tap_text "Skip"; sleep 5
adb exec-out screencap -p > "$OUTD/s30-360dp-home.png"
adb shell input swipe 160 700 160 260 900; sleep 2
adb exec-out screencap -p > "$OUTD/s30-360dp-home-2.png"
adb shell input swipe 160 700 160 260 900; sleep 2
adb exec-out screencap -p > "$OUTD/s30-360dp-home-3.png"
tap_text "=Explore"; sleep 4
adb exec-out screencap -p > "$OUTD/s30-360dp-explore.png"
tap_text "Account"; sleep 4
adb exec-out screencap -p > "$OUTD/s30-360dp-account.png"
# tap_nav: tap a bottom-nav item by its exact label, ignoring page text with the same word.
tap_nav() {
  for try in 1 2 3; do
    adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1
    adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1 && break
    sleep 2
  done
  xy=$(python3 - "$1" <<'NAVPY'
import re,sys
x=open('/tmp/u.xml',encoding='utf-8').read()
q=" ".join(sys.argv[1].split()).lower()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    t=" ".join(m.group(1).split()).lower()
    a,b,c,d=map(int,m.groups()[1:])
    if t==q and (b+d)//2>1400:
        print((a+c)//2,(b+d)//2); break
NAVPY
)
  if [ -n "$xy" ]; then adb shell input tap $xy; echo "tap nav '$1' at: [$xy]"; else echo "tap nav '$1' at: []"; fi
}


# the two legal pages the app carries, reached from the About card at the bottom of this screen.
# No back key: that leaves the app. Scroll to the card, tap, screenshot, then return through the nav.
# scroll_back_to_about: leave the legal page, go to Account, scroll to the About card and
# report whether a link with the given label is on screen. Returns 1 if it never appears.
scroll_back_to_about() {
  want="$1"
  for attempt in 1 2 3; do
    tap_nav "Account"; sleep 5
    for n in 1 2 3 4 5 6 7 8; do adb shell input swipe 160 900 160 260 400; sleep 1; done
    adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1
    adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1
    if python3 -c "import re,sys;x=open('/tmp/u.xml',encoding='utf-8').read();t=[' '.join(m.group(1).split()).lower() for m in re.finditer(r'text=\"([^\"]*)\"',x)];sys.exit(0 if '$want'.lower() in t else 1)"; then return 0; fi
    echo "retry: $want not on screen (attempt $attempt)"
  done
  return 1
}
for n in 1 2 3 4 5 6 7 8; do adb shell input swipe 160 900 160 260 400; sleep 1; done
tap_text "Privacy"; sleep 4
adb exec-out screencap -p > "$OUTD/s30-360dp-privacy.png"
scroll_back_to_about "Terms"
tap_text "Terms"; sleep 4
adb exec-out screencap -p > "$OUTD/s30-360dp-terms.png"
tap_nav "Account"; sleep 4
tap_text "My Bookings"; sleep 4
adb exec-out screencap -p > "$OUTD/s30-360dp-bookings.png"
adb shell am force-stop $PKG; sleep 1
adb shell am start -n "$ACT" --es jst_lang ar --es jst_cur USD > /dev/null 2>&1; sleep 14
tap_text "تخطي"; sleep 5
adb exec-out screencap -p > "$OUTD/s30-360dp-home-ar.png"
adb shell input swipe 160 700 160 260 900; sleep 2
adb exec-out screencap -p > "$OUTD/s30-360dp-home-ar-2.png"
adb shell wm size reset > /dev/null 2>&1
adb shell wm density reset > /dev/null 2>&1
adb shell settings put system font_scale 1.0 > /dev/null 2>&1
# ---------- staff / admin pass (ZZTEST admin account) ----------
# Bottom-nav fallback: tap by text, and if the label is not on screen tap its x on the nav bar.
navtap() {
  out=$(tap_text "$1" | tail -1)
  case "$out" in
    *"at: []"*) say "navtap fallback: $1 -> x=$2"; adb shell input tap $2 591 ;;
  esac
}
adb shell am force-stop $PKG; sleep 1
adb shell am start -n "$ACT" --es jst_lang en --es jst_cur USD >> "$SUM" 2>&1; sleep 12; ensure_app "after en restart"
tap_text "Skip"; sleep 3
tap_text "Account"; sleep 4
tap_scroll "=Sign out"; sleep 6
adb exec-out screencap -p > "$OUTD/s39-after-signout.png"
tap_text "=Sign in"; sleep 5
adb exec-out screencap -p > "$OUTD/s39b-login-form.png"
tap_text "Email"; sleep 2
adb shell input text "zezofawzi1+zzadmin@gmail.com"; sleep 1
tap_text "Password"; sleep 1
adb shell input text "${ZZ_PASS}"; sleep 1
adb shell input keyevent 4; sleep 2
adb exec-out screencap -p > "$OUTD/s39c-login-filled.png"
tap_text "=Sign in"; sleep 14
adb exec-out screencap -p > "$OUTD/s39d-staff-onboarding.png"
tap_text "Skip"; sleep 5
tap_text "Skip"; sleep 3
adb exec-out screencap -p > "$OUTD/s40-admin-home.png"
for n in 2 3; do adb shell input swipe 160 500 160 160 400; sleep 2; adb exec-out screencap -p > "$OUTD/s40-admin-home-$n.png"; done
navtap "=Manage" 96; sleep 6
adb exec-out screencap -p > "$OUTD/s41-admin-manage.png"
for n in 2 3; do adb shell input swipe 160 500 160 160 400; sleep 2; adb exec-out screencap -p > "$OUTD/s41-admin-manage-$n.png"; done
navtap "My Bookings" 160; sleep 6
adb exec-out screencap -p > "$OUTD/s42-admin-bookings.png"
for n in 2 3; do adb shell input swipe 160 500 160 160 400; sleep 2; adb exec-out screencap -p > "$OUTD/s42-admin-bookings-$n.png"; done
navtap "=Reviews" 224; sleep 6
adb exec-out screencap -p > "$OUTD/s43-admin-reviews.png"
for n in 2 3; do adb shell input swipe 160 500 160 160 400; sleep 2; adb exec-out screencap -p > "$OUTD/s43-admin-reviews-$n.png"; done
navtap "=Profile" 288; sleep 6
adb exec-out screencap -p > "$OUTD/s44-admin-profile.png"
for n in 2 3; do adb shell input swipe 160 500 160 160 400; sleep 2; adb exec-out screencap -p > "$OUTD/s44-admin-profile-$n.png"; done
# ---------- cash collection: type the ticket code, record a partial payment ----------
codes() {
  adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1
  adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1
  python3 - <<'PYCODE'
import re
x = open('/tmp/u.xml', encoding='utf-8').read()
seen = []
for m in re.finditer(r'text="([^"]{3,90})"', x):
    for c in re.findall(r'[A-Z0-9]{6}', m.group(1)):
        if any(ch.isdigit() for ch in c) and any(ch.isalpha() for ch in c) and c not in seen:
            seen.append(c)
print(' '.join(seen[:6]))
PYCODE
}
navtap "My Bookings" 160; sleep 6
adb exec-out screencap -p > "$OUTD/s42b-admin-bookings-top.png"
CODES=$(codes)
say "visible booking codes: [$CODES]"
COLLECTED=""
for code in $CODES; do
  say "-- trying ticket $code"
  tap_text "Scan ticket"; sleep 5
  adb exec-out screencap -p > "$OUTD/s50-scan-sheet.png"
  tap_text "Ticket code"; sleep 2
  adb shell input text "$code"; sleep 1
  adb shell input keyevent 4; sleep 2
  tap_text "=Find booking"; sleep 8
  adb exec-out screencap -p > "$OUTD/s51-collect-sheet-$code.png"
  adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1
  adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1
  on_sheet=no
  if grep -q 'Paid so far' /tmp/u.xml && ! grep -q 'already paid in full' /tmp/u.xml; then on_sheet=yes; fi
  sheet_field=$(field_text | head -1)
  say "sheet for $code: collect=$on_sheet amount field=[$sheet_field]"
  if [ "$on_sheet" != "yes" ] || [ -z "$sheet_field" ]; then
    say "$code has no balance to collect"
    tap_text "Close"; sleep 3; tap_text "Cancel"; sleep 3
    continue
  fi
  # The amount field cannot be read back through uiautomator (it reports its hint), so the
  # screenshot is the evidence for the typed value and the sheet itself is the proof.
  paid=""
  for attempt in 1 2; do
    set_amount; sleep 2
    adb exec-out screencap -p > "$OUTD/s51b-collect-amount.png"
    adb shell uiautomator dump /sdcard/u4.xml > /dev/null 2>&1; adb pull /sdcard/u4.xml /tmp/u4.xml > /dev/null 2>&1
    if grep -q 'Confirm cash received' /tmp/u4.xml; then
      tap_text "=Confirm cash received"; sleep 10
    else
      say "Confirm cash received is not on screen, not tapping"
    fi
    adb exec-out screencap -p > "$OUTD/s52-collect-done.png"
    adb shell uiautomator dump /sdcard/u3.xml > /dev/null 2>&1; adb pull /sdcard/u3.xml /tmp/u3.xml > /dev/null 2>&1
    paid=$(python3 - <<'PYPAID'
import re
try:
    x=open('/tmp/u3.xml',encoding='utf-8').read()
except Exception:
    raise SystemExit
m=re.search(r'text="Paid so far"(.{0,800})', x, re.S)
if not m:
    print('')
    raise SystemExit
vals=re.findall(r'text="([^"]*)"', m.group(1))
print(vals[0] if vals else '')
PYPAID
)
    say "after confirm attempt $attempt, Paid so far = [$paid]"
    case "$paid" in
      ""|0*) sleep 2 ;;
      *) break ;;
    esac
  done
  say "after confirm sheet dump:"
  python3 - <<'PYDUMP' | tee -a "$SUM"
import re
x = open('/tmp/u3.xml', encoding='utf-8').read()
i = x.find('Paid so far')
print('  ' + (re.sub(r'\s+', ' ', x[i:i+500])[:300] if i > 0 else 'sheet closed'))
PYDUMP
  case "$paid" in
    ""|0*) say "confirm did not change Paid so far" ;;
    *) COLLECTED=$code ;;
  esac
  break
done
say "partial payment recorded on: [$COLLECTED]"
for n in 2 3; do adb shell input swipe 160 500 160 160 400; sleep 2; adb exec-out screencap -p > "$OUTD/s52-collect-done-$n.png"; done

# ---------- admin cancels the ZZTEST bookings from the in-app screen ----------
# Only bookings whose own detail sheet shows ZZTEST are touched; anything else is skipped.
navtap "My Bookings" 160; sleep 6
adb shell uiautomator dump /sdcard/l.xml > /dev/null 2>&1; adb pull /sdcard/l.xml /tmp/list.xml > /dev/null 2>&1
zztest_near() {
  python3 - "$1" <<'PYNEAR'
import re,sys
code=sys.argv[1]
try:
    x=open('/tmp/list.xml',encoding='utf-8').read()
except Exception:
    raise SystemExit(1)
joined=" | ".join(t for t in re.findall(r'text="([^"]*)"',x) if t.strip())
i=joined.find(code)
raise SystemExit(0 if i>=0 and 'ZZTEST' in joined[max(0,i-300):i+300] else 1)
PYNEAR
}
BEFORE=$(codes)
say "admin bookings on screen before cleanup: [$BEFORE]"
CANCELLED=""
for code in $BEFORE; do
  say "-- opening booking $code"
  tap_text "$code"; sleep 5
  adb exec-out screencap -p > "$OUTD/s60-open-$code.png"
  adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1
  adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1
  if ! grep -q 'ZZTEST' /tmp/u.xml && ! zztest_near "$code"; then
    say "$code is not a ZZTEST booking, left alone"
    tap_btn "Close"; sleep 3
    continue
  fi
  if grep -qi 'cancelled' /tmp/u.xml; then
    say "$code is already cancelled, left alone"
    tap_btn "Close"; sleep 3
    continue
  fi
  say "$code is a ZZTEST booking, cancelling from the app screen"
  tap_btn "Cancel booking"; sleep 4
  adb exec-out screencap -p > "$OUTD/s61-confirm-$code.png"
  tap_btn_last "Cancel booking"; sleep 8
  adb exec-out screencap -p > "$OUTD/s62-after-cancel-$code.png"
  # reopen the booking: the sheet is the only place that says whether it is really cancelled
  tap_btn "Close"; sleep 3
  tap_text "$code"; sleep 6
  adb exec-out screencap -p > "$OUTD/s62b-reopen-$code.png"
  adb shell uiautomator dump /sdcard/u2.xml > /dev/null 2>&1
  adb pull /sdcard/u2.xml /tmp/u2.xml > /dev/null 2>&1
  if grep -qi 'cancelled' /tmp/u2.xml; then
    CANCELLED="$CANCELLED $code"
    say "$code cancelled"
  else
    say "$code: the screen does not show it cancelled"
  fi
done
say "cancelled from the app: [$CANCELLED]"
# admin in Arabic (bottom nav mirrors in RTL)
adb shell am force-stop $PKG; sleep 1
adb shell am start -n "$ACT" --es jst_lang ar --es jst_cur USD > /dev/null 2>&1; sleep 14
tap_text "تخطي"; sleep 4
adb exec-out screencap -p > "$OUTD/s45-admin-home-ar.png"
for n in 2 3; do adb shell input swipe 160 500 160 160 400; sleep 2; adb exec-out screencap -p > "$OUTD/s45-admin-home-ar-$n.png"; done
navtap "=الإدارة" 224; sleep 6
adb exec-out screencap -p > "$OUTD/s46-admin-manage-ar.png"
navtap "حجوزاتي" 160; sleep 6
adb exec-out screencap -p > "$OUTD/s47-admin-bookings-ar.png"
navtap "=التقييمات" 96; sleep 6
adb exec-out screencap -p > "$OUTD/s48-admin-reviews-ar.png"
# ---------- back to the tourist: the partial payment shows on their booking ----------
adb shell am force-stop $PKG; sleep 1
adb shell am start -n "$ACT" --es jst_lang en --es jst_cur USD >> "$SUM" 2>&1; sleep 12; ensure_app "after en restart"
tap_text "Skip"; sleep 3
navtap "Account" 288; sleep 4
tap_scroll "=Sign out"; sleep 6
tap_text "=Sign in"; sleep 5
tap_text "Email"; sleep 2
adb shell input text "zezofawzi1+zzbook@gmail.com"; sleep 1
tap_text "Password"; sleep 1
adb shell input text "${ZZ_PASS}"; sleep 1
adb shell input keyevent 4; sleep 2
tap_text "=Sign in"; sleep 12
tap_text "Skip"; sleep 5
tap_text "My Bookings"; sleep 8
adb exec-out screencap -p > "$OUTD/s53-tourist-paid.png"
for n in 2 3; do adb shell input swipe 160 500 160 160 400; sleep 2; adb exec-out screencap -p > "$OUTD/s53-tourist-paid-$n.png"; done
adb shell am force-stop $PKG; sleep 2
adb shell am start -W -n "$ACT" > "$OUTD/rel-start2.log" 2>&1
sleep 3
adb shell am force-stop $PKG; sleep 1
adb shell am start -W -n "$ACT" > "$OUTD/rel-start3.log" 2>&1
adb logcat -d > "$OUTD/rel-logcat-full.txt" 2>&1
say "-- foreground: $(adb shell dumpsys activity activities 2>/dev/null | grep -m1 -E 'mResumedActivity|topResumedActivity' | tr -d '\r')"
say "failures: $FAILS"
say "-- crash lines:"
grep -E "FATAL EXCEPTION|ANR in|Force finishing|Process $PKG.*died" "$OUTD/rel-logcat-full.txt" | head -10 | tee -a "$SUM"
say "(end)"
exit 0






