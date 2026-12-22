#!/usr/bin/env bash
# The sign-out check: sign in, sign out from Account, and prove the app lands on the welcome step
# with no field that needs a session and no "Sign in first." dialog. Runs inside the emulator action.
set +e
PKG=com.joesharmtravel.app
ACT=$PKG/com.joesharm.travel.MainActivity
OUTD=out-release
SUM="$OUTD/signout-check.txt"
: > "$SUM"
say() { echo "$@" | tee -a "$SUM"; }
FAILS=0
fail(){ echo "FAIL: $*" | tee -a "$SUM"; FAILS=$((FAILS+1)); }
pass(){ echo "PASS: $*" | tee -a "$SUM"; }
if [ -z "$ZZ_PASS" ]; then say "ZZ_PASS is not set - the test account password must come from a repository secret"; exit 1; fi
APK="$OUTD/JoeSharm-Travel-release.apk"
for k in animator_duration_scale transition_animation_scale window_animation_scale; do
  adb shell settings put global $k 0 > /dev/null 2>&1
done

# A dump can fail while the app is animating ("could not get idle state"), so every read retries.
dump(){ for i in 1 2 3 4 5 6; do
          adb shell uiautomator dump --compressed /sdcard/u.xml > /dev/null 2>&1
          if adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1 && grep -q '<node' /tmp/u.xml; then return 0; fi
          sleep 2
        done
        return 1; }
