plugins {
    alias(libs.plugins.makemestudy.android.library)
    alias(libs.plugins.makemestudy.hilt)
    alias(libs.plugins.makemestudy.android.room)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.makemestudy.core.data"

    testOptions {
        // Robolectric のテストで assets（問題データ）を読めるようにする
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    api(projects.core.domain)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.turbine)
    testImplementation(projects.core.testing)
}
