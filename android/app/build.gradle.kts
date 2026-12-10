plugins {
    alias(libs.plugins.makemestudy.android.application)
    alias(libs.plugins.makemestudy.android.application.compose)
    alias(libs.plugins.makemestudy.hilt)
}

android {
    namespace = "com.makemestudy"

    defaultConfig {
        applicationId = "com.makemestudy"
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // デバッグ版とリリース版を同じ端末に同時に入れられるようにする
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
}

dependencies {
    implementation(projects.core.designsystem)
    implementation(projects.core.model)
    implementation(projects.feature.home)
    implementation(projects.feature.quiz)
    implementation(projects.feature.settings)
    implementation(projects.feature.stats)
    implementation(projects.guard)
    implementation(projects.core.data)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
}
