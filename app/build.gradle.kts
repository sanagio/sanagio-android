plugins {
    id("com.android.application")
}

// The commit the app is built from, as git names it ("805b292", with
// "-dirty" when the tree has changes that are not committed): the app says
// it in its requests and on its server screen, beside its version. Commit
// first, then build, and the file that goes out names the commit it is.
val commit: String = System.getenv("FOOD_DIARY_COMMIT") ?: try {
    providers.exec {
        workingDir = rootDir
        commandLine("git", "describe", "--always", "--dirty", "--abbrev=7")
    }.standardOutput.asText.get().trim()
} catch (e: Exception) {
    ""
}

android {
    namespace = "com.sanagio.app"
    compileSdk = 36

    defaultConfig {
        // The id an installed app is known by for good, the same as the
        // iOS app's (2026-12-27; it was fooddiary.app up to 0.6.3, which a
        // phone holds as another app).
        applicationId = "com.sanagio.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 25
        versionName = "0.8.1"
        buildConfigField("String", "COMMIT", "\"$commit\"")
    }

    // A debug key of one's own (FOOD_DIARY_DEBUG_KEYSTORE, made by build.sh)
    // keeps one signature across machines and builds, so a new build
    // installs over the last one with its sign-in and widgets.
    val debugKey = System.getenv("FOOD_DIARY_DEBUG_KEYSTORE")
    if (!debugKey.isNullOrEmpty()) {
        signingConfigs.getByName("debug") {
            storeFile = file(debugKey)
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    // The release key: what an app that people install is signed with, for
    // good, since a phone only takes an update signed with the key of the
    // app it has. FOOD_DIARY_RELEASE_KEYSTORE names the keystore (alias
    // "sanagio") and FOOD_DIARY_RELEASE_PASSWORD_FILE a file with its
    // password; without them a release build comes out unsigned, which no
    // phone installs and publish.sh refuses.
    val releaseKey = System.getenv("FOOD_DIARY_RELEASE_KEYSTORE")
    val releasePass = System.getenv("FOOD_DIARY_RELEASE_PASSWORD_FILE")
        ?.let { file(it) }?.takeIf { it.isFile }?.readText()?.trim()
    val signed = !releaseKey.isNullOrEmpty() && file(releaseKey).isFile && !releasePass.isNullOrEmpty()
    if (signed) {
        signingConfigs.create("release") {
            storeFile = file(releaseKey!!)
            storePassword = releasePass
            keyAlias = "sanagio"
            keyPassword = releasePass
        }
    }

    // One source, two editions (README, "Two editions"): `site` is the app
    // from the server's website, which updates itself (src/site: Updater,
    // its receiver and the two install permissions); `fdroid` has none of
    // the three and gets its updates from where it was installed, F-Droid or
    // a release of the public repository. Everything else is src/main.
    flavorDimensions += "edition"
    productFlavors {
        create("site") { dimension = "edition" }
        create("fdroid") {
            dimension = "edition"
            // No commit in this edition: its version and the tag it is
            // built from name it, and a build that F-Droid makes from the
            // same tag has to come out the same file, byte for byte.
            buildConfigField("String", "COMMIT", "\"\"")
        }
    }

    // Nothing in the file may depend on where or by whom it was built: a
    // build of the same tag elsewhere (F-Droid's) has to come out the same
    // file. So no block of dependency data in the signature (which only
    // Google can read, and F-Droid's scanner refuses), and below, in the
    // release build, no note of the git checkout it was built in.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildTypes {
        debug {
            // A test build asks which server it shows (ServerActivity), for
            // a test against a laptop at home.
            buildConfigField("String", "SERVER", "\"\"")
        }
        release {
            // The server a release build shows, without asking: the server
            // screen stays away until it is decided how a server of one's
            // own is offered (2026-12-30). Empty brings the screen back.
            buildConfigField("String", "SERVER", "\"https://sanagio.com\"")
            vcsInfo.include = false
            // Not shrunk: the app has no library to drop, and a shrinker's
            // renaming is one more thing nothing here can run.
            isMinifyEnabled = false
            if (signed) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        buildConfig = true
    }
    lint {
        abortOnError = true
        warningsAsErrors = true
        checkReleaseBuilds = false
        // The widget files name attributes that only newer versions read,
        // and newer SDKs than the one built against come out all the time.
        disable += setOf("UnusedAttribute", "OldTargetApi", "GradleDependency", "AndroidGradlePluginVersion")
    }
}

dependencies {
    // No library at run time: the web view, the widgets and the requests
    // are the platform's own. JUnit runs the tests of what is plain Kotlin.
    testImplementation("junit:junit:4.13.2")
}
