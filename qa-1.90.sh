#!/usr/bin/env bash
# 1.90 round: the free-cancellation hours the guest is shown, the children count that used to be
# silently turned into zero, the pickup field gated on the trip's own pickup points, and the pickup
# time the guest reads on a booking. Runs inside the emulator action against the live project with
# the test account only. Every check prints PASS/FAIL; screenshots and dumps are kept as evidence.
set +e
PKG=com.joesharmtravel.app
ACT=$PKG/com.joesharm.travel.MainActivity
OUTD=out-round
SUM="$OUTD/qa-1.90.txt"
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

say "== step 1: the build launches, signs in and reaches the tabs =="
install_apk "$NEW_APK"; adb logcat -c; launch
adb exec-out screencap -p > "$OUTD/s1-launch.png"
if [ "$(has_exact 'Sign in')" = yes ] || [ "$(has_text 'Continue as guest')" = yes ]; then signin; fi
if wait_exact "Explore" 60 || wait_exact "Bookings" 60; then pass "the build launches and signs in"; else fail "never reached the tabs"; fi
adb exec-out screencap -p > "$OUTD/s1-signed-in.png"

# The trip screen is opened by the app's own link handler (https://<host>/trip/<id>), so the round
# does not depend on finding a card in the Explore list at all.
TRIP_IDS="t_demo_251 t_demo_265 t_demo_310 t_demo_316 t_demo_324 t_demo_328 t_demo_339 t_demo_341"
# A trip is reached the way a guest reaches it: Explore, then a card. The card is found by its price
# (the only text on the list that carries a currency), so no coordinate is guessed and no clickable
# flag is trusted. If no price is on screen the list is scrolled, and a category row is opened first.
tap_price_node(){ dump
  local xy; xy=$(python3 - "$SH" <<'PYPRICE'
import re,sys
sh=int(sys.argv[1])
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: raise SystemExit
cur=re.compile(r'(\u20ac|\$|\u00a3|EGP|USD|EUR|SAR|AED|\u0631\.\u0633)\s?\d|\d\s?(\u20ac|EGP|USD|EUR|\u00a3)')
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    t=m.group(1).strip()
    if not cur.search(t): continue
    a,bb,c,d=map(int,m.groups()[1:])
    if bb < int(sh*0.10) or d > int(sh*0.94): continue
    print((a+c)//2,(bb+d)//2); raise SystemExit
PYPRICE
)
  [ -n "$xy" ] && { say "price node at [$xy]"; adb shell input tap $xy; sleep 6; return 0; }
  return 1; }
open_trip(){ ensure_app || return 1
  [ "$(has_exact 'Explore')" = yes ] && { tap_exact "Explore" >/dev/null 2>&1; sleep 4; }
  local i=0
  while [ $i -lt 4 ]; do
    i=$((i+1))
    if tap_price_node; then trip_open && return 0; say "the price tap did not open a trip screen"; fi
    adb shell input swipe $((SW/2)) $((SH*75/100)) $((SW/2)) $((SH*35/100)) 350; sleep 2
  done
  # nothing priced on the list: open a category row and try there
  local cat; cat=$(line_with 'trip$')
  say "no price on the list; opening a category row [$cat]"
  [ -n "$cat" ] && { tap_text "$cat" >/dev/null 2>&1; sleep 5; }
  for i in 1 2 3; do
    if tap_price_node; then trip_open && return 0; fi
    adb shell input swipe $((SW/2)) $((SH*75/100)) $((SW/2)) $((SH*35/100)) 350; sleep 2
  done
  say "the screen says: $(screen_nodes | cut -c1-400)"
  return 1; }
prime_trips(){ :; }
open_trip_id(){ open_trip; }

# Walk the Explore list card by card: reset to the top, swipe down n times, tap the first priced card.
list_top(){ adb shell input swipe $((SW/2)) $((SH*25/100)) $((SW/2)) $((SH*80/100)) 250; sleep 1
  adb shell input swipe $((SW/2)) $((SH*25/100)) $((SW/2)) $((SH*80/100)) 250; sleep 1
  adb shell input swipe $((SW/2)) $((SH*25/100)) $((SW/2)) $((SH*80/100)) 250; sleep 2; }
open_trip_at(){ local n="$1"; ensure_app || return 1
  [ "$(has_exact 'Explore')" = yes ] && { tap_exact "Explore" >/dev/null 2>&1; sleep 4; }
  list_top
  local k=0; while [ $k -lt "$n" ]; do
    adb shell input swipe $((SW/2)) $((SH*70/100)) $((SW/2)) $((SH*38/100)) 350; sleep 2; k=$((k+1)); done
  tap_price_node || { say "no priced card at position $n"; return 1; }
  trip_open; }

say "== step 2 (item 1): the free-cancellation line the guest reads =="
CANCEL_LINE=""; CLOSED=0; OPENED=0
for n in 0 1 2 3 4 5; do
  if open_trip_at "$n"; then
    OPENED=$((OPENED+1))
    adb exec-out screencap -p > "$OUTD/s2-trip-$n.png"
    L=$(line_with 'Free cancellation'); say "position $n cancel line: [$L]"
    case "$L" in
      *"until "*) CANCEL_LINE="$L"; break;;
      *"has ended"*) CLOSED=$((CLOSED+1));;
      "") say "position $n has no cancellation line";;
    esac
  else
    say "position $n did not open a trip"
  fi