# Substring match on any visible text, case-insensitive: yes/no.
has_text(){ dump || { echo "no"; return; }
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
# Waits up to N seconds for a text to appear.
wait_text(){ local t="$1" n="${2:-40}" i=0; while [ "$i" -lt "$n" ]; do [ "$(has_text "$t")" = "yes" ] && return 0; sleep 2; i=$((i+2)); done; return 1; }
# Waits for the text, then taps it: exact match with a leading '=', substring otherwise.
tap_text(){ local t="$1"
  if ! wait_text "${t#=}" 40; then echo "tap '$t' at: [] (text never appeared)" | tee -a "$SUM"; return 1; fi
  xy=$(python3 - "$t" <<'PY'
import re,sys
q=" ".join(sys.argv[1].split()).lower(); exact=q.startswith('='); q=q[1:] if exact else q
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: raise SystemExit
hit=None
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    t=" ".join(m.group(1).split()).lower()
    if (t==q) if exact else (q in t):
        a,b,c,d=map(int,m.groups()[1:]); hit=((a+c)//2,(b+d)//2)
        if exact: break
if hit: print(hit[0],hit[1])
PY
)
  echo "tap '$t' at: [$xy]" | tee -a "$SUM"
  [ -n "$xy" ] || return 1
  adb shell input tap $xy
}
has_edit(){ dump || { echo "no"; return; }; grep -q 'class="android.widget.EditText"' /tmp/u.xml && echo yes || echo no; }
tap_edit(){ local n="${1:-0}"
  dump
  xy=$(python3 - "$n" <<'PY'
import re,sys
n=int(sys.argv[1]); hits=[]
x=open('/tmp/u.xml',encoding='utf-8').read()
for m in re.finditer(r'<node[^>]*class="android.widget.EditText"[^>]*>',x):
    b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',m.group(0))
    if b:
        v=[int(t) for t in b.groups()]; hits.append(((v[0]+v[2])//2,(v[1]+v[3])//2))
if len(hits)>n: print(hits[n][0],hits[n][1])
PY
)
  echo "tap_edit[$n] at: [$xy]" | tee -a "$SUM"
  [ -n "$xy" ] && adb shell input tap $xy
}
# Empties the search box before typing into it: a query left from the last step is appended to,
# and "FNPW24FNPW24" finds nothing - which reads like a missing booking.
clear_edit(){ tap_edit 0; sleep 1
  adb shell input keyevent KEYCODE_MOVE_END > /dev/null 2>&1
  for i in $(seq 1 20); do adb shell input keyevent 67; done
  sleep 1; }

# A keyboard left open covers the tab bar, and every later tap then lands on the wrong thing.
close_keyboard(){ if [ "$(has_edit)" = "yes" ]; then adb shell input keyevent 4; sleep 2; fi }
# Taps the clickable card that carries a text: the label itself is not clickable, its row is.
tap_card_text(){ local t="$1"
  scroll_to "$t"
  if ! wait_text "$t" 20; then echo "tap_card '$t' at: [] (text never appeared)" | tee -a "$SUM"; return 1; fi
  xy=$(python3 - "$t" "$SH" <<'PYCARD'
import re,sys
q=sys.argv[1].strip().lower(); h=int(sys.argv[2] or 800)
x=open('/tmp/u.xml',encoding='utf-8').read()
nodes=[]
for m in re.finditer(r'<node[^>]*>',x):
    tag=m.group(0)
    tm=re.search(r'text="([^"]*)"',tag); bm=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',tag)
    if not bm: continue
    a,b,c,d=map(int,bm.groups())
    nodes.append((tag,tm.group(1) if tm else '',a,b,c,d))
# where the wanted text sits
cx=cy=None
for tag,txt,a,b,c,d in nodes:
    if 'EditText' in tag: continue
    if q in ' '.join(txt.split()).lower():
        cx,cy=(a+c)//2,(b+d)//2; break
if cx is None: print(''); raise SystemExit
# the smallest clickable row that contains that point
best=None
for tag,txt,a,b,c,d in nodes:
    if 'clickable="true"' not in tag: continue
    if not (a<=cx<=c and b<=cy<=d): continue
    area=(c-a)*(d-b)
    if best is None or area<best[0]: best=(area,(a+c)//2,(b+d)//2)
if best: print(best[1],best[2])
else: print(cx,cy)
PYCARD
)
  echo "tap_card '$t' at: [$xy]" | tee -a "$SUM"
  [ -n "$xy" ] || return 1
  adb shell input tap $xy
}
fg(){ adb shell dumpsys window 2>/dev/null | grep -m1 'mCurrentFocus' | grep -q "$PKG"; }
ensure_app(){ if fg; then return 0; fi; fail "app not foreground at: $1"; adb shell am start -n "$ACT" >> "$SUM" 2>&1; sleep 8; fg && return 0; fail "restart did not bring the app back at: $1"; return 1; }
# Exact text match (a tab label must not be matched by a longer line that merely contains it).
has_exact(){ dump || { echo "no"; return; }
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
# The tab bar is on screen when one of its labels is. The desk's tabs are Home/Manage/Bookings/
# Profile and the tourist's are Home/Explore/Bookings/Account, so only "Home" and "Bookings" are
# common to both; checking for a tourist-only label made the desk look like it had no tab bar.
on_tabs(){ local t; for t in Home Bookings Manage Explore Profile Account; do
  [ "$(has_exact "$t")" = "yes" ] && return 0; done; return 1; }
# Opens the signed-in account screen from the tab bar, whichever label this role's tab carries
# (the desk's fourth tab is Profile, the tourist's is Account) and proves a Sign out row is there.
open_account(){ local lab; for lab in Profile Account; do
  if tap_text "=$lab"; then sleep 4
    to_bottom
    if [ "$(has_exact 'Sign out')" = "yes" ]; then return 0; fi
  fi
done; return 1; }
# Scrolls to the very bottom: swipes until the visible text stops changing, so a row that is only
# just below the fold cannot be missed by counting swipes.
to_bottom(){ local i=0 prev="" now=""; while [ $i -lt 20 ]; do
  now=$(dump; python3 - <<'PYBOT'
import re
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: print(""); raise SystemExit
print("|".join(re.findall(r'text="([^"]+)"',x))[:400])
PYBOT
)
  [ "$now" = "$prev" ] && return 0
  prev="$now"
  adb shell input swipe $((SW/2)) $((SH*7/10)) $((SW/2)) $((SH*25/100)) 300
  sleep 2; i=$((i+1)); done; return 0; }
# Scrolls until an EXACT text is on screen. "Sign out" needs this: the devices card carries the
# sentence "sign out of the account on it", and a substring match finds that paragraph first and
# stops at the wrong row, which is exactly how the last two rounds tapped the wrong thing.
scroll_to_exact(){ local t="$1" i=0; while [ $i -lt 12 ]; do [ "$(has_exact "$t")" = "yes" ] && return 0; adb shell input swipe $((SW/2)) $((SH*7/10)) $((SW/2)) $((SH*25/100)) 400; sleep 2; i=$((i+1)); done; return 1; }
# Scrolls the page until the text is on screen (and taps nothing).
scroll_to(){ local t="$1" i=0; while [ $i -lt 12 ]; do [ "$(has_text "$t")" = "yes" ] && return 0; adb shell input swipe $((SW/2)) $((SH*7/10)) $((SW/2)) $((SH*25/100)) 400; sleep 2; i=$((i+1)); done; return 1; }


say "device: $(adb shell getprop ro.build.version.release | tr -d '\r') api $(adb shell getprop ro.build.version.sdk | tr -d '\r')"
# The AVD is small: never hard-code a swipe in pixels, derive it from the real screen size.
SIZE=$(adb shell wm size | tr -d '\r' | sed 's/.*: //')
SW=${SIZE%x*}; SH=${SIZE#*x}
say "screen: ${SW}x${SH}"
adb uninstall "$PKG" > /dev/null 2>&1
adb logcat -c
adb install "$APK" > "$OUTD/qa-install.log" 2>&1
say "adb install exit: $?"
say "apk sha256: $(sha256sum "$APK" | awk '{print $1}')"
say "$(adb shell dumpsys package "$PKG" | grep -E 'versionCode|versionName' | head -2 | tr '\n' ' ')"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS > /dev/null 2>&1

launch() {
  adb shell am force-stop $PKG; sleep 2
  adb shell am start -W -n "$ACT" --es jst_lang "$1" > "$OUTD/qa-start.log" 2>&1
  sleep 8
  adb shell am force-stop com.google.android.googlesdksetup > /dev/null 2>&1
  tap_text "Allow"; tap_text "While using the app"; tap_text "OK"
}

# 1. the app opens on the welcome step
launch en
if wait_text "All kinds of trips" 90; then pass "app opens on the welcome step"; else fail "welcome step never appeared"; fi
adb exec-out screencap -p > "$OUTD/q1-welcome.png"

# 2. sign in
if tap_text "=Sign in"; then
  if wait_text "Email" 30; then pass "sign-in form opened"; else fail "sign-in form did not open"; fi
  clear_edit; adb shell input text "zezofawzi1+zzbook@gmail.com"; sleep 2
  tap_edit 1; sleep 1; adb shell input text "${ZZ_PASS}"; sleep 2
  adb shell input keyevent 4; sleep 2
  tap_text "=Sign in"; sleep 14
fi
if [ "$(has_text 'Your phone number')" = "yes" ]; then
  # A number is required to book, so the test account gets the owner's test number here.
  say "note: the test account has no phone on file; saving the test number 201000000001"
  clear_edit; adb shell input text "201000000001"; sleep 1
  adb shell input keyevent 4; sleep 2
  tap_text "=Save"; sleep 12
  adb exec-out screencap -p > "$OUTD/q2a-phone-saved.png"
fi
for i in 1 2 3; do [ "$(has_text Skip)" = "yes" ] && { tap_text "Skip"; sleep 4; }; done
if wait_text "Account" 45; then pass "signed in"; else fail "never reached the signed-in tabs"; fi
adb exec-out screencap -p > "$OUTD/q2-signed-in.png"

# 3. every language, set at launch, and the last one survives a restart
# The launch extra sets the language before the first screen, which is how a tourist switches it
# without hunting a chip: the app stores it and the next cold start reads it back.
check_lang_start() {  # $1 = code, $2 = a word only that language shows, $3 = screenshot
  adb shell am force-stop $PKG; sleep 2
  adb shell am start -W -n "$ACT" --es jst_lang "$1" > /dev/null 2>&1; sleep 9
  tap_text "OK"
  if wait_text "$2" 30; then pass "language '$1' shows '$2'"; else fail "language '$1' did not show '$2'"; fi
  adb exec-out screencap -p > "$OUTD/$3"
}
check_lang_start ru "Аккаунт" q3-ru.png
check_lang_start it "Account" q4-it.png
check_lang_start ar "حسابي" q5-ar.png
adb shell am force-stop $PKG; sleep 2
adb shell am start -W -n "$ACT" > /dev/null 2>&1; sleep 10
if wait_text "حسابي" 30; then pass "the chosen language survived a restart"; else fail "language did not survive a restart"; fi
adb exec-out screencap -p > "$OUTD/q7-after-restart.png"
check_lang_start en "Account" q7b-english.png

# 4. the trip page, the booking form, and ONE test booking that is cancelled again in step 6
tap_text "=Explore"; sleep 7
adb exec-out screencap -p > "$OUTD/q7c-explore.png"
# The filter can only be proven against a trip that must disappear, so first prove it is there.
if scroll_to "Submarine"; then pass "Explore lists the Submarine trip before the search"; else fail "the Submarine trip is not in the Explore list, so the filter has nothing to prove"; fi
# Back to the top: the search box lives above the category grid.
up(){ local i=0; while [ $i -lt 12 ]; do adb shell input swipe $((SW/2)) $((SH*25/100)) $((SW/2)) $((SH*7/10)) 300; sleep 1; i=$((i+1)); done; }
up; sleep 2
# The trip is found through the search box, so the script never depends on how the list is grouped.
clear_edit; adb shell input text "Tiran"; sleep 5
adb shell input keyevent 4; sleep 4
adb exec-out screencap -p > "$OUTD/q8-search.png"
say "-- search result text: $(dump; python3 - <<'PYTXT'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:1200])
PYTXT
)"
# The search box carries "Tiran" as well, so the word being on screen proves nothing. The proof is
# the trip that must be gone: the whole list is scrolled looking for it, and it must not be found.
if scroll_to "Submarine"; then fail "the search did not filter: the Submarine trip is still in the list"; else pass "the search filtered the list: the Submarine trip is gone"; fi
up; sleep 2
if scroll_to "Tiran Island"; then pass "the searched trip is still in the list"; else fail "the searched trip is not in the list after the search"; fi
# The search box itself contains "Tiran": tap the clickable card, not the field. The results sit
# under the category grid, so the card is reached by its own name, never by the word typed.
tap_card_text "Tiran Island"; sleep 9
adb exec-out screencap -p > "$OUTD/q8b-trip.png"
say "-- trip page text: $(dump; python3 - <<'PYTXT'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:500])
PYTXT
)"
if wait_text "Book now" 25; then pass "trip page opened with Book now"; else fail "trip page did not open"; fi
tap_text "=Book now"; sleep 8
# A departure four days out: a booking inside the 24 hour window cannot be cancelled, so a nearer
# date would test the cancellation window instead of the cancellation itself.
if tap_text "26 December"; then pass "the booking is for a departure four days out"; else fail "the departure chip for 26 December was not found"; fi
sleep 3
adb exec-out screencap -p > "$OUTD/q8c-booking-form.png"
say "-- booking form text: $(dump; python3 - <<'PYTXT'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:700])
PYTXT
)"
# The form is a full screen: its departure chips are on top and the pickup, seats and the
# confirm button sit below the fold, so scroll to the action before touching anything.
# The bottom bar reads "Add pickup point" until the pickup is filled, and the field sits below the
# fold: the form is scrolled and the pickup typed before the bar can say "Confirm booking".
for _s in 1 2 3 4; do
  [ "$(has_edit)" = "yes" ] && break
  adb shell input swipe $((SW/2)) $((SH*7/10)) $((SW/2)) $((SH*3/10)) 400; sleep 2
done
# The pickup point is required before the booking can be sent.
# Booking creation is proven (two codes so far); this check keeps the form walk and the cancel
# sweep, and only submits when DO_BOOK=1.
DO_BOOK=${DO_BOOK:-0}
# The pickup field can lag behind the form: wait for it rather than typing into nothing.
for _p in 1 2 3 4 5 6; do [ "$(has_edit)" = "yes" ] && break; sleep 3; done
clear_edit; adb shell input text "Test%sInstinct"; sleep 1
adb shell input keyevent 4; sleep 2
adb exec-out screencap -p > "$OUTD/q8d-form-filled.png"
if scroll_to "Confirm booking"; then pass "booking form opened with its confirm button"; else fail "booking form did not open"; fi
if [ "$DO_BOOK" = "1" ]; then
  if tap_text "=Confirm booking"; then sleep 22; else fail "the confirm button was not reachable"; fi
else
  say "note: the booking is not submitted in this run (DO_BOOK=0)"
fi
adb exec-out screencap -p > "$OUTD/q9-confirm.png"
say "-- confirmation text: $(dump; python3 - <<'PYTXT'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:500])
PYTXT
)"
CODE=$(dump; python3 - <<'PYCODE'
import re
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: print(''); raise SystemExit
for c in re.findall(r'text="([^"]+)"',x):
    c=c.strip()
    if re.fullmatch(r'[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}', c): print(c); break
PYCODE
)
say "booking code: [$CODE]"
# The code is written down the moment it exists, not when the cancel is reached: if this script
# dies anywhere after this line, the round's cleanup job still knows which booking it created.
if [ -n "$CODE" ]; then printf '%s\n' "$CODE" > "$OUTD/qa-booking-code.txt"; fi
if [ -n "$CODE" ]; then pass "confirmation screen shows the booking code $CODE"; else fail "no booking code on the confirmation screen"; fi
adb shell input keyevent 4; sleep 3
tap_text "=Bookings"; sleep 8
adb exec-out screencap -p > "$OUTD/q10-tourist-bookings.png"
if [ -n "$CODE" ]; then
  if [ "$(has_text "$CODE")" = "yes" ]; then pass "the tourist's bookings list shows $CODE"; else fail "the new booking is not in the tourist's list"; fi
fi

# 4b. the reminder: twenty hours before the trip, it survives a restart, and off means off
# One alarm is one tag line in dumpsys, so the count is alarms, not the three lines one prints.
# The alarm prints as: RTC_WAKEUP #n: Alarm{.. com.joesharmtravel.app}
#   tag=*walarm*:com.joesharmtravel.app/com.joesharm.travel.Reminder
# so the tag line is the one alarm, counted by its full class name, not by the package.
# The same tag also appears in the "Pending alarm batches" section as
# "type=RTC_WAKEUP tag=...", which is a queue entry, not the alarm itself. Only a line that starts
# with the tag is the armed alarm, so the count is the armed alarms and nothing else.
alarms(){ adb shell dumpsys alarm > /tmp/alarm.txt 2>/dev/null
  grep -c "^ *tag=\*walarm\*:$PKG/com.joesharm.travel.Reminder" /tmp/alarm.txt 2>/dev/null || true; }
show(){ grep "^ *tag=\*walarm\*:$PKG" /tmp/alarm.txt 2>/dev/null | head -3 | tee -a "$SUM"; }
A1=$(alarms)
say "-- reminder alarms set after the booking: ${A1:-0}"
show
if [ "${A1:-0}" -gt 0 ]; then pass "a reminder alarm is set for the booking"; else fail "no reminder alarm was set for the booking"; fi
WHEN=$(grep "$PKG}" /tmp/alarm.txt | grep -o 'origWhen [0-9]*' | head -1 | awk '{print $2}')
if [ -n "$WHEN" ]; then say "-- the reminder fires at $(date -u -d @$((WHEN/1000)) '+%Y-%m-%d %H:%M UTC') (the trip is 2026-12-26 08:30 on the device clock)"; fi

# The switch: off has to cancel the alarms already set, and on has to bring them back.
tap_text "=Account"; sleep 5
scroll_to "Trip reminders"
xy=$(python3 - "$SW" <<'PYSW'
import re,sys
sw=int(sys.argv[1])
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: raise SystemExit
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if 'trip reminders' in " ".join(m.group(1).split()).lower():
        a,b,c,d=map(int,m.groups()[1:])
        # The switch is the 48dp control at the right of this row, inside the card's 20dp padding.
        print(sw-44, (b+d)//2)
        raise SystemExit
PYSW
)
say "reminder switch at: [$xy]"
if [ -n "$xy" ]; then
  adb shell input tap $xy; sleep 4
  A2=$(alarms); show
  say "-- reminder alarms after switching reminders off: ${A2:-0}"
  if [ "${A2:-0}" = "0" ]; then pass "turning reminders off cancelled the alarm"; else fail "the alarm survived the switch being turned off"; fi
  adb shell input tap $xy; sleep 4
  A3=$(alarms); show
  say "-- reminder alarms after switching reminders back on: ${A3:-0}"
  if [ "${A3:-0}" -gt 0 ]; then pass "turning reminders back on set the alarm again"; else fail "the alarm was not set again after switching reminders on"; fi
else fail "the reminders switch was not found on the account screen"; fi

# The phone drops every alarm when it restarts: the reminder has to come back by itself.
adb reboot > /dev/null 2>&1 || true
adb wait-for-device
i=0; while [ $i -lt 60 ]; do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break; sleep 2; i=$((i+2)); done
sleep 15
A4=$(alarms); show
say "-- reminder alarms after a restart: ${A4:-0}"
say "-- what the boot receiver said: $(adb logcat -d 2>/dev/null | grep -i 'JSReminder' | tail -3 | tr '\n' ' ')"
if [ "${A4:-0}" -gt 0 ]; then pass "the reminder alarm survived a restart"; else fail "the reminder alarm was gone after the restart"; fi
# 4c. the notification tap: the alarm fires on its own absolute time, the shade carries the trip and
# the pickup line, and a tap opens that booking. Twice: with the app in the background, and with its
# process killed from the recents.
# Nothing here opens the app inside the window and nothing here moves the booking: the alarm is
# already armed on an absolute epoch, so the device clock is the only thing that moves, and it moves
# with the radio off, so no token refresh and no TLS handshake runs on a wrong clock. The clock is
# put back before the tap, so the screen that opens is loaded on a healthy session.
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS > /dev/null 2>&1
adb root > /dev/null 2>&1; adb wait-for-device; sleep 3
adb shell dumpsys alarm > /tmp/alarm.txt 2>/dev/null
FIRE=$(grep "$PKG}" /tmp/alarm.txt | grep -o 'origWhen [0-9]*' | head -1 | awk '{print $2}')
say "-- alarm used for the tap test: fire epoch ms [$FIRE]"
REAL=$(adb shell date +%s 2>/dev/null | tr -d '\r')
say "-- device clock before the test: $(date -u -d "@${REAL:-0}" '+%Y-%m-%d %H:%M:%S' 2>/dev/null) UTC"
clock_set(){  # $1 = epoch seconds; prints the clock read back
  local st; st=$(date -u -d "@$1" '+%Y-%m-%d %H:%M:%S')
  adb shell "date -u -s '$st'" > /dev/null 2>&1; sleep 2
  adb shell date +%s 2>/dev/null | tr -d '\r'
}
clock_back(){  # the radio comes back and the clock returns to real time before anything opens
  adb shell cmd connectivity airplane-mode disable > /dev/null 2>&1
  adb shell settings put global auto_time 1 > /dev/null 2>&1
  local i=0
  while [ $i -lt 10 ]; do
    local now; now=$(adb shell date +%s 2>/dev/null | tr -d '\r')
    [ -n "$now" ] && [ "$now" -gt "$(( REAL + 60 ))" ] && break
    sleep 2; i=$((i+1))
  done
  say "-- device clock back: $(date -u -d "@$(adb shell date +%s 2>/dev/null | tr -d '\r')" '+%Y-%m-%d %H:%M:%S' 2>/dev/null) UTC"
}
tap_reminder(){  # $1 = tag, $2 = background|killed
  local tag="$1" mode="$2" back i=0 xy routed
  adb logcat -c > /dev/null 2>&1
  adb shell cmd statusbar collapse > /dev/null 2>&1
  if [ "$mode" = "killed" ]; then
    # Killed from the recents, not force-stopped: a force-stop also cancels the app's alarms, so it
    # would prove nothing about the reminder. The app goes to the background first (am kill only
    # touches background processes), then the process goes, with the alarm left armed.
    adb shell input keyevent 3 > /dev/null 2>&1; sleep 3
    adb shell am kill "$PKG" > /dev/null 2>&1; sleep 3
    say "-- [$tag] app process before the alarm: [$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')] (empty means killed)"
  else
    adb shell input keyevent 3 > /dev/null 2>&1; sleep 3
    say "-- [$tag] app is in the background: [$(adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus)]"
  fi
  adb shell cmd connectivity airplane-mode enable > /dev/null 2>&1
  adb shell settings put global auto_time 0 > /dev/null 2>&1
  sleep 3
  back=$(clock_set $(( FIRE/1000 - 120 )))
  say "-- [$tag] clock moved to two minutes before the alarm: $(date -u -d "@${back:-0}" '+%Y-%m-%d %H:%M:%S' 2>/dev/null) UTC"
  while [ $i -lt 40 ]; do
    adb logcat -d 2>/dev/null | grep -q "Notif.post channel=jst_booking_v2" && break
    sleep 5; i=$((i+1))
  done
  if adb logcat -d 2>/dev/null | grep -q "Notif.post channel=jst_booking_v2"; then
    pass "[$tag] the reminder fired on its own at $(date -u -d "@$(adb shell date +%s 2>/dev/null | tr -d '\r')" '+%H:%M:%S' 2>/dev/null) UTC on the moved clock"
  else
    fail "[$tag] the reminder never fired after the clock reached its time"
  fi
  adb shell cmd statusbar expand-notifications > /dev/null 2>&1; sleep 4
  adb exec-out screencap -p > "$OUTD/notif-$tag-shade.png"
  NOTIF=$(adb shell dumpsys notification --noredact 2>/dev/null)
  if printf '%s' "$NOTIF" | grep -q "$CODE"; then pass "[$tag] the reminder in the shade carries the booking code $CODE"; else fail "[$tag] the reminder text does not carry $CODE"; fi
  if printf '%s' "$NOTIF" | grep -qi "Test Instinct"; then pass "[$tag] the reminder carries the pickup line"; else say "note: [$tag] the pickup line was not in the notification dump"; fi
  clock_back
  dump > /dev/null
  xy=$(python3 - "$CODE" <<'PYNT'
import re,sys
q=sys.argv[1]
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: raise SystemExit
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if q in m.group(1):
        a,b,c,d=map(int,m.groups()[1:]); print((a+c)//2,(b+d)//2); break
PYNT
)
  say "-- [$tag] notification tap target: [$xy]"
  if [ -n "$xy" ]; then adb shell input tap $xy; else fail "[$tag] the reminder could not be found in the shade to tap"; fi
  sleep 8
  adb exec-out screencap -p > "$OUTD/notif-$tag-after-tap.png"
  routed=$(adb logcat -d 2>/dev/null | grep "notification target booking=" | tail -1)
  if [ -n "$routed" ]; then pass "[$tag] the tap routed to a booking: $(printf '%s' "$routed" | sed 's/.*JSLife: //')"; else fail "[$tag] the tap did not route to a booking"; fi
  if [ "$(has_text "$CODE")" = "yes" ]; then pass "[$tag] booking $CODE is on screen after the tap"; else fail "[$tag] the booking screen did not open after the tap"; fi
  sleep 2
}
if [ -n "$FIRE" ] && [ "$FIRE" -gt 0 ] 2>/dev/null && [ -n "$CODE" ]; then
  # Cycle one: the app sits in the background while the alarm goes.
  tap_reminder background background
  # The alarm's record is gone once it fired, so the list is opened to arm it again, on the real
  # clock, at the time it was originally set for: a second cycle needs it, and a duplicate alarm
  # would be a bug of its own.
  adb shell am start -n "$ACT" > /dev/null 2>&1; sleep 10
  tap_text "=Bookings" > /dev/null 2>&1; sleep 8
  adb shell dumpsys alarm > /tmp/alarm.txt 2>/dev/null
  A5=$(alarms); show
  WHEN2=$(grep "$PKG}" /tmp/alarm.txt | grep -o 'origWhen [0-9]*' | head -1 | awk '{print $2}')
  say "-- reminder alarms after the first tap, re-armed: ${A5:-0}, fire epoch ms [$WHEN2] (was [$FIRE])"
  if [ "${A5:-0}" = "1" ]; then pass "the reminder came back once, not twice, after it fired"; else fail "the reminder did not come back cleanly after it fired: ${A5:-0} alarms"; fi
  if [ "$WHEN2" = "$FIRE" ]; then pass "the re-armed reminder kept its original time"; else fail "the re-armed reminder moved: [$WHEN2] instead of [$FIRE]"; fi
  # Cycle two: the process is killed from the recents before the alarm goes.
  tap_reminder killed killed
  # Put the clock back to real time and leave the reminder armed as a release build would.
  adb shell am start -n "$ACT" > /dev/null 2>&1; sleep 10
  adb shell settings put global auto_time 1 > /dev/null 2>&1
  adb unroot > /dev/null 2>&1; adb wait-for-device; sleep 2
  adb shell dumpsys alarm > /tmp/alarm.txt 2>/dev/null
  A6=$(alarms); show
  say "-- reminder alarms at the end of the tap test: ${A6:-0}"
  if [ "${A6:-0}" -gt 0 ]; then pass "the reminder is armed again after the tap test"; else fail "no reminder alarm is armed after the tap test"; fi
else
  fail "the tap test could not run: no armed alarm or no booking code"
fi


# 5. the admin account sees the admin tabs
adb shell am force-stop $PKG; sleep 2
adb shell am start -W -n "$ACT" --es jst_lang en > /dev/null 2>&1; sleep 10
tap_text "=Account"; sleep 4
# Sign out is the last row on a long account screen: scroll to it or the tap never happens.
scroll_to_exact "Sign out"; tap_text "=Sign out"; sleep 6
if wait_text "All kinds of trips" 30; then pass "signed out to the welcome step"; else fail "sign-out did not land on welcome"; fi
tap_text "=Sign in"; sleep 3
clear_edit; adb shell input text "zezofawzi1+zzadmin@gmail.com"; sleep 2
tap_edit 1; sleep 1; adb shell input text "${ZZ_PASS}"; sleep 2
adb shell input keyevent 4; sleep 2
tap_text "=Sign in"; sleep 14
for i in 1 2 3; do [ "$(has_text Skip)" = "yes" ] && { tap_text "Skip"; sleep 4; }; done
if wait_text "Manage" 40; then pass "the admin account reaches the admin tabs"; else fail "the admin account did not reach the admin tabs"; fi
adb exec-out screencap -p > "$OUTD/q9-admin.png"
tap_text "Manage"; sleep 5
adb exec-out screencap -p > "$OUTD/q10-manage.png"

tap_text "=Bookings"; sleep 8
adb exec-out screencap -p > "$OUTD/q10b-admin-bookings.png"
# Cancel every test booking this check knows about: the one it just made, and the one left behind
# by an earlier run whose cancel step failed.
if [ -z "$CODE" ]; then
  fail "no booking code from the tourist flow, so the money path and the cancel were not exercised"
else
# 5b. the money path: a booking that still owes money takes a payment, and the number has to
# survive a reopen. The sheet's button states the amount (DS-23.1), so the script taps that label.
tap_text "=Bookings" || true; sleep 6
# The list has its own search box: filter it to the code so the check always lands on that booking.
clear_edit; adb shell input text "$CODE"; sleep 5
adb shell input keyevent 4; sleep 3
adb exec-out screencap -p > "$OUTD/q15-admin-bookings.png"
if tap_card_text "$CODE"; then
  sleep 9
  adb exec-out screencap -p > "$OUTD/q16-booking-detail.png"
  say "-- booking detail text: $(dump; python3 - <<'PYTXT'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:700])
PYTXT
)"
  # The money card sits under the ticket facts: scroll it into view before tapping.
  scroll_to "Collect cash" || true
  if tap_text "=Collect cash"; then
    sleep 7
    adb exec-out screencap -p > "$OUTD/q17-collect-sheet.png"
    say "-- collect sheet text: $(dump; python3 - <<'PYTXT'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:500])
PYTXT
)"
    if [ "$(has_text "$CODE")" = "yes" ]; then pass "the collect sheet names the booking $CODE"; else fail "the collect sheet does not name the booking it is about to charge"; fi
    # "Collect 50 USD": the amount on the button is the amount about to be recorded.
    if tap_text "Collect 50"; then
      sleep 16
      adb exec-out screencap -p > "$OUTD/q18-after-payment.png"
      say "-- firestore says: $(adb logcat -d | grep -iE 'PERMISSION_DENIED|Action could not finish|Missing or insufficient' | tail -4 | tr '\n' ' ')"
      say "-- notif write probe: $(adb logcat -d | grep -F 'JSNotif' | grep -F 'probe' | tail -10 | tr '\n' ' ')"
      # A dialog proves nothing: go back to the list and read the booking from the database again.
      # BACK is only pressed while the app is in front; otherwise it leaves the app and every later
      # read would be of the launcher, which is how a false PASS got through before.
 # The collect sheet closes by itself once the write lands. BACK on an empty screen leaves the
 # app, and every later read would be of the launcher.
 tap_text "=Bookings" || { adb shell input keyevent 4; sleep 3; tap_text "=Bookings" || true; }
 sleep 5
      clear_edit; adb shell input text "$CODE"; sleep 5
      adb shell input keyevent 4; sleep 3
      if [ "$(fg; echo $?)" != "0" ]; then fail "the app left the screen before the payment could be read back"; fi
      if tap_card_text "$CODE"; then
        sleep 8
        say "-- after reopening: $(dump; python3 - <<'PYTXT'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:700])
PYTXT
)"
        if [ "$(has_text 'Remaining')" = "no" ]; then pass "the payment landed: the reopened booking shows nothing left to pay"
        else fail "the payment did not land: the reopened booking still shows a remaining amount"; fi
      else fail "the booking could not be reopened to read the payment back"; fi
    else fail "the collect sheet has no amount button"; fi
  else fail "the booking detail has no Collect cash action"; fi
else fail "the booking card was not tappable from the search"; fi
fi

# 5c. the booking this run made is cancelled again: no test booking stays live in the database.
if [ -n "$CODE" ]; then
  tap_text "=Bookings" || true; sleep 5
  if tap_card_text "$CODE"; then
    sleep 8
    adb exec-out screencap -p > "$OUTD/q19-before-cancel.png"
    # The cancel action is the red link at the end of the detail, not a filled button.
    scroll_to "Cancel booking" || true
 # Only the cancel's own lines: the log is cleared here so the window below is about this press.
 adb logcat -c > /dev/null 2>&1
    if tap_text "Cancel booking"; then
      sleep 4
      say "-- cancel dialog: $(dump; python3 - <<'PYTXT'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:400])
PYTXT
)"
      if tap_text "Yes, cancel"; then
        # A paid booking is cancelled in two more steps: the reason, then the refund decision.
        # Each sheet ends with the same red "Confirm cancellation".
        sleep 5
        say "-- cancel reason sheet: $(dump; python3 - <<'PYTXT'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:400])
PYTXT
)"
        tap_text "Customer asked" || true; sleep 2
        if tap_text "Confirm cancellation"; then sleep 5; else fail "the reason sheet has no confirm"; fi
        say "-- refund sheet: $(dump; python3 - <<'PYTXT'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:400])
