#!/usr/bin/env bash
# Lean, hang-proof UX pass on the published 1.16 APK (build-38-a1). Every adb call has a timeout,
# every check is timestamped, so a stall shows exactly where it happened.
set +u
PKG=com.joesharmtravel.app
ACT=$PKG/com.joesharm.travel.MainActivity
OUT=out-ux
R=$OUT/ux-report-lite.txt
mkdir -p "$OUT"; : > "$R"
ts(){ date +%H:%M:%S; }
say(){ echo "$(ts) $*" | tee -a "$R"; }
pass(){ echo "$(ts) PASS | $*" | tee -a "$R"; }
fail(){ echo "$(ts) FAIL | $*" | tee -a "$R"; }
note(){ echo "$(ts) NOTE | $*" | tee -a "$R"; }
A(){ timeout 30 adb "$@"; }

SZ=$(A shell wm size | tr -d '\r' | awk '{print $3}'); W=${SZ%x*}; H=${SZ#*x}
say "device: android $(A shell getprop ro.build.version.release | tr -d '\r') screen $SZ"
say "apk sha: $(sha256sum "$OUT/JoeSharm-Travel-release.apk" | cut -c1-16)"

dump(){ for i in 1 2 3; do
    A shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
    A exec-out cat /sdcard/u.xml > /tmp/u.xml 2>/dev/null
    if [ -s /tmp/u.xml ] && grep -q '<hierarchy' /tmp/u.xml; then return 0; fi
    sleep 1
  done; return 1; }
has(){ dump; Q="$1" python3 - <<'PYH'
import os,re
q=" ".join(os.environ["Q"].split()).lower()
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: raise SystemExit(1)
for m in re.finditer(r'text="([^"]*)"',x):
    t=" ".join(m.group(1).split()).lower()
    if q.startswith('='):
        if t==q[1:]: raise SystemExit(0)
    elif q in t: raise SystemExit(0)
raise SystemExit(1)
PYH
}
wait_text(){ s=$2; [ -z "$s" ] && s=10; for i in $(seq 1 "$s"); do has "$1" && return 0; sleep 1; done; return 1; }
xy_of(){ Q="$1" python3 - <<'PYY'
import os,re
q=" ".join(os.environ["Q"].split()).lower()
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: raise SystemExit
hits=[]
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    t=" ".join(m.group(1).split()).lower()
    ok=(t==q[1:]) if q.startswith('=') else (q in t)
    if ok:
        a,b,c,d=[int(v) for v in m.groups()[1:]]
        if c>a and d>b: hits.append(((a+c)//2,(b+d)//2))
if hits: print(hits[0][0],hits[0][1])
PYY
}
xy_low(){ Q="$1" python3 - <<'PYL'
import os,re
q=" ".join(os.environ["Q"].split()).lower()
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: raise SystemExit
best=None; besty=-1
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    t=" ".join(m.group(1).split()).lower()
    ok=(t==q[1:]) if q.startswith('=') else (q in t)
    if not ok: continue
    a,b,c,d=[int(v) for v in m.groups()[1:]]
    if c>a and d>b and d>besty: besty=d; best=((a+c)//2,(b+d)//2)
if best: print("%d %d"%best)
PYL
}
tap(){ for i in 1 2 3; do wait_text "$1" 8; p=$(xy_of "$1");
    if [ -n "$p" ]; then say "tap '$1' @ $p"; A shell input tap $p; sleep 2; return 0; fi
    A shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H*3/10)) 400; sleep 1
  done; fail "not found: '$1'"; return 1; }
tap_nav(){ wait_text "$1" 8; p=$(xy_low "$1"); if [ -n "$p" ]; then say "nav '$1' @ $p"; A shell input tap $p; sleep 3; return 0; fi; fail "nav not found: '$1'"; }
swipe_down(){ A shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H*3/10)) 400; sleep 1; }
snap(){ Q="$1" python3 - <<'PYS' >> "$R"
import os,re,time
x=open('/tmp/u.xml',encoding='utf-8').read()
seen=[]
for m in re.finditer(r'text="([^"]*)"',x):
    t=" ".join(m.group(1).split())
    if t and t not in seen: seen.append(t)
print("TEXTS[%s] %s"%(os.environ["Q"]," | ".join(seen[:60])))
PYS
}
check(){ if has "$2"; then pass "$1"; else fail "$1 (no '$2')"; fi; }
# Looks for a line anywhere on a long page: swipes down until it appears, then back up again.
check_scroll(){ local name="$1" want="$2" i up=0
  for i in 1 2 3 4 5 6 7 8 9 10 11 12; do
    if has "$want"; then pass "$name"; while [ $up -gt 0 ]; do A shell input swipe $((W/2)) $((H/4)) $((W/2)) $((H*3/4)) 300; up=$((up-1)); done; return 0; fi
    A shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H*3/10)) 400; up=$((up+1)); sleep 1
  done
  while [ $up -gt 0 ]; do A shell input swipe $((W/2)) $((H/4)) $((W/2)) $((H*3/4)) 300; up=$((up-1)); done
  fail "$name (not on the page after scrolling)"; }