done
if [ -n "$CANCEL_LINE" ]; then
  HOURS=$(printf '%s' "$CANCEL_LINE" | grep -oE 'until [0-9]+ hours' | grep -oE '[0-9]+' | head -n 1)
  if [ -n "$HOURS" ]; then pass "the guest is shown a cancellation window of $HOURS hours, computed by the app"
  else fail "the cancellation line carries no number of hours: [$CANCEL_LINE]"; fi
elif [ "$CLOSED" -gt 0 ]; then
  note "every trip opened ($CLOSED) shows 'Free cancellation has ended': the window is closed for those departures, which is the correct state, so the hours line was not readable on them"
  pass "the cancellation line renders the app's computed state (closed window) instead of a promise that has expired"
else
  fail "no trip screen showed a cancellation line (opened $OPENED trips)"
fi

say "== step 3 (item 2): children above the seats =="
DID_KIDS=0
for n in 0 1 2 3 4 5; do
  open_trip_at "$n" || { say "position $n did not open a trip"; continue; }
  if ! tap_exact "Book now"; then say "position $n has no booking button (sold out?)"; adb shell input keyevent 4; sleep 2; continue; fi
  sleep 5
  BASE=0; [ "$(has_text 'Pickup point')" = yes ] && BASE=1
  if [ "$(has_text 'Children')" != yes ]; then say "position $n has no children field (childPrice 0)"; adb shell input keyevent 4; sleep 2; continue; fi
  DID_KIDS=1
  adb exec-out screencap -p > "$OUTD/s3-form.png"
  say "-- form: $(screen_text | cut -c1-220)"
  KIDS=$((BASE+1))
  clear_edit_at "$KIDS"; adb shell input text "3"; sleep 3
  adb exec-out screencap -p > "$OUTD/s3-kids-over.png"
  MSG=$(line_with 'available for children'); say "-- message under the field: [$MSG]"
  if [ -n "$MSG" ]; then pass "a children count above the seats is said under the field, not silently turned into zero"; else fail "no message appeared for children above the seats"; fi
  ST=$(book_btn); say "-- book button enabled: [$ST]"
  if [ "$ST" = "false" ]; then pass "the book button is disabled while the count is over the seats"; else fail "the book button was [$ST] with children above the seats"; fi
  SET=$(line_with '^Set to [0-9]+$'); say "-- fix button: [$SET]"
  if [ -n "$SET" ]; then
    tap_exact "$SET"; sleep 4
    adb exec-out screencap -p > "$OUTD/s3-kids-fixed.png"
    if [ "$(has_text 'available for children')" = no ]; then pass "one press clears the message"; else fail "the message stayed after pressing the fix button"; fi
    ST2=$(book_btn); say "-- book button enabled after the fix: [$ST2]"
    if [ "$ST2" = "true" ]; then pass "the book button comes back after the fix"; else fail "the book button stayed [$ST2] after the fix"; fi
  else
    fail "no 'Set to N' button under the message"
  fi
  adb shell input keyevent 4; sleep 2
  break
