#!/bin/zsh
# Full check before a commit: unit tests, debug build, UI tests, monkey run, crashes, Download folder and app data
# unchanged, warnings, release build, code graph. Takes 25-40 minutes; do not stop it midway, it restores the
# debug app's data at the end. Usage: SEEDS="881 882" zsh tools/check/check.sh > check.log 2>&1
source ${0:A:h}/env.sh
cd $ROOT || exit 1
S=$WORK; A=$ADB; SEEDS=${SEEDS:-"1 2"}
rm -f app/build/test-results/testDebugUnitTest/*.xml(N) app/build/outputs/androidTest-results/connected/uitest/*.xml(N)
./gradlew :app:testDebugUnitTest -q > $S/t.log 2>&1; echo tests=$?
python3 - <<'PY'
import glob, re
t = f = 0
for p in glob.glob("app/build/test-results/testDebugUnitTest/*.xml"):
    s = open(p).read(); m = re.search(r'tests="(\d+)".*?failures="(\d+)"', s); t += int(m.group(1)); f += int(m.group(2))
print("tests", t, "failures", f)
PY
./gradlew :app:assembleDebug -q > $S/d.log 2>&1 || { echo DEBUG_FAILED; exit 1; }; echo debug=0
python3 ${0:A:h}/missing_members.py app/build/outputs/apk/debug/*.apk
# room for the installs: with too little the new build is not installed and no UI test runs, which looked like a pass
free=$($A shell df -k /data | awk 'END{print int($4/1024)}'); echo "free ${free} MB"
[ "$free" -ge 1000 ] || { echo "STORAGE_FAIL: under 1000 MB free on the emulator (adb shell pm trim-caches 9G)"; exit 1; }
zsh ${0:A:h}/backup.sh | tail -1
$A install -r app/build/outputs/apk/debug/*.apk > $S/i.log 2>&1; grep -q '^Success' $S/i.log || { tail -2 $S/i.log; echo INSTALL_FAIL; exit 1; }; echo installed
$A shell find /sdcard/Download | sort > $S/dl_before.txt
./gradlew :app:connectedUitestAndroidTest --max-workers=2 > $S/ui.log 2>&1; echo ui=$?
python3 - <<'PY'
import re, glob
for p in glob.glob('app/build/outputs/androidTest-results/connected/uitest/*.xml'):
    s = open(p).read(); print('uitests', re.search(r'tests="(\d+)" failures="(\d+)"', s).groups())
    for m in re.finditer(r'<testcase name="([^"]+)"[^>]*>\s*<failure[^>]*>(.*?)\n', s, re.S): print(' FAIL', m.group(1), m.group(2)[:250])
PY
if ! grep -hq 'tests="[1-9]' app/build/outputs/androidTest-results/connected/uitest/*.xml(N) /dev/null; then
  zsh ${0:A:h}/restore.sh | grep -E '_SAME|_DIFF|^Only in|differ$'; echo "UITESTS_FAIL: none ran, see $S/ui.log"; exit 1
fi
$A shell rm -f /data/local/tmp/uitest-fail.png; $A logcat -c; $A logcat -b crash -c
python3 -I tools/monkey/guarded_run.py ${=SEEDS} > $S/monkey.log 2>&1; echo monkey=$?
grep -i 'secret mode' $S/monkey.log | sed -n '1p;$p'
echo "crashes $($A logcat -d -b crash | grep -c "$APP")"
$A logcat -d | grep -A10 'FATAL EXCEPTION' | head -16
# exceptions the app caught and logged under its own tag, most frequent first
$A logcat -d -s OpumSkipped:W | grep -E 'OpumSkipped: [A-Za-z]+[.:][A-Za-z.]+$' | grep -oE 'OpumSkipped: [A-Za-z.]+' | sort | uniq -c | sort -rn | head -8
$A shell find /sdcard/Download | sort > $S/dl_after.txt; diff $S/dl_before.txt $S/dl_after.txt && echo DL_SAME
zsh ${0:A:h}/restore.sh | grep -E '_SAME|_DIFF|^Only in|differ$'
./gradlew :app:compileDebugKotlin :app:compileDebugUnitTestKotlin :app:compileUitestAndroidTestKotlin --rerun > $S/w.log 2>&1; echo wbuild=$?; grep -c '^w:' $S/w.log | sed 's/^/warnings=/'
./gradlew :app:assembleRelease --max-workers=1 -q > $S/r.log 2>&1; echo release=$?
# gaps of an incomplete build (NoSuchFieldError / NoSuchMethodError), in the APKs that ship and that the UI tests ran on
python3 ${0:A:h}/missing_members.py app/build/outputs/apk/release/*.apk app/build/outputs/apk/uitest/*.apk
if command -v graphify > /dev/null; then graphify update . > /dev/null 2>&1; echo graph=$?; fi
echo "logs in $S"
