plugins {
    id("com.android.application")
}

android {
    namespace = "app.nimbule.mediafixture"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "app.nimbule.mediafixture"
        minSdk = 36
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
    jvmToolchain(25)
}
