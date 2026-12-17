plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

dependencyLocking {
    lockAllConfigurations()
}

android {
    namespace = "app.nimbule"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "app.nimbule"
        minSdk = 36
        targetSdk = 36
        versionCode = 56
        versionName = "0.9.24"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("boolean", "WALLPAPER_MUTATIONS_ENABLED", "true")
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
            proguardFiles("proguard-rules.pro")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        create("busPreview") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".buspreview"
            versionNameSuffix = "-buspreview"
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = true
            buildConfigField("boolean", "WALLPAPER_MUTATIONS_ENABLED", "false")
        }
        create("m0Bench") {
            initWith(getByName("release"))
            applicationIdSuffix = ".m0bench"
            versionNameSuffix = "-m0bench"
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            buildConfigField("boolean", "WALLPAPER_MUTATIONS_ENABLED", "false")
            proguardFiles("m0Bench-proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
    jvmToolchain(25)
}

dependencies {
    // Macrobenchmark profile capture support, isolated from production/debug variants.
    add("m0BenchImplementation", libs.profileinstaller)

    implementation(platform(libs.compose.bom))
    androidTestImplementation(platform(libs.compose.bom))

    implementation(libs.androidx.core)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.collection)
    implementation(libs.androidx.tracing)
    implementation(libs.androidx.media)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3.versioned)
    debugImplementation(libs.compose.ui.tooling)

    // Home widgets (Glance)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)

    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime)
    implementation(libs.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.truth)

    androidTestImplementation(libs.test.junit)
    androidTestImplementation(libs.espresso)
    androidTestImplementation(libs.test.runner)
}
