plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.iykeafrica.budgettracker"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.iykeafrica.budgettracker"
        minSdk = 24
        targetSdk = 36
        versionCode = 10
        versionName = "1.7"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // A separate app, so tests and trial builds can never touch real expenses.
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.biometric)   // app lock
    implementation(libs.material)
    implementation(libs.constraintlayout)
    implementation(libs.navigation.fragment)
    implementation(libs.navigation.ui)
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)

    // Room (local database)
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)

    // Retrofit + Gson (HTTP calls to Google Sheets)
    implementation(libs.retrofit)
    implementation(libs.converter.gson)

    // OkHttp logging interceptor (for debugging network calls)
    implementation(libs.logging.interceptor)

    // ViewModel + LiveData
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.livedata)

    // ExecutorService helper (runs background work in Java)
    implementation(libs.lifecycle.runtime)

    implementation(libs.recyclerview)
    implementation(libs.cardview)
}