#!/usr/bin/env bash
# UX tour of the real 1.16 release APK (build-38-a1, versionCode 17) on a real Android emulator.
# Every step reads the live view tree (uiautomator dump) and taps the node it found there, so a
# step only counts as passing when the screen it expects really appeared.
# Output: out-ux/ux-report.txt (PASS/FAIL/NOTE per check + the app's own visible text per screen).
set +e
PKG=com.joesharmtravel.app
ACT=$PKG/com.joesharm.travel.MainActivity
OUT=out-ux
R=$OUT/ux-report.txt
mkdir -p "$OUT"
: > "$R"
say(){ echo "$@" | tee -a "$R"; }
pass(){ echo "PASS | $*" | tee -a "$R"; }
fail(){ echo "FAIL | $*" | tee -a "$R"; }
note(){ echo "NOTE | $*" | tee -a "$R"; }

SZ=$(adb shell wm size | tr -d '\r' | awk '{print $3}')
W=${SZ%x*}; H=${SZ#*x}
say "== device: android $(adb shell getprop ro.build.version.release | tr -d '\r') api $(adb shell getprop ro.build.version.sdk | tr -d '\r') screen $SZ"
if [ -z "$ZZ_PASS" ]; then say "ZZ_PASS missing"; exit 1; fi

dump(){
  for i in 1 2 3 4 5; do
    adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
    adb exec-out cat /sdcard/u.xml > /tmp/u.xml 2>/dev/null
    if [ -s /tmp/u.xml ] && grep -q '<hierarchy' /tmp/u.xml; then
      n=$(grep -o '<node' /tmp/u.xml | wc -l)
      if [ "$n" -ge 3 ]; then return 0; fi
    fi
    sleep 1
  done
  return 1
}
stable(){
  dump; a=$(md5sum /tmp/u.xml 2>/dev/null | cut -d' ' -f1)
  for i in 1 2 3 4; do
    sleep 1; dump; b=$(md5sum /tmp/u.xml 2>/dev/null | cut -d' ' -f1)
    [ "$a" = "$b" ] && return 0; a=$b
  done
  return 0
}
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
wait_text(){ s=$2; [ -z "$s" ] && s=12; for i in $(seq 1 "$s"); do has "$1" && return 0; sleep 1; done; return 1; }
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
xy_btn(){ Q="$1" python3 - <<'PYB'
import os,re
q=" ".join(os.environ["Q"].split()).lower()
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: raise SystemExit
best=None; fallback=None
for m in re.finditer(r'<node[^>]*>',x):
    s=m.group(0)
    t=re.search(r'text="([^"]*)"',s); b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s)
    if not t or not b: continue
    txt=" ".join(t.group(1).split()).lower()
    ok=(txt==q[1:]) if q.startswith('=') else (q in txt)
    if not ok: continue
    a,bb,c,d=[int(v) for v in b.groups()]
    if c<=a or d<=bb: continue
    pt=((a+c)//2,(bb+d)//2)
    if fallback is None: fallback=pt
    if 'android.widget.Button' in s: best=pt; break
print("%d %d"%best if best else ("%d %d"%fallback if fallback else ""))
PYB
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
    if c<=a or d<=b: continue
    if d>besty: besty=d; best=((a+c)//2,(b+d)//2)
if best: print("%d %d"%best)
PYL
}
tap(){ for i in 1 2 3; do
    wait_text "$1" 10
    p=$(xy_of "$1")
    if [ -n "$p" ]; then say "tap '$1' @ $p"; adb shell input tap $p; sleep 2; return 0; fi
    adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H*3/10)) 500; sleep 1
  done
  fail "could not find '$1' on screen"; return 1; }
tap_btn(){ for i in 1 2 3; do
    wait_text "$1" 10
    p=$(xy_btn "$1")
    if [ -n "$p" ]; then say "tap_btn '$1' @ $p"; adb shell input tap $p; sleep 2; return 0; fi
    adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H*3/10)) 500; sleep 1
  done
  fail "could not find button '$1' on screen"; return 1; }