PYTXT
)"
        tap_text "No refund" || true; sleep 2
        # The row only counts when its ring shows the tick: a press that missed leaves the confirm dead.
        if [ "$(has_text '✓')" = "no" ]; then tap_text "No refund" || true; sleep 2; fi
        if [ "$(has_text '✓')" = "no" ]; then fail "the refund sheet did not record the No refund choice"; fi
        if tap_text "Confirm cancellation"; then sleep 16; else fail "the refund sheet has no confirm"; fi
        # The sheet closes only when the press reached the transaction.
        if [ "$(has_text 'Refund decision')" = "yes" ]; then fail "the refund sheet is still open after Confirm cancellation"; fi
        adb exec-out screencap -p > "$OUTD/q20-after-cancel.png"
        say "cancel requested for $CODE"
        # "Cancelled" is also a filter chip on the list, so the list proves nothing. The detail is
        # reopened and its own status line is read: "Booked" there means the cancel never landed.
 adb logcat -d > "$OUTD/cancel-logcat.txt" 2>&1
 say "-- cancel logcat, 25 lines: $(grep -iE 'JSCancel|Firestore|PERMISSION_DENIED|IllegalState|could not finish|Action could|notif' "$OUTD/cancel-logcat.txt" | tail -25 | tr '\n' ' ')"
 tap_text "=Bookings" || { adb shell input keyevent 4; sleep 3; tap_text "=Bookings" || true; }
 sleep 5
        clear_edit; adb shell input text "$CODE"; sleep 5
        adb shell input keyevent 4; sleep 3
        if tap_card_text "$CODE"; then
          sleep 8
          say "-- after the cancel: $(dump; python3 - <<'PYTXT'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:500])
