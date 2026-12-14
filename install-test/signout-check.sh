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
adb install "$APK" > "$OUTD/signout-install.log" 2>&1
say "adb install exit: $?"
say "apk sha256: $(sha256sum "$APK" | awk '{print $1}')"
say "installed: $(adb shell pm path "$PKG" | tr -d '\r')"
# Android 13+ puts a POST_NOTIFICATIONS dialog over the app at first launch: it swallowed every
# tap in the earlier runs. Grant it up front, and dismiss it if it still appears.
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS > /dev/null 2>&1
say "notification permission: $(adb shell dumpsys package "$PKG" | grep -m1 POST_NOTIFICATIONS | tr -d '\r')"
say "$(adb shell dumpsys package "$PKG" | grep -E 'versionCode|versionName' | head -2 | tr '\n' ' ')"

# 1) The app opens on the welcome step.
adb shell am force-stop $PKG; sleep 1
adb shell am start -W -n "$ACT" --es jst_lang en > "$OUTD/signout-start.log" 2>&1
say "am start: $(grep -m1 -E 'Status|Error' "$OUTD/signout-start.log" | tr -d '\r')"
say "pid: $(adb shell pidof "$PKG" | tr -d '\r')"
say "focus: $(adb shell dumpsys window 2>/dev/null | grep -m1 'mCurrentFocus' | tr -d '\r')"
tap_text "Allow"; tap_text "While using the app"; tap_text "OK"
if wait_text "All kinds of trips" 90; then
  pass "welcome step on launch"
else
  fail "the welcome step never appeared on launch"
  say "diag focus: $(adb shell dumpsys window 2>/dev/null | grep -m1 'mCurrentFocus' | tr -d '\r')"
  say "diag dump: $(adb shell uiautomator dump --compressed /sdcard/d.xml 2>&1 | tr -d '\r' | head -2)"
  say "diag nodes: $(adb shell cat /sdcard/d.xml 2>/dev/null | grep -c '<node')"
  adb exec-out screencap -p > "$OUTD/so0-diag.png"
  adb logcat -d > "$OUTD/diag-logcat.txt" 2>&1
  say "diag logcat tail: $(grep -E "FATAL|AndroidRuntime|JSLife|ActivityManager: Start proc" "$OUTD/diag-logcat.txt" | tail -5 | tr '\n' ' ')"
fi
adb exec-out screencap -p > "$OUTD/so1-welcome.png"

# 2) Sign in with the test account.
if tap_text "=Sign in"; then
  if wait_text "Email" 30; then pass "sign-in form opened"; else fail "the sign-in form did not open"; fi
  tap_edit 0; sleep 1; adb shell input text "zezofawzi1+zzbook@gmail.com"; sleep 2
  tap_edit 1; sleep 1; adb shell input text "${ZZ_PASS}"; sleep 2
  adb shell input keyevent 4; sleep 2
  tap_text "=Sign in"; sleep 14
else
  fail "could not open the sign-in form"
fi
adb exec-out screencap -p > "$OUTD/so2-after-signin.png"
PHONE_STEP=$(has_text "Your phone number")
say "phone step right after sign-in: $PHONE_STEP"
if [ "$PHONE_STEP" = "yes" ]; then
  # The account has no number on file. Leave the step with system back and relaunch: the session is
  # kept, and the app opens signed in. No number is written to the database.
  say "note: the test account has no phone on file, so sign-in lands on the phone step"
  adb shell input keyevent 4; sleep 2
  adb shell am force-stop $PKG; sleep 2
  adb shell am start -W -n "$ACT" --es jst_lang en > /dev/null 2>&1; sleep 10
fi
# The tour can appear once after signing in; it only ever needs a Skip.
for i in 1 2 3; do [ "$(has_text Skip)" = "yes" ] && { tap_text "Skip"; sleep 4; }; done
if wait_text "Account" 45; then pass "signed in: the Account tab is there"; else fail "the app never reached the signed-in tabs"; fi
adb exec-out screencap -p > "$OUTD/so3-signed-in.png"

# 3) Account -> Sign out.
tap_text "=Account"; sleep 4
adb exec-out screencap -p > "$OUTD/so4-account.png"
if scroll_to "Sign out"; then
  adb exec-out screencap -p > "$OUTD/so5-signout-row.png"
  pass "the sign-out row is on screen"
  tap_text "Sign out"
else
  fail "the sign-out row was never found on the Account screen"
fi
sleep 8
adb exec-out screencap -p > "$OUTD/so6-after-signout.png"
ensure_app "after sign out"

# 4) The screen after sign-out must be the welcome step: no phone field, no dialog, no form.
if wait_text "All kinds of trips" 30; then pass "sign-out lands on the welcome step"; else fail "the welcome step is not on screen after sign-out"; fi
say "after sign-out -- 'Your phone number' present: $(has_text 'Your phone number')"
say "after sign-out -- 'Sign in first.' present: $(has_text 'Sign in first.')"
say "after sign-out -- any text field present: $(has_edit)"
[ "$(has_text 'Your phone number')" = "no" ] || fail "the phone step came back after sign-out"
[ "$(has_text 'Sign in first.')" = "no" ] || fail "a 'Sign in first.' dialog is on screen after sign-out"
[ "$(has_edit)" = "no" ] || fail "a text field that cannot be saved is on the login screen"

# 5) The app is usable again straight away.
tap_text "guest"; sleep 6
for i in 1 2 3; do [ "$(has_text Skip)" = "yes" ] && { tap_text "Skip"; sleep 4; }; done
ensure_app "guest after sign out"
adb exec-out screencap -p > "$OUTD/so7-guest-after-signout.png"

adb logcat -d > "$OUTD/signout-logcat.txt" 2>&1
say "-- crash lines:"
grep -E "FATAL EXCEPTION|ANR in|Force finishing|Process $PKG.*died" "$OUTD/signout-logcat.txt" | head -10 | tee -a "$SUM"
say "failures: $FAILS"
say "(end)"
[ "$FAILS" = "0" ] && exit 0
exit 1