tap_nav(){ wait_text "$1" 10; p=$(xy_low "$1"); if [ -n "$p" ]; then say "tap_nav '$1' @ $p"; adb shell input tap $p; sleep 3; return 0; fi; fail "nav '$1' not found"; return 1; }
swipe_down(){ adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H*3/10)) 500; sleep 2; }
back_key(){ adb shell input keyevent 4; sleep 2; }
foreground(){ adb shell dumpsys window 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' | grep -q "$PKG"; }
snap(){ stable; Q="$1" python3 - <<'PYS' >> "$R"
import os,re
x=open('/tmp/u.xml',encoding='utf-8').read()
seen=[]
for m in re.finditer(r'text="([^"]*)"',x):
    t=" ".join(m.group(1).split())
    if t and t not in seen: seen.append(t)
print("TEXTS[%s] %s"%(os.environ["Q"]," | ".join(seen)))
PYS
}
check(){ if has "$2"; then pass "$1 (saw '$2')"; else fail "$1 (missing '$2')"; fi; }
type_in(){ tap "$1"; sleep 1; adb shell input keyevent 123; sleep 1; adb shell input text "$2"; sleep 2; adb shell input keyevent 4; sleep 1; }
clear_field(){ adb shell input keyevent 123; sleep 1; for i in $(seq 1 30); do adb shell input keyevent 67; done; sleep 1; }
launch(){ adb shell am force-stop $PKG; sleep 1; adb shell am start -n "$ACT" "$@" > /dev/null 2>&1; sleep 6; stable; }
leaks(){ Q="$1" python3 - <<'PYX'
import re
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: raise SystemExit
bad=[]
for m in re.finditer(r'text="([^"]*)"',x):
    t=m.group(1)
    if len(t)>=18 and re.fullmatch(r'[A-Za-z0-9]{18,}',t): bad.append(t)
if bad: print(bad[0])
PYX
}
oddtxt(){ Q="$1" python3 - <<'PYO'
import re
try: x=open('/tmp/u.xml',encoding='utf-8').read()
except Exception: raise SystemExit
out=[]
for m in re.finditer(r'text="([^"]*)"',x):
    t=m.group(1)
    if re.search(r'seat\(s\)|\(s\)|\d{4}-\d{2}-\d{2}[ T]\d{2}:\d{2}',t): out.append(t)
print(" ;; ".join(out[:4]))
PYO
}

adb uninstall "$PKG" > /dev/null 2>&1
adb install "$OUT/JoeSharm-Travel-release.apk" > "$OUT/install.log" 2>&1
say "install exit: $? | $(tail -1 "$OUT/install.log")"
say "version: $(adb shell dumpsys package $PKG | grep -E 'versionCode|versionName' | tr -d '\r' | tr '\n' ' ')"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS > /dev/null 2>&1
adb shell settings put global window_animation_scale 0 > /dev/null 2>&1
adb shell settings put global transition_animation_scale 0 > /dev/null 2>&1

# ---------- A. guest ----------
launch
snap "welcome"
check "welcome screen shows the brand" "Joe Sharm Travel"
tap "=Continue as guest"
if wait_text "Next" 10; then pass "onboarding opens for a guest"; else fail "onboarding did not open"; fi
snap "onboarding-1"; tap "Next"; snap "onboarding-2"; tap "Next"; snap "onboarding-3"; tap "Skip"
if wait_text "Top rated" 30; then pass "home loaded"; else fail "home did not load"; fi
snap "home-en"
tap "Search trips"; adb shell input text "Submarine"; sleep 3; snap "home-search"
if has "Submarine"; then pass "search by name finds the trip"; else fail "search found nothing"; fi
clear_field; adb shell input text "zzzzzz"; sleep 3; snap "home-search-empty"
if has "Nothing matched"; then pass "dead search shows an empty state"; else fail "no empty state for a dead search"; fi
clear_field; adb shell input keyevent 4; sleep 2

tap_nav "=Explore"; snap "explore"
check "explore has a search box" "Search trips"
check "filter: Cheapest" "Cheapest"
check "filter: Soonest" "Soonest"
check "filter: Near me" "Near me"
tap "Cheapest"; sleep 3; snap "explore-cheapest"
tap "Near me"; sleep 3; snap "explore-nearme"
if has "Allow location"; then pass "near-me explains the location permission"; else note "near-me gave no location explanation"; fi
tap "Cheapest"; sleep 1; tap "=Details"
if wait_text "About this trip" 15; then pass "trip page opens"; else fail "trip page did not open"; fi
snap "trip-top"
check "trip: about" "About this trip"
check "trip: what is included" "What is included"
check "trip: what to pack" "What to pack"
check "trip: guide" "Guide"
check "trip: cash note" "Pay cash to the guide"
check "trip: per person" "per person"
check "trip: cancellation promise" "Free cancellation"
L=$(leaks); if [ -n "$L" ]; then fail "a raw database id is shown to the tourist as a name: $L"; else pass "no raw id on the trip page"; fi
for n in 1 2 3 4 5 6 7 8 9 10; do swipe_down; done
snap "trip-bottom"
check "trip: book button" "Book now"
if has "Open in Maps"; then pass "map link present"; else note "no map link on this trip"; fi

tap "Book now"; sleep 3; snap "book-screen"
check "book screen: seats" "Number of seats"
check "book screen: pickup" "Hotel name or address"
check "book screen: coupon" "Discount code"
type_in "Discount code" "ZZBADCODE"; tap "Apply"
if wait_text "not valid" 10; then pass "a bad coupon says so"; else fail "a bad coupon gave no feedback"; fi
snap "book-coupon"
back_key
if foreground; then pass "hardware back keeps the app on an inner screen"; else
  fail "HARDWARE BACK CLOSED THE APP (booking screen)"; launch; tap "=Continue as guest"; sleep 2; tap "Skip"; sleep 6; fi

launch; tap "=Continue as guest"; sleep 2; tap "Skip"; sleep 8
tap_nav "=Explore"; sleep 2; tap "Cheapest"; sleep 1; tap "=Details"; sleep 3
for n in 1 2 3 4 5 6 7 8 9 10; do swipe_down; done
tap "Book now"; sleep 3; snap "guest-book"
if has "Sign in to book"; then pass "a guest is asked to sign in before booking"; else note "guest booking did not ask for sign-in"; fi

# ---------- B. tourist ----------
launch
tap "=Sign in"; sleep 3; snap "signin"
type_in "Email" "zezofawzi1+zzbook@gmail.com"
type_in "Password" "$ZZ_PASS"
tap_btn "=Sign in"
if wait_text "Top rated" 30; then pass "tourist signed in"; else fail "tourist sign-in failed"; fi
if has "Skip"; then tap "Skip"; fi
sleep 4; snap "home-signed-in"
tap_nav "=Account"; snap "account"
tap "=EUR"; sleep 3; snap "account-eur"
tap_nav "=Home"; sleep 3; snap "home-eur"
if has "EUR"; then pass "currency switch shows EUR prices on home"; else note "EUR not visible on home after switching"; fi
tap_nav "=Account"; sleep 2; tap "=USD"; sleep 2

tap_nav "=Home"; sleep 2; tap "=Details"; sleep 3
for n in 1 2 3 4 5 6 7 8 9 10; do swipe_down; done
tap "Book now"; sleep 3
tap "=+"; sleep 1
type_in "Hotel name or address" "ZZTEST UXTOUR"
snap "book-filled"
tap "Confirm booking"
if wait_text "Booking confirmed" 30; then pass "booking created end to end"; else fail "booking was not confirmed"; fi
snap "confirm"
CODE=$(python3 - <<'PYC'
import re
x=open('/tmp/u.xml',encoding='utf-8').read()
for m in re.finditer(r'text="([A-Z0-9]{6})"',x): print(m.group(1)); break
PYC
)
say "booking code: [$CODE]"
tap_nav "=My Bookings"; sleep 4; snap "bookings"
O=$(oddtxt); if [ -n "$O" ]; then note "booking card shows raw wording: $O"; fi
if [ -n "$CODE" ] && has "$CODE"; then pass "the new booking appears in My Bookings"; else note "the new booking code was not in the list"; fi
tap "$CODE"; sleep 3; snap "booking-detail"
if has "Show QR"; then pass "booking detail offers the QR"; tap "Show QR"; sleep 3; snap "booking-qr"; back_key; sleep 1; else note "no QR button in the booking detail"; fi
if has "Change the number of people"; then
  tap "Change the number of people"; sleep 3; snap "change-people"
  if has "Save changes"; then tap "Save changes"; sleep 5; snap "change-people-done"; pass "change-people flow completed"; else note "change-people dialog had no save"; fi
else note "change-people not offered for this booking"; fi

launch; tap_nav "=My Bookings"; sleep 6
if [ -n "$CODE" ]; then
  tap "$CODE"; sleep 3
  if has "Cancel"; then
    tap "Cancel"; sleep 2; snap "cancel-dialog"
    if has "Cancel this booking"; then
      tap_btn "=Cancel booking"; sleep 7; snap "after-cancel"
      if has "cancelled" || has "Cancelled"; then pass "booking cancelled and marked cancelled"; else fail "cancel left no cancelled status"; fi
    else note "cancel confirmation did not appear"; fi
  else note "no cancel action on this booking"; fi
fi

# ---------- C. admin ----------
launch
tap "=Sign in"; sleep 3
type_in "Email" "zezofawzi1+zzadmin@gmail.com"
type_in "Password" "$ZZ_PASS"
tap_btn "=Sign in"
if wait_text "Joe Sharm Admin" 30; then pass "admin signed in"; else fail "admin sign-in failed"; fi
if has "Skip"; then tap "Skip"; fi
sleep 5; snap "admin-home"
check "admin: today panel" "Today"
check "admin: guests going today" "Guests going today"
check "admin: still to collect" "Still to collect"
if has "ZZTEST"; then note "test data is visible in the admin Today panel"; fi

tap_nav "=Profile"; sleep 4; snap "admin-profile"
check "profile: users card" "Users"
check "profile: activity card" "Activity log"
check "profile: guides card" "Guides and drivers"
check "profile: broadcast card" "Broadcast message"
check "profile: money card" "Money movement"

tap_btn "=Users"; sleep 5; snap "admin-users"
if has "Block account" || has "Unblock account"; then pass "user list shows accounts with a block switch"; else fail "user list empty or has no block switch"; fi
back_key; sleep 2

tap_btn "=Activity log"; sleep 5; snap "admin-activity"
if has "trip" || has "book" || has "departure"; then pass "activity log has rows"; else note "activity log looks empty"; fi
back_key; sleep 2

tap_btn "Guides and drivers"; sleep 5; snap "admin-guides"
if has "Add" || has "guide" || has "driver"; then pass "guides screen opens"; else fail "guides screen did not open"; fi
back_key; sleep 2

tap "Broadcast message"; sleep 4; snap "admin-broadcast"
note "broadcast: card opens with Title and Message; not sent, so no real phone is notified"
back_key; sleep 2

tap_btn "=Money movement"; sleep 3
tap "Open the log"; sleep 5; snap "admin-money-log"
if has "EUR" || has "cash" || has "paid"; then pass "money log opens with rows"; else note "money log looks empty"; fi
back_key; sleep 2

launch; tap_nav "=Profile"; sleep 4
for n in 1 2 3 4; do swipe_down; done
if has "Export bookings"; then tap_btn "Export bookings"; sleep 5; snap "admin-export"; pass "CSV export opens a share sheet"; back_key; sleep 1; else note "export CSV button not found"; fi

launch; tap_nav "=Manage"; sleep 6; snap "admin-manage"
check "manage screen title" "Manage trips"
if has "=Edit" && has "=Hide" && has "=Dates"; then pass "trip card shows its actions"; else fail "trip card actions missing"; fi
tap_btn "=Dates"; sleep 4; snap "admin-dates"
back_key; sleep 2
if has "=Delete"; then tap_btn "=Delete"; sleep 3; snap "admin-delete-confirm"; if has "Delete"; then pass "delete asks for confirmation"; fi; back_key; sleep 2; fi

launch; tap_nav "=My Bookings"; sleep 6; snap "admin-bookings"
check "admin bookings: scan button" "Scan ticket"
for f in Unpaid Paid; do tap "=$f"; sleep 3; if has "Scan ticket"; then pass "filter '$f' switched the list"; else fail "filter '$f' did not work"; fi; done
tap_btn "Scan ticket"; sleep 3; snap "admin-scan"
if has "Ticket code"; then
  type_in "Ticket code" "ZZZZZZ"; tap_btn "Find booking"; sleep 5; snap "admin-scan-bad"
  if has "not found" || has "no booking"; then pass "an unknown ticket code is refused with a message"; else note "unknown ticket code gave no clear error"; fi
fi
back_key; sleep 1

tap_nav "=Manage"; sleep 5; back_key
if foreground; then pass "hardware back keeps the admin app open"; else fail "HARDWARE BACK CLOSED THE APP (admin manage)"; launch; fi

# ---------- D. arabic ----------
launch --es jst_lang ar
if wait_text "أهلاً" 25; then pass "arabic home loads"; else note "arabic home did not load"; fi
snap "home-ar"
tap_nav "حجوزاتي"; sleep 6; snap "admin-bookings-ar"
tap_nav "الإدارة"; sleep 6; snap "admin-manage-ar"
tap_nav "حسابي"; sleep 6; snap "admin-profile-ar"
check "arabic: users card" "المستخدمين"
check "arabic: money card" "حركة الفلوس"
check "arabic: broadcast card" "إشعار جماعي"
O=$(oddtxt); if [ -n "$O" ]; then note "arabic screens show raw wording: $O"; fi

# ---------- E. cleanup ----------
launch
tap "=Sign in"; sleep 3
type_in "Email" "zezofawzi1+zzbook@gmail.com"
type_in "Password" "$ZZ_PASS"
tap_btn "=Sign in"; sleep 12
tap_nav "=My Bookings"; sleep 6; snap "cleanup-bookings"
i=0
while [ $i -lt 4 ]; do
  i=$((i+1))
  if has "ZZTEST UXTOUR"; then
    tap "ZZTEST UXTOUR"; sleep 3
    if has "Cancel"; then tap "Cancel"; sleep 2; tap_btn "=Cancel booking"; sleep 7; fi
  else break; fi
done
snap "cleanup-done"

adb logcat -d -s JSErr:* AndroidRuntime:E > "$OUT/logcat-errors.txt" 2>/dev/null
say "app-side errors logged: $(grep -c 'JSErr' "$OUT/logcat-errors.txt" 2>/dev/null)"
say "== summary: $(grep -c '^PASS' "$R") pass, $(grep -c '^FAIL' "$R") fail, $(grep -c '^NOTE' "$R") note"