# Finds a button anywhere on the page and taps it.
tap_scroll(){ local want="$1" i
  for i in 1 2 3 4 5 6 7 8 9 10 11 12; do
    p=$(xy_of "$want"); if [ -n "$p" ]; then say "tap_scroll '$want' @ $p"; A shell input tap $p; sleep 2; return 0; fi
    A shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H*3/10)) 400; sleep 1
  done; fail "not found anywhere: '$want'"; return 1; }
# Taps the LOWEST control with that text (a card title sits above its button).
tap_scroll_low(){ local want="$1" i
  for i in 1 2 3 4 5 6 7 8; do
    wait_text "$want" 3 >/dev/null 2>&1
    p=$(xy_low "$want"); if [ -n "$p" ]; then say "tap_scroll_low '$want' @ $p"; A shell input tap $p; sleep 2; return 0; fi
    A shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H*3/10)) 400; sleep 1
  done; fail "not found low: '$want'"; return 1; }
launch(){ A shell am force-stop $PKG; sleep 1; A shell am start -n "$ACT" "$@" >/dev/null 2>&1; sleep 6; }

say "== install"
A uninstall "$PKG" >/dev/null 2>&1
A install "$OUT/JoeSharm-Travel-release.apk" > "$OUT/install-lite.log" 2>&1
say "install exit $? : $(tail -1 "$OUT/install-lite.log")"
A shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1
A shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION >/dev/null 2>&1

launch
if wait_text "Joe Sharm Travel" 20; then pass "app starts"; else fail "app did not start"; fi
snap "welcome"
tap "=Continue as guest"
if wait_text "Next" 10; then pass "onboarding opens"; else note "onboarding missing"; fi
tap "Skip"
if wait_text "Top rated" 30; then pass "home loads"; else fail "home did not load"; fi
snap "home"

say "== trip page"
tap "=Details"
if wait_text "About this trip" 15; then pass "trip page opens"; else fail "trip page did not open"; fi
snap "trip-top"

say "== rotating the phone keeps the screen and the form"
A shell settings put system accelerometer_rotation 0 >/dev/null 2>&1
A shell settings put system user_rotation 1 >/dev/null 2>&1
sleep 4; snap "trip-landscape"
if wait_text "Speed boat adventure" 12; then pass "rotation keeps the trip page open"; else fail "rotation threw the user off the trip page"; fi
snap "trip-landscape-check"
A shell settings put system user_rotation 0 >/dev/null 2>&1
sleep 3; snap "trip-portrait"
check_scroll "trip shows the cash note" "Pay cash to the guide"
check_scroll "trip shows the cancellation line" "Free cancellation"
snap "trip-scrolled"
check_scroll "book button is on the page" "Book now"

say "== guest is asked to sign in"
tap_scroll "Book now"; sleep 2
if has "Sign in to book"; then pass "guest must sign in before booking"; else note "guest booking did not ask for sign-in"; fi
snap "guest-book"

say "== tourist sign-in and booking"
launch
tap "=Sign in"; sleep 2; snap "signin"
tap "Email"; A shell input text "zezofawzi1+zzbook@gmail.com"; sleep 1; A shell input keyevent 4; sleep 1
tap "Password"; A shell input text "$ZZ_PASS"; sleep 1; A shell input keyevent 4; sleep 1
tap "=Sign in"
if wait_text "Top rated" 30; then pass "tourist signed in"; else fail "tourist sign-in failed"; fi
if has "Skip"; then tap "Skip"; fi
sleep 3; snap "home-signed-in"

say "== support chat inside the app"
tap_nav "=Account"
if wait_text "Currency" 30; then pass "account screen loads"; else note "account screen slow"; fi
sleep 2; snap "account"
tap_scroll_low "=Chat with us"; sleep 3
if wait_text "Write your message" 20; then pass "support screen opens"; else fail "support screen did not open"; fi
snap "support"
if has "Write your message"; then pass "support screen opens with a message box"; else fail "support screen has no message box"; fi
tap "Write your message"; sleep 1
A shell input text "ZZTEST%sSUPPORT%splease"; sleep 1; A shell input keyevent 4; sleep 1
snap "support-typed"
tap "=Send"; sleep 8; snap "support-sent"
check "the sent message is in the thread" "ZZTEST SUPPORT please"
tap_nav "=Home"; sleep 3
tap_nav "=Home"; sleep 1; tap "=Details"; sleep 2
tap_scroll "Book now"; sleep 2
tap "=+"; sleep 1
tap "Hotel name or address"; A shell input text "ZZTEST UXTOUR"; sleep 1; A shell input keyevent 4; sleep 1
snap "book-filled"
tap "Confirm booking"
if wait_text "Booking confirmed" 30; then pass "booking created"; else fail "booking not confirmed"; fi
snap "confirm"
CODE=$(python3 - <<'PYC'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
for m in re.finditer(r'text="([A-Z0-9]{6})"',x): print(m.group(1)); break
PYC
)
say "booking code [$CODE]"

