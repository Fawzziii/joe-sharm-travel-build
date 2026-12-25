#!/usr/bin/env bash
# 1.91 round, item 1: the refund decision reaches the guest while the app is CLOSED. The booking
# carries refundAmount + refundSetAt stamped by the agent for this run; the worker's cron picks it
# up and sends the push. Runs inside the emulator action against the live project with the test
# account only. Every check prints PASS/FAIL; screenshots and dumps are kept as evidence.
set +e
PKG=com.joesharmtravel.app
ACT=$PKG/com.joesharm.travel.MainActivity
OUTD=out-round
SUM="$OUTD/qa-1.91-refund.txt"
mkdir -p "$OUTD"; : > "$SUM"
say(){ echo "$@" | tee -a "$SUM"; }
FAILS=0
fail(){ echo "FAIL: $*" | tee -a "$SUM"; FAILS=$((FAILS+1)); }
pass(){ echo "PASS: $*" | tee -a "$SUM"; }
note(){ echo "note: $*" | tee -a "$SUM"; }
[ -n "$ZZ_PASS" ] || { say "ZZ_PASS missing"; exit 1; }
NEW_APK="$(find "$OUTD" -name '*.apk' | head -n 1)"
[ -n "$NEW_APK" ] || { say "no APK under $OUTD"; exit 1; }
say "apk under test: $NEW_APK ($(stat -c%s "$NEW_APK") bytes)"

for k in animator_duration_scale transition_animation_scale window_animation_scale; do
  adb shell settings put global $k 0 >/dev/null 2>&1
