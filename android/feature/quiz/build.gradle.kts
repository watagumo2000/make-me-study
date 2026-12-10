plugins {
    alias(libs.plugins.makemestudy.android.feature)
}

android {
    namespace = "com.makemestudy.feature.quiz"

    defaultConfig {
        // このモジュールを使うアプリのリリースビルドに、難読化の除外ルールを渡す
        consumerProguardFiles("consumer-rules.pro")
    }
}
