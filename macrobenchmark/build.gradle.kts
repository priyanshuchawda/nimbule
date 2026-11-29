plugins {
    id("com.android.test")
}

android {
    namespace = "app.nimbule.benchmark"
    compileSdk = 36

    defaultConfig {
        minSdk = 28
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    targetProjectPath = ":app"
    experimentalProperties["android.experimental.self-instrumenting"] = true

    buildTypes {
        create("m0Bench") {
            isMinifyEnabled = true
            signingConfig = signingConfigs.getByName("debug")
            testProguardFiles("proguard-rules.pro")
        }
    }
}

dependencies {
    implementation(libs.benchmark.macro)
    implementation(libs.test.junit)
    implementation(libs.test.runner)
    implementation(libs.arch.core.runtime)
    implementation(libs.profileinstaller)
    implementation(libs.startup.runtime)
    implementation(libs.errorprone.annotations)
}
