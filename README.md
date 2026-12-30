<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/assets/mark-light-green.svg">
    <img src=".github/assets/mark-green.svg" width="44" height="44" align="absmiddle" alt="">
  </picture>
  Sanagio for Android
</h1>

<p align="center">
  <strong>A food and symptom diary, on your home screen.</strong><br>
  Log what you eat. See what it does.
</p>

<p align="center">
  <a href="https://sanagio.com">Website</a> ·
  <a href="https://sanagio.com/site/install">Install</a> ·
  <a href="https://sanagio.com/site/features">Features</a> ·
  <a href="https://github.com/sanagio/sanagio-android/issues">Issues</a> ·
  <a href="https://github.com/sanagio/sanagio/discussions">Discussions</a>
</p>

<p align="center">
  <a href="https://github.com/sanagio/sanagio-android/releases/latest"><img src="https://img.shields.io/github/v/release/sanagio/sanagio-android?label=release&color=2f6f4e" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/Android-10%2B-2f6f4e" alt="Android 10 or newer">
  <a href="LICENSE"><img src="https://img.shields.io/badge/licence-Apache--2.0-2f6f4e" alt="Licence: Apache 2.0"></a>
</p>

The Android app of [Sanagio](https://sanagio.com), a diary for meals, symptoms, sleep, weight and mood that shows how they relate.

The app is a web view on the diary's own pages at sanagio.com, with what a browser cannot do around it: widgets, shortcuts, a share target, notifications of its own, and today's page without a connection. It uses no library at run time and no Google services.

<p align="center">
  <img src=".github/assets/app-today.webp" width="200" alt="Today: what is done of the day, energy and the three macronutrients, with the app's tab bar below">
  <img src=".github/assets/app-meals.webp" width="200" alt="The meals of a day with their foods and energy">
  <img src=".github/assets/app-history.webp" width="200" alt="History: a month as a calendar of rings, with marks for symptoms and the cycle">
  <img src=".github/assets/app-trends.webp" width="200" alt="Trends: a week's energy and macronutrients in charts">
</p>
<p align="center"><sub>The app on an Android 16 phone (an emulator), signed in to a diary of made-up days.</sub></p>

## Get it

| From | How | Updates |
| --- | --- | --- |
| [sanagio.com](https://sanagio.com/site/install) | Download the file and open it | The app updates itself (the `site` edition) |
| Obtainium | [Add the app in one tap](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22additionalSettings%22:%22%7B%5C%22apkFilterRegEx%5C%22:%5C%22-fdroid%5C%5C%5C%5C.apk$%5C%22%2C%5C%22includePrereleases%5C%22:false%7D%22%2C%22author%22:%22sanagio%22%2C%22id%22:%22com.sanagio.app%22%2C%22name%22:%22Sanagio%22%2C%22url%22:%22https:%2F%2Fgithub.com%2Fsanagio%2Fsanagio-android%22%7D) | Obtainium, from the releases here |
| [Releases](https://github.com/sanagio/sanagio-android/releases/latest) | Download `sanagio-<version>-fdroid.apk` and open it | By hand |

All three are signed with the same key, so one installs over the other and the sign-in and the widgets stay. You need an account at sanagio.com; the diary itself is free.

## The widgets

<p align="center">
  <img src="app/src/main/res/drawable-nodpi/preview_today.png" width="360" alt="The Today widget: energy against the target, what is done of the day, protein, carbs and fat">
  <img src="app/src/main/res/drawable-nodpi/preview_routine.png" width="360" alt="The Daily routine widget: the morning's medication and supplements to tick off">
</p>
<p align="center">
  <img src="app/src/main/res/drawable-nodpi/preview_quick.png" width="300" alt="The Quick log widget: buttons to add food, take a photo or record a memo">
  <img src="app/src/main/res/drawable-nodpi/preview_drink.png" width="300" alt="The Drink widget: a drink logged in one tap">
</p>

Four widgets, drawn by the app for the room they have, light or dark like the diary: today at a glance, the daily routine to tick off, quick log, and a drink in one tap.

## What is in this repository, and what is not

This repository holds the Android app, under the Apache License 2.0. The Sanagio service it connects to is not open source. The code that encrypts a member's diary on the server is public in [sanagio/sanagio](https://github.com/sanagio/sanagio).

A release build shows sanagio.com and asks nothing. A debug build asks at first start which server it shows, for a test against a server of one's own.

## Two editions

One source builds two editions, as Gradle flavours:

| | `site` | `fdroid` |
| --- | --- | --- |
| Comes from | sanagio.com | Obtainium, or a release of this repository; it is built so that F-Droid can carry it |
| Updates | itself, from that website | where it was installed |
| Has the updater and the install permissions | yes (`app/src/site`) | no |

Everything else is `app/src/main` and the same in both. The releases here carry the `fdroid` edition.

## What it does

- The diary in a web view, with the tabs as a bar of the app's own
- The four widgets above
- Shortcuts under a long press on the icon: log food, photo of a meal, voice memo
- Photos and texts shared from other apps go into the diary
- Reminders as notifications of the app itself: the app asks its server at the moments the server names, without a push service
- Today's page as it last was when the server cannot be reached

## Building

Needs a JDK (17 or newer), Gradle 9 and the Android SDK with platform 36 and build tools 36.

```sh
ANDROID_HOME=~/Android/Sdk ./build.sh :app:assembleFdroidRelease
# app/build/outputs/apk/fdroid/release/app-fdroid-release-unsigned.apk

./build.sh :app:testFdroidDebugUnitTest :app:lintFdroidRelease
```

A release build is signed when `FOOD_DIARY_RELEASE_KEYSTORE` (a keystore with the alias `sanagio`) and `FOOD_DIARY_RELEASE_PASSWORD_FILE` (a file with its password) are set; without them it comes out unsigned. A debug build (`:app:assembleFdroidDebug`) asks for its server and may talk to one without TLS, for a test at home; a release build may not.

The widgets are drawings. `FOOD_DIARY_ART=<folder> ./build.sh :app:testFdroidDebugUnitTest` writes a sheet of every widget at every size, light and dark, to look at without a phone.

## Reporting a problem

A bug in the app (a widget, a shortcut, a notification, sharing, how a page is shown): the [issues](https://github.com/sanagio/sanagio-android/issues/new/choose) of this repository. A bug in the diary itself, a question or an idea: [sanagio/sanagio](https://github.com/sanagio/sanagio), where its issues and discussions are. A security problem: see [SECURITY.md](https://github.com/sanagio/sanagio/blob/main/SECURITY.md) of the encryption's repository, which says how to reach us in private.

## Licence

Copyright © Vincent van der Wal. Licensed under the [Apache License, Version 2.0](LICENSE). The name Sanagio and its mark (the pictures under [.github/assets](.github/assets) and the app's icon) are not covered by the licence: they are ours and stand here to show whose app this is.
