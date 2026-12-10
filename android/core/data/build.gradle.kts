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
    // 問題パックのダウンロード：HTTP は OkHttp、型つきの API 定義は Retrofit、定期実行は WorkManager
    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    api(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.robolectric)
    testImplementation(libs.turbine)
    testImplementation(projects.core.testing)
}
