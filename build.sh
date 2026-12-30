#!/bin/sh
# Builds the app: by default the debug APK, which installs beside nothing
# else and talks to a server without TLS too (for a test at home).
#
#   ANDROID_HOME=~/Android/Sdk ./build.sh                 # app/build/outputs/apk/site/debug/app-site-debug.apk
#   ./build.sh :app:testDebugUnitTest :app:lintRelease    # the tests and lint, of both editions
#   ./build.sh :app:assembleRelease                       # app/build/outputs/apk/<edition>/release/app-<edition>-release.apk
#
# There are two editions of one source (README, "Two editions"): `site`,
# which updates itself from its server's website, and `fdroid`, which has
# no updater. A task without an edition in its name does both; with one
# (:app:assembleSiteRelease, :app:testFdroidDebugUnitTest) only that.
#
# The release build is the one people install: signed with the release key
# (FOOD_DIARY_RELEASE_KEYSTORE and FOOD_DIARY_RELEASE_PASSWORD_FILE, see
# app/build.gradle.kts), not debuggable, and to a server with TLS only. It
# does not install over a debug build, nor a debug build over it.
#
# Needs a JDK (17 or newer), Gradle 9 on the PATH (or GRADLE=/path/to/gradle)
# and the Android SDK with platform 36 and build tools 36 (ANDROID_HOME).
# FOOD_DIARY_DEBUG_KEYSTORE names a debug key to sign with; it is made when
# it is not there. With one key, a newer build installs over an older one
# and the sign-in and the widgets stay.
set -e
here=$(cd "$(dirname "$0")" && pwd)
: "${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}"
key=${FOOD_DIARY_DEBUG_KEYSTORE:-}
if [ -n "$key" ] && [ ! -f "$key" ]; then
  mkdir -p "$(dirname "$key")"
  keytool -genkeypair -keystore "$key" -storepass android -keypass android -alias androiddebugkey \
    -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -keysize 2048 -validity 10950
fi
[ $# -gt 0 ] || set -- :app:assembleSiteDebug
exec "${GRADLE:-gradle}" -p "$here" "$@"