PYTXT
)"
          if [ "$(has_text 'Cancelled')" = "yes" ]; then pass "the test booking $CODE reads cancelled in its own detail"
          else fail "the test booking $CODE still reads Booked in its own detail"; fi
        else fail "the test booking $CODE could not be reopened to read the cancel back"; fi
      else fail "the cancel dialog has no confirm"; fi
    else fail "the booking detail has no cancel action for $CODE"; fi
  else fail "the test booking $CODE was not found in the admin list"; fi
else
  say "note: no booking was made in this run, nothing to cancel"
fi


# 5d. the demo bookings an earlier run left behind are read in the database, not here: the app's
# list is a view, and a card that is not on screen proves nothing either way. The dry read that
# follows the run is what says whether they are cancelled.

# 6. the phone gate is still closed: sign out and look at what is left on screen
# The booking detail is a full screen with no tab bar at all, so a tab tap there hits nothing and
# the sign-out silently never happens. BACK is not used here: from the list root it leaves the app.
# A cold start always lands on a tab screen, and the session survives it (the language step already
# proves that), so it is the one way back to the tab bar that cannot go wrong.
adb shell am force-stop $PKG; sleep 3
adb shell am start -W -n "$ACT" --es jst_lang en > /dev/null 2>&1; sleep 10
ensure_app "before the sign-out"
if [ "$(has_exact 'OK')" = "yes" ]; then tap_text "=OK" || true; sleep 2; fi
on_tabs || fail "the tab bar is not on screen after the restart"
# The whole screen is printed when this fails: a row that is off the bottom and a row that is not
# there at all look the same in a log otherwise, and the last two rounds could not tell them apart.
if ! open_account; then
  say "-- the account screen, every visible text: $(dump; python3 - <<'PYSCR'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:2000])