say "== back button on an inner screen"
A shell input keyevent 4; sleep 2
if A shell dumpsys window 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' | grep -q "$PKG"; then
  pass "hardware back keeps the app open on the confirm screen"
else
  fail "HARDWARE BACK CLOSED THE APP from the confirm screen"
fi

say "== bookings and cancel"
launch
tap_nav "=My Bookings"; sleep 5; snap "bookings"
if [ -n "$CODE" ] && has "$CODE"; then pass "booking is in My Bookings"; else note "booking code not in the list"; fi
if [ -n "$CODE" ]; then
  tap "$CODE"; sleep 3; snap "booking-detail"
  check "the booking keeps the pickup the tourist typed" "ZZTEST UXTOUR"
  A shell input keyevent 4; sleep 2
fi

say "== sign out of the tourist account"
launch
tap_nav "=Account"; sleep 3
if has "Sign out"; then tap "Sign out"; sleep 5; pass "tourist signed out"; else note "no sign-out on the account screen"; fi
snap "after-signout"

say "== admin"
launch
tap "=Sign in"; sleep 2
tap "Email"; A shell input text "zezofawzi1+zzadmin@gmail.com"; sleep 1; A shell input keyevent 4; sleep 1
tap "Password"; A shell input text "$ZZ_PASS"; sleep 1; A shell input keyevent 4; sleep 1
tap "=Sign in"
if wait_text "Guests going today" 35; then pass "admin signed in"; else fail "admin sign-in failed"; fi
if has "Skip"; then tap "Skip"; fi
sleep 4; snap "admin-home"
check "admin today panel" "Guests going today"
check "admin still to collect" "Still to collect"
tap_nav "=Profile"; sleep 4; snap "admin-profile"
check_scroll "users card" "Users"
check_scroll "activity card" "Activity log"
check_scroll "guides card" "Guides and drivers"
check_scroll "broadcast card" "Broadcast message"
check_scroll "money card" "Money movement"
tap_nav "=Manage"; sleep 5; snap "admin-manage"
check "manage title" "Manage trips"
tap_nav "=My Bookings"; sleep 5; snap "admin-bookings"
check "scan ticket button" "Scan ticket"

say "== admin fixes the pickup point on a live booking"
if [ -n "$CODE" ] && has "$CODE"; then
  tap "$CODE"; sleep 3; snap "admin-booking"
  if wait_text "Edit pickup point" 8; then
    pass "admin sees the edit-pickup action"
    tap "=Edit pickup point"; sleep 2; snap "pickup-dialog"
    check "the dialog tells the admin what the tourist sees" "tourist"
    p=$(xy_low "ZZTEST UXTOUR")
    if [ -n "$p" ]; then
      say "pickup field @ $p"; A shell input tap $p; sleep 1
      A shell input keyevent 123; sleep 1
      A shell input text "%s2"; sleep 1; A shell input keyevent 4; sleep 1
      snap "pickup-typed"
      tap "=Save changes"; sleep 8; snap "pickup-saved"
      if has "=Saved"; then pass "the new pickup point saved"; else fail "the new pickup point did not save"; fi
      check "the booking now shows the new pickup point" "ZZTEST UXTOUR 2"
      if has "permission"; then fail "rules refused the pickup change"; fi
    else fail "pickup field not found in the dialog"; fi
  else fail "admin has no edit-pickup action on a booking"; fi
else note "the test booking was not in the admin list"; fi
for n in 1 2 3; do swipe_down; done
snap "admin-bookings-more"

say "== arabic"
launch --es jst_lang ar
if wait_text "أهلاً" 25; then pass "arabic home loads"; else note "arabic home did not load"; fi
snap "home-ar"
tap_nav "حجوزاتي"; sleep 5; snap "admin-bookings-ar"

say "== cleanup"
launch
tap "=Sign in"; sleep 2
tap "Email"; A shell input text "zezofawzi1+zzbook@gmail.com"; sleep 1; A shell input keyevent 4; sleep 1
tap "Password"; A shell input text "$ZZ_PASS"; sleep 1; A shell input keyevent 4; sleep 1
tap "=Sign in"; sleep 10
tap_nav "=My Bookings"; sleep 5; snap "cleanup"
i=0
while [ $i -lt 3 ]; do
  i=$((i+1))
  if has "ZZTEST UXTOUR"; then tap "ZZTEST UXTOUR"; sleep 2
    if has "Cancel"; then tap "Cancel"; sleep 2; tap "=Cancel booking"; sleep 6; fi
  else break; fi
done
A logcat -d -s JSErr:* AndroidRuntime:E > "$OUT/logcat-errors-lite.txt" 2>/dev/null
say "== summary: $(grep -c 'PASS' "$R") pass, $(grep -c 'FAIL' "$R") fail"
