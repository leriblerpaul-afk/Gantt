#!/usr/bin/env bash
# Tests sur émulateur Android (exécuté par GitHub Actions dans android-emulator-runner).
#  1. tests instrumentés (base réelle, parcours utilisateur, captures d'écran) ;
#  2. mise à jour de l'APK par-dessus une version précédente sans perte de données ;
#  3. démarrage de l'APK release (minifié) et vérification de l'absence de plantage.
set -uo pipefail
OUT=build/emulator-report
mkdir -p "$OUT/screenshots"
PKG=com.gantt.personal.debug
TEST_PKG=$PKG.test
RUNNER=androidx.test.runner.AndroidJUnitRunner
status=0

adb wait-for-device
adb shell settings put global window_animation_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global animator_duration_scale 1
# Les dialogues « Pixel Launcher ne répond pas » de l'émulateur ne doivent pas intercepter les gestes.
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure anr_show_background 0
adb shell wm size > "$OUT/device.txt"; adb shell getprop ro.build.version.release >> "$OUT/device.txt"

echo "::group::Installation"
adb install -r ci-apks/v1/app-debug.apk
adb install -r ci-apks/v1/app-debug-androidTest.apk
echo "::endgroup::"

echo "::group::Tests instrumentés"
adb shell am instrument -w -r -e notClass com.gantt.personal.UpgradeSeed,com.gantt.personal.UpgradeVerify \
  $TEST_PKG/$RUNNER | tee "$OUT/instrumentation.txt"
if ! grep -q "^OK (" "$OUT/instrumentation.txt"; then echo "::error::Échec des tests instrumentés"; status=1; fi
adb pull /sdcard/Android/data/$PKG/files/screenshots/. "$OUT/screenshots/" || echo "Pas de captures"
echo "::endgroup::"

echo "::group::Mise à jour de l'APK sans perte de données"
adb shell am instrument -w -r -e class com.gantt.personal.UpgradeSeed $TEST_PKG/$RUNNER | tee "$OUT/upgrade-seed.txt"
V1=$(adb shell dumpsys package $PKG | grep -m1 versionName | tr -d ' \r')
adb install -r ci-apks/v2/app-debug.apk
V2=$(adb shell dumpsys package $PKG | grep -m1 versionName | tr -d ' \r')
echo "Avant : $V1 / Après : $V2" | tee "$OUT/upgrade-versions.txt"
adb shell am instrument -w -r -e class com.gantt.personal.UpgradeVerify $TEST_PKG/$RUNNER | tee "$OUT/upgrade-verify.txt"
if ! grep -q "^OK (" "$OUT/upgrade-seed.txt" || ! grep -q "^OK (" "$OUT/upgrade-verify.txt" || [ "$V1" = "$V2" ]; then
  echo "::error::Échec du test de mise à jour"; status=1
fi
echo "::endgroup::"

echo "::group::Démarrage de l'APK release minifié"
adb uninstall com.gantt.personal >/dev/null 2>&1 || true
adb logcat -c
adb install -r ci-apks/release-test-signed.apk
adb shell am start -W -n com.gantt.personal/.MainActivity | tee "$OUT/release-start.txt"
sleep 6
adb shell screencap -p /sdcard/release.png && adb pull /sdcard/release.png "$OUT/screenshots/11_release_demarrage.png"
adb logcat -d > "$OUT/logcat-release.txt"
if ! adb shell pidof com.gantt.personal >/dev/null || grep -q "FATAL EXCEPTION" "$OUT/logcat-release.txt"; then
  echo "::error::L'APK release plante au démarrage"; grep -A 30 "FATAL EXCEPTION" "$OUT/logcat-release.txt" | head -60; status=1
fi
echo "::endgroup::"

exit $status