done
# uiautomator blocks while the app animates, so every dump is wrapped in a hard timeout.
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
wait_text(){ local t="$1" n="${2:-40}" start; start=$(date +%s); while [ $(( $(date +%s) - start )) -lt "$n" ]; do [ "$(has_text "$t")" = yes ] && return 0; sleep 1; done; return 1; }
wait_exact(){ local t="$1" n="${2:-40}" start; start=$(date +%s); while [ $(( $(date +%s) - start )) -lt "$n" ]; do [ "$(has_exact "$t")" = yes ] && return 0; sleep 1; done; return 1; }
xy_of(){ python3 - "$1" <<'PY'
import re,sys
q=" ".join(sys.argv[1].split()).lower()
x=open('/tmp/u.xml',encoding='utf-8').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if q in " ".join(m.group(1).split()).lower():
        a,b,c,d=map(int,m.groups()[1:]); print((a+c)//2,(b+d)//2); raise SystemExit
PY
}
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
tap_text(){ local t="$1"; wait_text "$t" 40 || { say "tap '$t': never appeared"; return 1; }
  local xy; xy=$(xy_of "$t"); say "tap '$t' at [$xy]"; [ -n "$xy" ] && adb shell input tap $xy; }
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
clear_edit_at(){ local i="$1"; tap_edit "$i"; sleep 1; adb shell input keyevent KEYCODE_MOVE_END >/dev/null 2>&1
  for j in $(seq 1 8); do adb shell input keyevent 67; done; sleep 1; }
scroll_to(){ local t="$1" i=0; while [ $i -lt 6 ]; do [ "$(has_text "$t")" = yes ] && return 0
  adb shell input swipe $((SW/2)) $((SH*7/10)) $((SW/2)) $((SH*25/100)) 400; sleep 2; i=$((i+1)); done; return 1; }
screen_text(){ dump; python3 - <<'PY'
import re
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: print(""); raise SystemExit
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:1600])
PY
}
line_with(){ dump; python3 - "$1" <<'PY'
import re,sys
pat=sys.argv[1]
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: print(""); raise SystemExit
for t in re.findall(r'text="([^"]+)"',x):
    if re.search(pat, t, re.I): print(t); raise SystemExit
print("")
PY
}
# The enabled state of the button that commits the booking ("Book for ..."), read from the node.
book_btn(){ dump; python3 - <<'PY'
import re
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: print("none"); raise SystemExit
for m in re.finditer(r'<node[^>]*>',x):
    s=m.group(0); t=re.search(r'text="([^"]*)"',s)
    if t and t.group(1).lower().startswith("book for"):
        e=re.search(r'enabled="(true|false)"',s); print(e.group(1) if e else "?"); raise SystemExit
print("none")
PY
}
SIZE=$(adb shell wm size | tr -d '\r' | sed 's/.*: //'); SW=${SIZE%x*}; SH=${SIZE#*x}
say "screen ${SW}x${SH}"

install_apk(){ adb uninstall "$PKG" >/dev/null 2>&1; adb install -r "$1" > "$OUTD/install.log" 2>&1
  adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1; }
launch(){ adb shell am force-stop $PKG; sleep 2; adb shell am start -W -n "$ACT" --es jst_lang en >/dev/null 2>&1; sleep 8
  adb shell am force-stop com.google.android.googlesdkSetup >/dev/null 2>&1
  wait_exact "Allow" 6 && { xy=$(xy_of "Allow"); [ -n "$xy" ] && adb shell input tap $xy; }
  wait_exact "While using the app" 6 && { xy=$(xy_of "While using the app"); [ -n "$xy" ] && adb shell input tap $xy; }
  wait_exact "OK" 6 && { xy=$(xy_of "OK"); [ -n "$xy" ] && adb shell input tap $xy; }; }
signin(){ tap_exact "Sign in"; wait_text "Email" 30 || { fail "sign-in form did not open"; return 1; }
  clear_edit_at 0; adb shell input text "zezofawzi1+zzbook@gmail.com"; sleep 2
  tap_edit 1; sleep 1; adb shell input text "${ZZ_PASS}"; sleep 2; adb shell input keyevent 4; sleep 2
  tap_exact "Sign in"; sleep 15
  if [ "$(has_text 'Your phone number')" = yes ]; then clear_edit_at 0; adb shell input text "201000000001"; sleep 1
    adb shell input keyevent 4; sleep 2; tap_exact "Save"; sleep 12; fi
  for i in 1 2 3; do [ "$(has_exact Skip)" = yes ] && { tap_exact "Skip"; sleep 3; }; done; return 0; }
# A stray back press can leave the app: if the tabs are not on screen, bring the app back.
ensure_app(){ if [ "$(has_text 'Explore')" = yes ] || [ "$(has_text 'Bookings')" = yes ]; then return 0; fi
  say "the app is not in front: relaunching"; adb shell am force-stop $PKG; sleep 2
  adb shell am start -W -n "$ACT" --es jst_lang en >/dev/null 2>&1; sleep 7
  wait_exact "Explore" 30 || wait_exact "Bookings" 30 || return 1; return 0; }
trip_open(){ [ "$(has_text 'Free cancellation')" = yes ] || [ "$(has_text 'About this trip')" = yes ] || [ "$(has_exact 'Book now')" = yes ]; }
# The list cards are found by their text, not by clickable="true" (the app's cards are plain views
# with a touch listener) and not by a guessed coordinate. The dump is kept on every failure so the
# log carries the screen it saw.
SKIP_WORDS="explore|bookings|account|profile|notifications|settings|home|search|filter|joe sharm"
screen_nodes(){ python3 - <<'PYNODES'
import re
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: print(""); raise SystemExit
out=[]
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    t=m.group(1).strip()
    if t: out.append("%s @ %s,%s" % (t[:40], (int(m.group(2))+int(m.group(4)))//2, (int(m.group(3))+int(m.group(5)))//2))
print(" | ".join(out[:40]))
PYNODES
}
tap_first_card(){ dump || { say "the dump failed"; return 1; }
  local xy; xy=$(python3 - "$SH" <<'PYCARD'
import re,sys
sh=int(sys.argv[1]); skip=re.compile(r'^(explore|bookings|account|profile|notifications|settings)$', re.I)
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: raise SystemExit
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    t=" ".join(m.group(1).split())
    if len(t)<4 or skip.match(t): continue
    a,bb,c,d=map(int,m.groups()[1:])
    if bb < int(sh*0.15) or d > int(sh*0.93): continue
    print((a+c)//2,(bb+d)//2); raise SystemExit
PYCARD
)
  if [ -z "$xy" ]; then say "no tappable text in the list; the screen says: $(screen_nodes)"
    cp /tmp/u.xml "$OUTD/dump-list.xml" 2>/dev/null; return 1; fi
  say "first card at [$xy]"; adb shell input tap $xy; sleep 5; return 0; }
open_trip(){ local i=0
  while [ $i -lt 3 ]; do
    ensure_app || return 1
    [ "$(has_exact 'Explore')" = yes ] && { tap_exact "Explore" >/dev/null 2>&1; sleep 3; }
    i=$((i+1))
    if ! tap_first_card; then say "no card found in the list (attempt $i)"; adb shell input swipe $((SW/2)) $((SH*75/100)) $((SW/2)) $((SH*35/100)) 300; sleep 2; continue; fi
    if trip_open; then return 0; fi
    say "the tap did not open a trip screen (attempt $i): $(screen_text | cut -c1-160)"
  done
  return 1; }
leave_trip(){ adb shell input keyevent 4; sleep 3; ensure_app >/dev/null 2>&1; }

# ============================================================================
# 1.91 item 1: the refund decision reaches the guest while the app is CLOSED.
# The booking carries refundAmount + refundSetAt stamped for this run (set by the agent); the
# worker's cron picks it up and sends the push. This script signs the guest in, force-stops the
# app so it is genuinely closed, then watches the notification shade.
# ============================================================================
say "== 1.91 step 1: install the published build, launch it and sign the guest in =="
install_apk "$NEW_APK"; adb logcat -c; launch
sleep 3
if [ "$(has_exact 'Sign in')" = yes ] || [ "$(has_text 'Continue as guest')" = yes ]; then signin; fi
if wait_exact "Explore" 60 || wait_exact "Bookings" 60; then pass "the build launches and signs in"; else fail "never reached the tabs"; fi
adb exec-out screencap -p > "$OUTD/refund-step1.png"

say "== 1.91 item 1: refund push with the app closed =="
ensure_app || fail "app not reachable"
if [ "$(has_text 'Bookings')" = yes ]; then pass "guest is signed in (Bookings tab present)"; else note "Bookings tab not seen; continuing"; fi
adb exec-out screencap -p > "$OUTD/refund-signed-in.png"

say "closing the app: force-stop $PKG at $(date -u +%H:%M:%SZ)"
adb shell am force-stop $PKG
sleep 3
FG=$(adb shell dumpsys activity activities 2>/dev/null | grep -m1 -i "mResumedActivity" | tr -d '\r')
say "foreground after force-stop: $FG"

say "waiting up to 12 minutes for the refund push (the worker runs every minute)"
FOUND=0; HIT=""
for i in $(seq 1 72); do
  sleep 10
  adb shell dumpsys notification --noredact > /tmp/notif.txt 2>/dev/null
  HIT=$(grep -oE "Refund amount set[^\"]*|Refund sent[^\"]*|No refund for booking[^\"]*" /tmp/notif.txt | head -n 1)
  if [ -n "$HIT" ]; then FOUND=1; break; fi
done
if [ "$FOUND" = 1 ]; then
  pass "refund notification arrived while the app was closed: [$HIT]"
  grep -n -iE "refund" /tmp/notif.txt | head -n 30 > "$OUTD/refund-notif.txt"
else
  fail "no refund notification within 12 minutes with the app closed"
  cp /tmp/notif.txt "$OUTD/notif-dump.txt" 2>/dev/null
  adb shell dumpsys notification --noredact | grep -iE "package=com.joesharmtravel.app" -A3 | head -n 40 > "$OUTD/refund-notif-none.txt"
fi
FG2=$(adb shell dumpsys activity activities 2>/dev/null | grep -m1 -i "mResumedActivity" | tr -d '\r')
say "foreground at the end: $FG2"
case "$FG2" in *joesharm*) fail "the app was in front, so this did not prove a closed-app push";; *) pass "the app stayed closed through the wait";; esac

say "== result: FAILS=$FAILS =="
exit 0
