#!/bin/sh
# Builds both editions of one commit and looks into what it built, so the
# two never drift (README, "Two editions"):
#
#   ./release.sh <folder> [--offline]      # with ANDROID_HOME and the release key's two variables set
#
# It refuses a tree with changes, runs the unit tests and lint of both
# editions, builds both release APKs and checks them: the site's must have
# the updater and the two install permissions, F-Droid's none of the three,
# both the same id, version and signing certificate. Then it copies them to
# the folder: sanagio-<version>.apk (the site's; publish.sh puts it on a
# server's website) and sanagio-<version>-fdroid.apk (for the release of
# the public repository, which F-Droid compares its own build with).
set -e
here=$(cd "$(dirname "$0")" && pwd)
out=${1:?usage: release.sh <folder> [gradle options]}
shift
: "${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}"
root=$(git -C "$here" rev-parse --show-toplevel)
[ -z "$(git -C "$root" status --porcelain -- android)" ] || { echo "android/ has changes that are not committed: commit first"; exit 1; }
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort | tail -1)
"$here/build.sh" "$@" :app:clean :app:testSiteDebugUnitTest :app:testFdroidDebugUnitTest :app:lintSiteRelease :app:lintFdroidRelease :app:assembleSiteRelease :app:assembleFdroidRelease
site=$here/app/build/outputs/apk/site/release/app-site-release.apk
fdroid=$here/app/build/outputs/apk/fdroid/release/app-fdroid-release.apk
[ -f "$site" ] && [ -f "$fdroid" ] || { echo "a release build is missing or unsigned: set FOOD_DIARY_RELEASE_KEYSTORE and FOOD_DIARY_RELEASE_PASSWORD_FILE"; exit 1; }
badging() { "$tools/aapt2" dump badging "$1"; }
perms() { "$tools/aapt2" dump permissions "$1"; }
classes() { for d in $(unzip -Z1 "$1" 'classes*.dex'); do unzip -p "$1" "$d" > "$here/build/check.dex"; "$tools/dexdump" "$here/build/check.dex" | grep "Class descriptor" ; done; rm -f "$here/build/check.dex"; }
cert() { "$tools/apksigner" verify --print-certs "$1" 2>/dev/null | sed -n 's/^Signer #1 certificate SHA-256 digest: //p'; }
fail() { echo "release.sh: $1"; exit 1; }
mkdir -p "$here/build"
id() { badging "$1" | sed -n "s/^package: name='\([^']*\)' versionCode='\([^']*\)' versionName='\([^']*\)'.*/\1 \2 \3/p"; }
[ "$(id "$site")" = "$(id "$fdroid")" ] || fail "the editions differ in id or version: $(id "$site") / $(id "$fdroid")"
[ -n "$(cert "$site")" ] && [ "$(cert "$site")" = "$(cert "$fdroid")" ] || fail "the editions are not signed with the same key"
for p in REQUEST_INSTALL_PACKAGES UPDATE_PACKAGES_WITHOUT_USER_ACTION; do
  perms "$site" | grep -q "$p" || fail "the site's edition lacks $p"
  ! perms "$fdroid" | grep -q "$p" || fail "F-Droid's edition asks for $p"
done
classes "$site" | grep -q "/Updater;" || fail "the site's edition has no updater"
! classes "$fdroid" | grep -q "/Updater" || fail "F-Droid's edition carries the updater"
set -- $(id "$site")
mkdir -p "$out"
cp "$site" "$out/sanagio-$3.apk"
cp "$fdroid" "$out/sanagio-$3-fdroid.apk"
echo "$1 $3 (build $2), signed $(cert "$site")"
echo "  $out/sanagio-$3.apk         the website's edition: ./publish.sh puts it on a server's website"
echo "  $out/sanagio-$3-fdroid.apk  F-Droid's edition: attach it to the release v$3 of the public repository"
