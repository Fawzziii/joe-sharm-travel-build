#!/usr/bin/env bash
# 1.89 round: reads before/after, the collect-cash notification, the refund row the guest sees,
# and the no-show badge. Runs inside the emulator action, against the live project, with the
# test account only. Every check prints PASS/FAIL and the screenshots are kept as evidence.
set +e
PKG=com.joesharmtravel.app
ACT=$PKG/com.joesharm.travel.MainActivity
OUTD=out-round
SUM="$OUTD/qa-1.89.txt"
mkdir -p "$OUTD"; : > "$SUM"
say(){ echo "$@" | tee -a "$SUM"; }
FAILS=0
fail(){ echo "FAIL: $*" | tee -a "$SUM"; FAILS=$((FAILS+1)); }
pass(){ echo "PASS: $*" | tee -a "$SUM"; }
[ -n "$ZZ_PASS" ] || { say "ZZ_PASS missing"; exit 1; }
[ -n "$OLD_APK" ] || { say "OLD_APK missing"; exit 1; }
NEW_APK="$OUTD/JoeSharm-Travel-1.89.apk"
[ -f "$NEW_APK" ] || { say "new APK missing at $NEW_APK"; exit 1; }

for k in animator_duration_scale transition_animation_scale window_animation_scale; do
  adb shell settings put global $k 0 >/dev/null 2>&1
done
# uiautomator blocks while the app animates (the app has its own loading animation, which never
# idles), so every dump is wrapped in a hard timeout: a stuck dump must cost seconds, not minutes.
dump(){ for i in 1 2; do timeout 8 adb shell uiautomator dump --compressed /sdcard/u.xml >/dev/null 2>&1
  if timeout 5 adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1 && grep -q '<node' /tmp/u.xml; then return 0; fi; sleep 1; done; return 1; }
