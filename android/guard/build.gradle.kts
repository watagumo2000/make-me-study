plugins {
    alias(libs.plugins.makemestudy.android.feature)
}

android {
    namespace = "com.makemestudy.guard"
}

dependencies {
    // ブロック画面の中で問題を解くため
    implementation(projects.feature.quiz)
}
