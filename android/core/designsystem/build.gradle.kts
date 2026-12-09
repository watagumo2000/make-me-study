plugins {
    alias(libs.plugins.makemestudy.android.library.compose)
}

android {
    namespace = "com.makemestudy.core.designsystem"
}

dependencies {
    // テーマを使う側でも Material 3 の部品を使えるように api で公開する
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.ui.graphics)
}
