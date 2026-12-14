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
adb shell settings put global animator_duration_scale 0 > /dev/null 2>&1

dump(){ for try in 1 2 3; do adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml > /dev/null 2>&1 && return 0; sleep 2; done; return 1; }
tap_text() {
  dump
  xy=$(python3 - "$1" <<'PY'
import re,sys
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: raise SystemExit
q=" ".join(sys.argv[1].split()).lower()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    t=" ".join(m.group(1).split()).lower()
    if (t==q[1:]) if q.startswith('=') else (q in t):
        a,b,c,d=map(int,m.groups()[1:]); print((a+c)//2,(b+d)//2); break
PY
)
  echo "tap '$1' at: [$xy]" | tee -a "$SUM"
  [ -n "$xy" ] && adb shell input tap $xy
}
# Exact text match anywhere in the dump: prints yes/no.
has_text() {
  dump
  python3 - "$1" <<'PY'
import re,sys
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: print("no"); raise SystemExit
q=" ".join(sys.argv[1].split()).lower()
for m in re.finditer(r'text="([^"]*)"',x):
    if " ".join(m.group(1).split()).lower()==q: print("yes"); raise SystemExit
print("no")
PY
}
has_edit(){ dump; grep -q 'class="android.widget.EditText"' /tmp/u.xml && echo yes || echo no; }
tap_edit(){ dump
  xy=$(python3 - <<'PY'
x=open('/tmp/u.xml',encoding='utf-8').read()
i=x.find('class="android.widget.EditText"')
if i>0:
    j=x.find('bounds="',i)
    if j>0:
        k=x.find('"',j+8); b=x[j+8:k].replace('[',' ').replace(']',' ').replace(',',' ')
        n=[int(t) for t in b.split()]
        if len(n)==4: print((n[0]+n[2])//2,(n[1]+n[3])//2)
PY
)
  echo "tap_edit at: [$xy]" | tee -a "$SUM"
  [ -n "$xy" ] && adb shell input tap $xy
}
tap_nth_edit(){ dump
  xy=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/u.xml',encoding='utf-8').read()
n=int(sys.argv[1]); hits=[]
for m in re.finditer(r'<node[^>]*class="android.widget.EditText"[^>]*>',x):
    b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',m.group(0))
    if b:
        v=[int(t) for t in b.groups()]; hits.append(((v[0]+v[2])//2,(v[1]+v[3])//2))
if len(hits)>n: print(hits[n][0],hits[n][1])
PY
)
  echo "tap_edit[$1] at: [$xy]" | tee -a "$SUM"
  [ -n "$xy" ] && adb shell input tap $xy
}
fg(){ adb shell dumpsys activity activities 2>/dev/null | grep -m1 -E 'mResumedActivity|topResumedActivity' | grep -q "$PKG"; }
ensure_app(){ if fg; then return 0; fi; fail "app not foreground at: $1"; adb shell am start -n "$ACT" >> "$SUM" 2>&1; sleep 8; fg && return 0; fail "restart did not bring the app back at: $1"; return 1; }
tap_scroll(){ for i in 1 2 3 4 5 6 7 8 9 10; do out=$(tap_text "$1" | tail -1); case "$out" in *"at: []"*) adb shell input swipe 540 1500 540 500 500; sleep 2 ;; *) return 0 ;; esac; done; return 1; }

say "device: $(adb shell getprop ro.build.version.release | tr -d '\r') api $(adb shell getprop ro.build.version.sdk | tr -d '\r')"
say "apk: $(sha256sum "$APK" | awk '{print $1}')"
say "$(adb shell dumpsys package "$PKG" 2>/dev/null | grep -E 'versionCode|versionName' | head -2 | tr '\n' ' ')"
adb uninstall "$PKG" > /dev/null 2>&1
adb logcat -c
adb install "$APK" > "$OUTD/signout-install.log" 2>&1
say "adb install exit: $?"
say "installed: $(adb shell pm path "$PKG" | tr -d '\r')"
say "$(adb shell dumpsys package "$PKG" | grep -E 'versionCode|versionName' | head -2 | tr '\n' ' ')"

# 1) Sign in with the test account.
adb shell am force-stop $PKG; sleep 1
adb shell am start -W -n "$ACT" --es jst_lang en > "$OUTD/signout-start.log" 2>&1
sleep 10
adb shell am force-stop com.google.android.googlesdksetup > /dev/null 2>&1
tap_text "Wait"; tap_text "Close app"; sleep 1
adb exec-out screencap -p > "$OUTD/so1-welcome.png"
say "welcome shows guest button: $(has_text guest)"
tap_text "=Sign in"; sleep 3
tap_nth_edit 0; sleep 1; adb shell input text "zezofawzi1+zzbook@gmail.com"; sleep 1
tap_nth_edit 1; sleep 1; adb shell input text "${ZZ_PASS}"; sleep 1
adb shell input keyevent 4; sleep 2
tap_text "=Sign in"; sleep 12
adb exec-out screencap -p > "$OUTD/so2-after-signin.png"
PHONE_STEP=$(has_text "Your phone number")
say "phone step right after sign-in: $PHONE_STEP"
if [ "$PHONE_STEP" = "yes" ]; then
  # The account has no number on file. Leave the step with system back and relaunch: the session
  # is kept, and the app opens signed in. No number is written to the database.
  say "note: the test account has no phone on file, so the sign-in lands on the phone step"
  adb shell input keyevent 4; sleep 2
  adb shell am force-stop $PKG; sleep 2
  adb shell am start -W -n "$ACT" --es jst_lang en > /dev/null 2>&1; sleep 10
fi
ensure_app "signed in"
tap_text "Skip"; sleep 4; tap_text "Skip"; sleep 4
adb exec-out screencap -p > "$OUTD/so3-signed-in.png"

# 2) Account -> Sign out.
tap_text "Account"; sleep 4
adb exec-out screencap -p > "$OUTD/so4-account.png"
# Scroll the settings page until the sign-out row is on screen, screenshot it, then tap it once.
for i in 1 2 3 4 5 6 7 8 9 10; do
  [ "$(has_text 'Sign out')" = "yes" ] && break
  adb shell input swipe 540 1500 540 500 500; sleep 2
done
adb exec-out screencap -p > "$OUTD/so5-signout-row.png"
say "sign-out row on screen: $(has_text 'Sign out')"
tap_text "Sign out"; sleep 6
adb exec-out screencap -p > "$OUTD/so6-after-signout.png"
ensure_app "after sign out"

# 3) The screen after sign-out must be the welcome step: no phone field, no dialog.
say "after sign-out -- 'Your phone number' present: $(has_text 'Your phone number')"
say "after sign-out -- 'Sign in first.' present: $(has_text 'Sign in first.')"
say "after sign-out -- any text field present: $(has_edit)"
say "after sign-out -- guest button present: $(has_text guest)"
[ "$(has_text 'Your phone number')" = "no" ] || fail "the phone step came back after sign-out"
[ "$(has_text 'Sign in first.')" = "no" ] || fail "a 'Sign in first.' dialog is on screen after sign-out"
[ "$(has_edit)" = "no" ] || fail "a text field that cannot be saved is on the login screen"
[ "$(has_text guest)" = "yes" ] && pass "sign-out lands on the welcome step" || fail "the welcome step is not on screen after sign-out"

# 4) The app is usable again straight away.
tap_text "guest"; sleep 6
tap_text "Skip"; sleep 4; tap_text "Skip"; sleep 4
ensure_app "guest after sign out"
adb exec-out screencap -p > "$OUTD/so7-guest-after-signout.png"
say "guest home shows trips: $(has_text Explore)"

adb logcat -d > "$OUTD/signout-logcat.txt" 2>&1
say "-- crash lines:"
grep -E "FATAL EXCEPTION|ANR in|Force finishing|Process $PKG.*died" "$OUTD/signout-logcat.txt" | head -10 | tee -a "$SUM"
say "failures: $FAILS"
say "(end)"
if [ "$FAILS" != "0" ]; then exit 1; fi
exit 0
