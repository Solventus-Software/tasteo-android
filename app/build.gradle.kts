plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The Tasteo installation the app opens. Set it in gradle.properties or with
// ./gradlew assembleRelease -PtasteoUrl=https://pos.your-restaurant.com
// The default points the Android emulator at a dev server on your computer.
val tasteoUrl = (findProperty("tasteoUrl") as String?)?.trim()?.takeIf { it.isNotEmpty() } ?: "http://10.0.2.2:3000"

android {
    namespace = "com.tasteo.pos"
    compileSdk = 34
    buildToolsVersion = "34.0.0"

    defaultConfig {
        applicationId = "com.tasteo.pos"
        minSdk = 24
        targetSdk = 34
        versionCode = 2
        versionName = "1.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            // Plain http only for a dev server; release builds need https.
            manifestPlaceholders["usesCleartextTraffic"] = "true"
            buildConfigField("String", "TASTEO_URL", "\"$tasteoUrl\"")
        }
        release {
            isMinifyEnabled = true
            manifestPlaceholders["usesCleartextTraffic"] = "false"
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            buildConfigField("String", "TASTEO_URL", "\"$tasteoUrl\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.webkit:webkit:1.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20231013")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")
    testImplementation("org.mockito:mockito-core:5.8.0")
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.2.1")

    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}