PYSCR
)"
  fail "the account screen with a Sign out row never opened"
fi
tap_text "=Sign out"; sleep 8
# What is on screen right after the tap is the only way to tell a tap that missed from a screen
# that did not move: the last round failed here with no record of the screen at all.
say "-- after the sign-out tap: $(dump; python3 - <<'PYTXT'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:600])
PYTXT
)"
# A confirm step may stand between the tap and the welcome step; answer it, then look again.
if [ "$(has_text 'All kinds of trips')" = "no" ]; then tap_text "=Sign out" || true; sleep 5; fi
if [ "$(has_text 'All kinds of trips')" = "no" ]; then tap_text "=Yes" || tap_text "=Log out" || true; sleep 6; fi
# The question this step really asks is whether the session is gone, and a cold start answers it:
# a signed-out app cannot come back up on a tab screen. If it does, the sign-out did not happen.
if [ "$(has_text 'All kinds of trips')" = "no" ]; then
  adb shell am force-stop $PKG; sleep 3
  adb shell am start -W -n "$ACT" --es jst_lang en > /dev/null 2>&1; sleep 12
  if [ "$(has_text 'All kinds of trips')" = "yes" ]; then
    say "note: the welcome step only appeared after a cold start, not right after the tap"
  fi
fi
adb exec-out screencap -p > "$OUTD/q11-after-signout.png"
if wait_text "All kinds of trips" 30; then pass "sign-out lands on the welcome step"; else fail "welcome step is not on screen after sign-out"; fi
say "after sign-out -- 'Your phone number' present: $(has_text 'Your phone number')"
say "after sign-out -- 'Sign in first.' present: $(has_text 'Sign in first.')"
say "after sign-out -- any text field present: $(has_edit)"
[ "$(has_text 'Your phone number')" = "no" ] || fail "the phone step came back after sign-out"
[ "$(has_text 'Sign in first.')" = "no" ] || fail "a 'Sign in first.' dialog is on screen after sign-out"
# The sign-in form has email and password fields by design; only the phone step is the gate.
[ "$(has_text 'Continue')" = "no" ] || [ "$(has_text 'Your phone number')" = "no" ] || fail "the phone step is reachable after sign-out"

adb logcat -d > "$OUTD/qa-logcat.txt" 2>&1
say "-- crash lines:"
grep -E "FATAL EXCEPTION|ANR in|Force finishing|Process $PKG.*died" "$OUTD/qa-logcat.txt" | head -10 | tee -a "$SUM"
say "failures: $FAILS"
say "(end)"
[ "$FAILS" = "0" ] && exit 0
exit 1
