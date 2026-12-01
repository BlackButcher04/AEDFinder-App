import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// ---------------------------------------------------------------------------
// Release signing.
//
// The keystore and its passwords live in keystore.properties, which is
// gitignored next to keystore/*.jks. A clone without that file still builds:
// the release variant is left unsigned instead of failing configuration.
// ---------------------------------------------------------------------------
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        FileInputStream(keystorePropertiesFile).use { load(it) }
    }
}

android {
    namespace = "my.uum.aedfinder"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "my.uum.aedfinder"
        // BUILD_PLAN 6: the client must install on any device the group can
        // borrow, not just the newest emulator image.
        minSdk = 24
        targetSdk = 34
        versionCode = 4
        versionName = "1.3"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (keystorePropertiesFile.exists()) {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }

            optimization {
                // R8 is not in this workstation's offline Gradle cache, so a
                // shrunk release cannot be produced here. Ship it unshrunk and
                // re-enable on a machine with network access; the signed APK
                // is what the report needs, and debug builds are the demo.
                enable = false
            }
        }
    }

    compileOptions {
        // Java 17: what AGP 9 builds against, and what the JDK on the
        // build machines (21 / Studio's 25) can emit.
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        // The JVM unit tests cover plain Java (zone maths, JSON handling)
        // and never touch android.jar stubs.
        unitTests.isReturnDefaultValues = true
    }

    lint {
        // :app:lintVitalRelease resolves com.android.tools.lint:lint-gradle,
        // which is not in the offline cache, so assembleRelease cannot run the
        // release lint gate on this machine. Lint is a quality gate, not a
        // build step: run it on a networked machine before publishing.
        checkReleaseBuilds = false
    }
}

// ---------------------------------------------------------------------------
// Offline dependency pinning.
//
// appcompat 1.8.0 requests org.jetbrains.kotlin:kotlin-stdlib:2.1.20 as a
// transitive dependency. This workstation has no route to Maven Central and
// only 2.2.10 / 2.3.21 are in the Gradle cache, so resolution -- and with it
// every build -- fails before a single class is compiled.
//
// The Kotlin standard library is backward compatible: 2.2.10 is a superset
// of 2.1.20, and this module contains no Kotlin code at all. Pinning the
// three stdlib artifacts to the cached version is therefore safe.
//
// A machine with network access can delete this block; Gradle will then take
// whatever appcompat asks for.
// ---------------------------------------------------------------------------
configurations.configureEach {
    resolutionStrategy {
        force(
            "org.jetbrains.kotlin:kotlin-stdlib:2.2.10",
            "org.jetbrains.kotlin:kotlin-stdlib-jdk7:2.2.10",
            "org.jetbrains.kotlin:kotlin-stdlib-jdk8:2.2.10",
        )
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