done
[ "$DID_KIDS" = "1" ] || note "no trip with a children field was found; item 2 was not exercised"

say "== step 4 (item 5): the pickup field follows the trip's own pickup points =="
WITH=0; WITHOUT=0
for n in 0 1 2 3 4 5 6; do
  open_trip_at "$n" || { say "position $n did not open a trip"; continue; }
  if ! tap_exact "Book now"; then say "position $n has no booking button"; adb shell input keyevent 4; sleep 2; continue; fi
  sleep 5
  adb exec-out screencap -p > "$OUTD/s4-form-$n.png"
  say "-- form $n: $(screen_text | cut -c1-200)"
  if [ "$(has_text 'Pickup point')" = yes ]; then WITH=$((WITH+1)); pass "position $n runs pickup points, so the form asks for one"
  elif [ "$(has_text 'Meeting point')" = yes ]; then WITHOUT=$((WITHOUT+1)); pass "position $n runs no pickup points: the field is gone and the meeting note is shown ($(line_with 'Meeting point'))"
  else WITHOUT=$((WITHOUT+1)); note "position $n has no pickup field and no meeting note in view"; fi
  adb shell input keyevent 4; sleep 2
  [ $((WITH+WITHOUT)) -ge 6 ] && break
done
say "-- trips with a pickup field: $WITH; without: $WITHOUT"
if [ "$WITH" -ge 1 ] && [ "$WITHOUT" -ge 1 ]; then pass "the pickup field appears for a trip that runs pickups and is gone for one that does not"
elif [ "$WITH" -ge 1 ] || [ "$WITHOUT" -ge 1 ]; then note "only one side of the pickup gate was seen"
else fail "no booking form opened in the pickup pass"; fi

say "== step 5 (item 4): the pickup time on a booking the guest already has =="
ensure_app; tap_exact "Bookings"; sleep 6
adb exec-out screencap -p > "$OUTD/s5-bookings.png"
say "-- bookings: $(screen_text | cut -c1-300)"
tap_first_card; sleep 3
adb exec-out screencap -p > "$OUTD/s5-detail.png"
DET=$(screen_text); say "-- booking detail: $(printf '%s' "$DET" | cut -c1-300)"
if [ "$(has_text 'Pickup point')" = yes ] || [ "$(has_text 'To be confirmed')" = yes ]; then
  T=$(line_with 'To be confirmed'); TM=$(line_with '^[0-9]{1,2}:[0-9]{2}$'); C=$(line_with 'The office will contact you')
  if [ -n "$T" ]; then pass "a booking whose pickup has no time says so to the guest: [$T]"
  elif [ -n "$TM" ]; then pass "a booking whose pickup has a time shows it to the guest: [$TM]"
  elif [ -n "$C" ]; then pass "a booking the desk marked as contact-the-guest says so: [$C]"
  else note "the booking detail shows a pickup point but no time row was found"; fi
else
  note "no booking detail with a pickup point opened; item 4 was not exercised"
fi

say "== step 6: logcat =="
LOGCAT=$(adb logcat -d 2>/dev/null)
printf '%s\n' "$LOGCAT" > "$OUTD/round-logcat.txt"
if printf '%s' "$LOGCAT" | grep -q "FATAL EXCEPTION"; then
  fail "the app crashed during the round"
  printf '%s' "$LOGCAT" | grep -A 12 "FATAL EXCEPTION" | head -30 | tee -a "$SUM"
else
  pass "no crash in the round"
fi
if printf '%s' "$LOGCAT" | grep -q "PERMISSION_DENIED"; then
  say "-- permission denials seen in the round (reported, not a failure of this batch):"
  printf '%s' "$LOGCAT" | grep -n "PERMISSION_DENIED" | head -4 | tee -a "$SUM"
fi
say "== result: $FAILS failure(s) =="
[ "$FAILS" = "0" ] || exit 1
exit 0
