plugins {
    alias(libs.plugins.android.application)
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
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**")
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