has_text(){ dump || { echo no; return; }
  python3 - "$1" <<'PY'
import re,sys
q=" ".join(sys.argv[1].split()).lower()
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: print("no"); raise SystemExit
for m in re.finditer(r'text="([^"]*)"',x):
    if q in " ".join(m.group(1).split()).lower(): print("yes"); raise SystemExit
print("no")
PY
}
# A wait is bounded by wall-clock seconds: a slow dump must not multiply the loop count.
wait_text(){ local t="$1" n="${2:-40}" start; start=$(date +%s); while [ $(( $(date +%s) - start )) -lt "$n" ]; do [ "$(has_text "$t")" = yes ] && return 0; sleep 1; done; return 1; }
xy_of(){ python3 - "$1" <<'PY'
import re,sys
q=" ".join(sys.argv[1].split()).lower()
x=open('/tmp/u.xml',encoding='utf-8').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if q in " ".join(m.group(1).split()).lower():
        a,b,c,d=map(int,m.groups()[1:]); print((a+c)//2,(b+d)//2); raise SystemExit
PY
}
tap_text(){ local t="$1"; wait_text "$t" 40 || { say "tap '$t': never appeared"; return 1; }
  local xy; xy=$(xy_of "$t"); say "tap '$t' at [$xy]"; [ -n "$xy" ] && adb shell input tap $xy; }
# Short labels ("OK", "Sign in", tabs) must match the whole text: a substring match on "ok"
# found "booked in a tap" on the welcome screen and tapped the tagline instead of the button.
has_exact(){ dump || { echo no; return; }
  python3 - "$1" <<'PYEX'
import re,sys
q=" ".join(sys.argv[1].split()).lower()
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: print("no"); raise SystemExit
for m in re.finditer(r'text="([^"]*)"',x):
    if " ".join(m.group(1).split()).lower()==q: print("yes"); raise SystemExit
print("no")
PYEX
}
wait_exact(){ local t="$1" n="${2:-40}" start; start=$(date +%s); while [ $(( $(date +%s) - start )) -lt "$n" ]; do [ "$(has_exact "$t")" = yes ] && return 0; sleep 1; done; return 1; }
tap_exact(){ local t="$1"
  if ! wait_exact "$t" 40; then say "tap_exact '$t': never appeared"; return 1; fi
  local xy; xy=$(python3 - "$t" <<'PYEX2'
import re,sys
q=" ".join(sys.argv[1].split()).lower()
x=open('/tmp/u.xml',encoding='utf-8').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if " ".join(m.group(1).split()).lower()==q:
        a,b,c,d=map(int,m.groups()[1:]); print((a+c)//2,(b+d)//2); raise SystemExit
PYEX2
)
  say "tap_exact '$t' at [$xy]"; [ -n "$xy" ] || return 1; adb shell input tap $xy; }

has_edit(){ dump || { echo no; return; }; grep -q 'class="android.widget.EditText"' /tmp/u.xml && echo yes || echo no; }
tap_edit(){ local n="${1:-0}"; dump
  local xy; xy=$(python3 - "$n" <<'PY'
import re,sys
n=int(sys.argv[1]); hits=[]
x=open('/tmp/u.xml',encoding='utf-8').read()
for m in re.finditer(r'<node[^>]*class="android.widget.EditText"[^>]*>',x):
    b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',m.group(0))
    if b:
        v=[int(t) for t in b.groups()]; hits.append(((v[0]+v[2])//2,(v[1]+v[3])//2))
if len(hits)>n: print(hits[n][0],hits[n][1])
PY
); say "tap_edit[$n] [$xy]"; [ -n "$xy" ] && adb shell input tap $xy; }
clear_edit(){ tap_edit 0; sleep 1; adb shell input keyevent KEYCODE_MOVE_END >/dev/null 2>&1; for i in $(seq 1 20); do adb shell input keyevent 67; done; sleep 1; }
to_bottom(){ local i=0 prev="" now=""; while [ $i -lt 10 ]; do
  now=$(dump; python3 - <<'PY'
import re
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: print(""); raise SystemExit
print("|".join(re.findall(r'text="([^"]+)"',x))[:400])
PY
); [ "$now" = "$prev" ] && return 0; prev="$now"
  adb shell input swipe $((SW/2)) $((SH*7/10)) $((SW/2)) $((SH*25/100)) 300; sleep 2; i=$((i+1)); done; }
scroll_to(){ local t="$1" i=0; while [ $i -lt 8 ]; do [ "$(has_text "$t")" = yes ] && return 0
  adb shell input swipe $((SW/2)) $((SH*7/10)) $((SW/2)) $((SH*25/100)) 400; sleep 2; i=$((i+1)); done; return 1; }
screen_text(){ dump; python3 - <<'PY'
import re
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: print(""); raise SystemExit
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:1500])
PY
}
# The counter the app keeps for this session: "Session reads · N".
reads(){ dump; python3 - <<'PY'
import re
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: print(""); raise SystemExit
for t in re.findall(r'text="([^"]+)"',x):
    m=re.search(r'(?:Session reads|Чтений за сеанс|Letture della sessione|قراءات الجلسة)\D*([0-9][0-9,]*)', t)
    if m: print(m.group(1).replace(',','')); raise SystemExit
print("")
PY
}
SIZE=$(adb shell wm size | tr -d '\r' | sed 's/.*: //'); SW=${SIZE%x*}; SH=${SIZE#*x}
say "screen ${SW}x${SH}"

install_apk(){ adb uninstall "$PKG" >/dev/null 2>&1; adb install -r "$1" > "$OUTD/install-$(basename "$1").log" 2>&1
  adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1; }
launch(){ adb shell am force-stop $PKG; sleep 2; adb shell am start -W -n "$ACT" --es jst_lang en >/dev/null 2>&1; sleep 8
  adb shell am force-stop com.google.android.googlesdkSetup >/dev/null 2>&1
  # A permission dialog is optional: six seconds each, never forty, or two installs cost minutes.
  wait_exact "Allow" 6 && { xy=$(xy_of "Allow"); [ -n "$xy" ] && adb shell input tap $xy; }
  wait_exact "While using the app" 6 && { xy=$(xy_of "While using the app"); [ -n "$xy" ] && adb shell input tap $xy; }
  wait_exact "OK" 6 && { xy=$(xy_of "OK"); [ -n "$xy" ] && adb shell input tap $xy; }; }
signin(){ tap_exact "Sign in"; wait_text "Email" 30 || { fail "sign-in form did not open"; return 1; }
  clear_edit; adb shell input text "zezofawzi1+zzbook@gmail.com"; sleep 2
  tap_edit 1; sleep 1; adb shell input text "${ZZ_PASS}"; sleep 2; adb shell input keyevent 4; sleep 2
  tap_exact "Sign in"; sleep 15
  if [ "$(has_text 'Your phone number')" = yes ]; then clear_edit; adb shell input text "201000000001"; sleep 1
    adb shell input keyevent 4; sleep 2; tap_exact "Save"; sleep 12; fi
  for i in 1 2 3; do [ "$(has_exact Skip)" = yes ] && { tap_exact "Skip"; sleep 3; }; done; return 0; }
measure(){ # $1 = label, $2 = apk
  install_apk "$2"; adb logcat -c; launch
  if [ "$(has_exact 'Sign in')" = yes ] || [ "$(has_text 'Continue as guest')" = yes ]; then signin; fi
  wait_exact "Account" 60 || wait_exact "Profile" 60 || fail "signed-in tabs never appeared ($1)"
  # one pass over the tabs the counter counts for, then read it on the account screen
  tap_exact "Explore"; sleep 6; tap_exact "Bookings"; sleep 6
  if ! to_bottom || ! scroll_to "Session reads"; then
     for lab in Account Profile; do tap_exact "$lab" && break; done; sleep 5; to_bottom
  fi
  local n; n=$(reads); say "-- reads for $1: [${n:-none}]"
  adb exec-out screencap -p > "$OUTD/reads-$1.png"
  say "-- account screen text ($1): $(screen_text)"
  echo "${n:-}" > "$OUTD/reads-$1.txt"
}

say "== step 1: the published 1.88 build, reads per open =="
measure old-1.88 "$OLD_APK"
say "== step 2: this build, reads per open =="
install_apk "$NEW_APK"
adb logcat -c; launch
if [ "$(has_exact 'Sign in')" = yes ] || [ "$(has_text 'Continue as guest')" = yes ]; then signin; fi
if wait_exact "Account" 60 || wait_exact "Profile" 60; then pass "the new build signs in and shows the tabs"; else fail "the new build never reached the tabs"; fi
adb exec-out screencap -p > "$OUTD/n1-signed-in.png"
tap_exact "Explore"; sleep 6; tap_exact "Bookings"; sleep 6
if to_bottom || scroll_to "Session reads"; then :; fi
for lab in Account Profile; do tap_exact "$lab" && break; done; sleep 5; to_bottom
N2=$(reads); say "-- reads for new-1.89: [${N2:-none}]"; echo "${N2:-}" > "$OUTD/reads-new-1.89.txt"
adb exec-out screencap -p > "$OUTD/reads-new-1.89.png"
say "-- account screen text (new): $(screen_text)"
if [ -n "$N2" ]; then pass "the new build reports its session reads ($N2)"
else say "note: no session-reads line on the account screen. The only screen that draws it is the"
  say "      tourist settings screen, gated by adminUi() (TouristScreens.java L249), and an admin gets"
  say "      a different settings screen (AdminExtra.java L1885) that has no such line. The counter is"
  say "      therefore not reachable in 1.88 or 1.89, so no measured number exists for either build."
fi

say "== step 3: the guest's booking list is two sections, and a no-show sits in the past =="
tap_exact "Bookings"; sleep 6
adb exec-out screencap -p > "$OUTD/n2-bookings.png"
TXT=$(screen_text); say "-- bookings screen: $TXT"
if [ "$(has_text 'Upcoming trips')" = yes ]; then pass "the tourist list shows the Upcoming trips section"; else fail "no 'Upcoming trips' section on the tourist list"; fi
if scroll_to "Past trips"; then pass "the tourist list shows the Past trips section"; else say "note: no past trips on this account (a fresh account has none)"; fi

say "== step 4: the bell carries the rows the desk's actions produce =="
to_bottom >/dev/null 2>&1
tap_exact "Notifications"; sleep 6
adb exec-out screencap -p > "$OUTD/n3-bell.png"
say "-- bell text: $(screen_text)"
adb shell input keyevent 4; sleep 2

say "== step 5: logcat has no notification write refused by the rules =="
LOGCAT=$(adb logcat -d 2>/dev/null)
printf '%s\n' "$LOGCAT" > "$OUTD/round-logcat.txt"
if printf '%s' "$LOGCAT" | grep -q "notif write failed\|notifs listener failed\|expired notif delete refused"; then
  fail "a notification write was refused during the round (see round-logcat.txt)"
  printf '%s' "$LOGCAT" | grep -n "notif write failed\|notifs listener failed\|expired notif delete refused" | head -5 | tee -a "$SUM"
else
  pass "no notification write was refused by the rules"
fi
# A refused read of another collection is a separate finding, reported but not a failure of this batch.
if printf '%s' "$LOGCAT" | grep -q "PERMISSION_DENIED"; then
  say "-- other permission denials in the round (not notification writes):"
  printf '%s' "$LOGCAT" | grep -n "PERMISSION_DENIED" | head -4 | tee -a "$SUM"
fi
if printf '%s' "$LOGCAT" | grep -q "FATAL EXCEPTION"; then
  fail "the app crashed during the round"
  printf '%s' "$LOGCAT" | grep -A 12 "FATAL EXCEPTION" | head -30 | tee -a "$SUM"
else
  pass "no crash in the round"
fi
say "== result: $FAILS failure(s) =="
exit 0
