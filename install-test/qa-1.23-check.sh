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
fg(){ adb shell dumpsys window 2>/dev/null | grep -m1 'mCurrentFocus' | grep -q "$PKG"; }
ensure_app(){ if fg; then return 0; fi; fail "app not foreground at: $1"; adb shell am start -n "$ACT" >> "$SUM" 2>&1; sleep 8; fg && return 0; fail "restart did not bring the app back at: $1"; return 1; }
# Scrolls the page until the text is on screen (and taps nothing).
scroll_to(){ local t="$1" i=0; while [ $i -lt 12 ]; do [ "$(has_text "$t")" = "yes" ] && return 0; adb shell input swipe 540 1500 540 500 500; sleep 2; i=$((i+1)); done; return 1; }


say "device: $(adb shell getprop ro.build.version.release | tr -d '\r') api $(adb shell getprop ro.build.version.sdk | tr -d '\r')"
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
  tap_edit 0; sleep 1; adb shell input text "zezofawzi1+zzbook@gmail.com"; sleep 2
  tap_edit 1; sleep 1; adb shell input text "${ZZ_PASS}"; sleep 2
  adb shell input keyevent 4; sleep 2
  tap_text "=Sign in"; sleep 14
fi
if [ "$(has_text 'Your phone number')" = "yes" ]; then
  say "note: the test account has no phone on file; leaving the step and relaunching"
  adb shell input keyevent 4; sleep 2
  adb shell am force-stop $PKG; sleep 2
  adb shell am start -W -n "$ACT" --es jst_lang en > /dev/null 2>&1; sleep 10
fi
for i in 1 2 3; do [ "$(has_text Skip)" = "yes" ] && { tap_text "Skip"; sleep 4; }; done
if wait_text "Account" 45; then pass "signed in"; else fail "never reached the signed-in tabs"; fi
adb exec-out screencap -p > "$OUTD/q2-signed-in.png"

# 3. language: the four chips (EN/RU/IT/AR) on the Account screen, and the choice survives a restart
# The chips are labelled with the language codes, not the language names.
switch_lang() {  # $1 = chip label, $2 = a word only that language shows
  if ! scroll_to "=$1"; then fail "language chip '$1' not found"; return 1; fi
  tap_text "=$1"; sleep 6
  if wait_text "$2" 25; then pass "language chip '$1' shows '$2'"; else fail "language did not switch: '$2' missing"; fi
}
tap_text "=Account"; sleep 6
adb exec-out screencap -p > "$OUTD/q2b-account.png"
switch_lang "RU" "Аккаунт" && adb exec-out screencap -p > "$OUTD/q3-ru.png"
switch_lang "IT" "Account" && adb exec-out screencap -p > "$OUTD/q4-it.png"
switch_lang "AR" "حسابي" && adb exec-out screencap -p > "$OUTD/q5-ar.png"
switch_lang "EN" "Account" && adb exec-out screencap -p > "$OUTD/q6-en.png"
adb shell am force-stop $PKG; sleep 2
adb shell am start -W -n "$ACT" > /dev/null 2>&1; sleep 10
if wait_text "Account" 30; then pass "the chosen language survived a restart"; else fail "language did not survive a restart"; fi
adb exec-out screencap -p > "$OUTD/q7-after-restart.png"

# 4. the booking form opens from the trip page and is not submitted by this check
tap_text "=Explore"; sleep 7
adb exec-out screencap -p > "$OUTD/q7b-explore.png"
say "-- explore text: $(dump; python3 - <<'PYTXT'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
print(' | '.join(re.findall(r'text="([^"]+)"',x))[:600])
PYTXT
)"
xy=$(dump; python3 - <<'PYCARD'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
best=None
for m in re.finditer(r'<node[^>]*?text="([^"]{8,})"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    t=m.group(1); a,b,c,d=map(int,m.groups()[1:])
    if b>1500 or (d-b)<30: continue
    best=((a+c)//2,(b+d)//2); break
print((str(best[0])+' '+str(best[1])) if best else '')
PYCARD
)
say "trip card tap at: [$xy]"
[ -n "$xy" ] && adb shell input tap $xy
sleep 7
adb exec-out screencap -p > "$OUTD/q7c-trip.png"
if wait_text "Book now" 25; then pass "trip page opened"; else fail "trip page did not open"; fi
tap_text "=Book now"; sleep 6
adb exec-out screencap -p > "$OUTD/q8-booking-form.png"
if wait_text "Confirm booking" 25; then pass "booking form opened"; else fail "booking form did not open"; fi
say "booking form -- pickup field present: $(has_edit)"
say "booking form -- departure shown: $(has_text '8:30')"
say "note: this check does not submit the booking"
adb shell input keyevent 4; sleep 2
adb shell input keyevent 4; sleep 2

# 5. the admin account sees the admin tabs
adb shell am force-stop $PKG; sleep 2
adb shell am start -W -n "$ACT" --es jst_lang en > /dev/null 2>&1; sleep 10
tap_text "=Account"; sleep 4
tap_text "Sign out"; sleep 6
if wait_text "All kinds of trips" 30; then pass "signed out to the welcome step"; else fail "sign-out did not land on welcome"; fi
tap_text "=Sign in"; sleep 3
tap_edit 0; sleep 1; adb shell input text "zezofawzi1+zzadmin@gmail.com"; sleep 2
tap_edit 1; sleep 1; adb shell input text "${ZZ_PASS}"; sleep 2
adb shell input keyevent 4; sleep 2
tap_text "=Sign in"; sleep 14
for i in 1 2 3; do [ "$(has_text Skip)" = "yes" ] && { tap_text "Skip"; sleep 4; }; done
if wait_text "Manage" 40; then pass "the admin account reaches the admin tabs"; else fail "the admin account did not reach the admin tabs"; fi
adb exec-out screencap -p > "$OUTD/q9-admin.png"
tap_text "Manage"; sleep 5
adb exec-out screencap -p > "$OUTD/q10-manage.png"

# 6. the phone gate is still closed: sign out and look at what is left on screen
tap_text "=Account"; sleep 4
scroll_to "Sign out"; tap_text "Sign out"; sleep 8
adb exec-out screencap -p > "$OUTD/q11-after-signout.png"
if wait_text "All kinds of trips" 30; then pass "sign-out lands on the welcome step"; else fail "welcome step is not on screen after sign-out"; fi
say "after sign-out -- 'Your phone number' present: $(has_text 'Your phone number')"
say "after sign-out -- 'Sign in first.' present: $(has_text 'Sign in first.')"
say "after sign-out -- any text field present: $(has_edit)"
[ "$(has_text 'Your phone number')" = "no" ] || fail "the phone step came back after sign-out"
[ "$(has_text 'Sign in first.')" = "no" ] || fail "a 'Sign in first.' dialog is on screen after sign-out"
[ "$(has_edit)" = "no" ] || fail "a text field that cannot be saved is on the login screen"

adb logcat -d > "$OUTD/qa-logcat.txt" 2>&1
say "-- crash lines:"
grep -E "FATAL EXCEPTION|ANR in|Force finishing|Process $PKG.*died" "$OUTD/qa-logcat.txt" | head -10 | tee -a "$SUM"
say "failures: $FAILS"
say "(end)"
[ "$FAILS" = "0" ] && exit 0
exit 1
