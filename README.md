# Sanagio for Android

The Android app of [Sanagio](https://sanagio.com), a diary for meals, symptoms, sleep, weight and mood that shows how they relate.

The app is a web view on a Sanagio server's own pages, with what a browser cannot do around it: widgets, shortcuts, a share target, notifications of its own, and today's page without a connection. It uses no library at run time and no Google services.

## What is in this repository, and what is not

This repository holds the Android app, under the Apache License 2.0. The Sanagio service it connects to is not open source. The code that encrypts a member's diary on the server is public in [sanagio/sanagio](https://github.com/sanagio/sanagio).

A release build shows sanagio.com and asks nothing. A debug build asks at first start which server it shows, for a test against a server of one's own.

## Two editions

One source builds two editions, as Gradle flavours:

| | `site` | `fdroid` |
| --- | --- | --- |
| Comes from | the website of a Sanagio server | F-Droid, or a release of this repository |
| Updates | itself, from that website | where it was installed |
| Has the updater and the install permissions | yes (`app/src/site`) | no |

Everything else is `app/src/main` and the same in both. The releases here carry the `fdroid` edition.

## What it does

- The diary in a web view, with the tabs as a bar of the app's own
- Four widgets, drawn by the app for the room they have: today at a glance, quick log, a drink in one tap, the daily routine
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

Bugs and questions about the app: the issues of this repository. A security problem: see [SECURITY.md](https://github.com/sanagio/sanagio/blob/main/SECURITY.md) of the encryption's repository, which says how to reach us in private.

## Licence

Copyright © Vincent van der Wal. Licensed under the [Apache License, Version 2.0](LICENSE). "Sanagio" as a name and the logo are not covered by the licence.
