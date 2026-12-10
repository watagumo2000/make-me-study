plugins {
    alias(libs.plugins.makemestudy.android.library)
}

android {
    namespace = "com.makemestudy.core.testing"
}

// テストでだけ使う部品（偽物のリポジトリなど）。各モジュールの testImplementation から使う
dependencies {
    api(projects.core.data)
    api(libs.junit4)
    api(libs.kotlinx.coroutines.test)
}
