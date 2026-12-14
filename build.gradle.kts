// Face Mouse 1.0.3 — Android app (Gradle)
//
// The front camera tracks head rotation to move an on-screen cursor, and opening
// then closing the mouth performs a click at that position.
//
//   ./build-apk.sh                  # unit tests + debug APK
//   ./build-apk.sh test             # JVM unit tests only
//   ./gradlew :testDebugUnitTest    # same thing, straight from Gradle
//
// Sources live under app/src (the root project *is* the app module) and the
// paths are mapped with sourceSets below.
//
// Nothing secret is committed: release signing is picked up from environment
// variables or Gradle properties, and is skipped when no keystore is found.

plugins {
    id("com.android.application") version "8.13.2"
}

// Optional release signing.
//   FACE_MOUSE_KEYSTORE        path to the .jks (or -PfaceMouse.keystore=...)
//   FACE_MOUSE_STORE_PASSWORD  store password      (-PfaceMouse.storePassword=...)
//   FACE_MOUSE_KEY_ALIAS       key alias, default "facemouse"
//   FACE_MOUSE_KEY_PASSWORD    key password        (-PfaceMouse.keyPassword=...)
val releaseKeystoreFile = ((findProperty("faceMouse.keystore") as String?)
    ?: System.getenv("FACE_MOUSE_KEYSTORE"))
    ?.let { file(it) }
    ?.takeIf { it.exists() }

android {
    namespace = "com.netgamer.facemouse"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.netgamer.facemouse"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "1.0.3"
    }

    if (releaseKeystoreFile != null) {
        signingConfigs {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = (findProperty("faceMouse.storePassword") as String?)
                    ?: System.getenv("FACE_MOUSE_STORE_PASSWORD")
                keyAlias = (findProperty("faceMouse.keyAlias") as String?)
                    ?: System.getenv("FACE_MOUSE_KEY_ALIAS")
                    ?: "facemouse"
                keyPassword = (findProperty("faceMouse.keyPassword") as String?)
                    ?: System.getenv("FACE_MOUSE_KEY_PASSWORD")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            isShrinkResources = false
            // null when no keystore was supplied: the APK is built unsigned.
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android.txt"), "proguard-rules.pro")
        }
        getByName("debug") {
            // A development build installs next to the real app (separate package id).
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile("app/src/main/AndroidManifest.xml")
            java.srcDirs("app/src/main/java")
            res.srcDirs("app/src/main/res")
            assets.srcDirs("app/src/main/assets")
        }
        getByName("test") {
            java.srcDirs("app/src/test/java")
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/*.kotlin_module"
            )
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Robolectric needs a writable home directory; some CI sandboxes have no HOME.
            val home = System.getenv("HOME") ?: System.getProperty("java.io.tmpdir")
            it.systemProperty("user.home", home)
            // Where the Robolectric render tests write their PNG previews.
            val preview = System.getenv("FACE_MOUSE_PREVIEW_DIR")
                ?: layout.buildDirectory.dir("preview").get().asFile.absolutePath
            it.systemProperty("facemouse.previewDir", preview)
            it.maxHeapSize = "2g"
        }
    }
}

dependencies {
    // Front-camera frame analysis
    implementation("androidx.camera:camera-core:1.4.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.lifecycle:lifecycle-runtime:2.8.7")
    implementation("androidx.annotation:annotation:1.9.1")

    // Face detection + head Euler angles. The bundled variant ships the model
    // inside the APK, so tracking works with no network and no INTERNET permission.
    implementation("com.google.mlkit:face-detection:16.1.7")

    testImplementation("junit:junit:4.13.2")
    // Renders real layouts to PNG so the UI can be checked without a device.
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}
