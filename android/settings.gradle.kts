pluginManagement {
    // 共通ビルド設定（convention plugins）を別ビルドとして取り込む
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // 各モジュールで勝手にリポジトリを追加させない
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

// projects.core.designsystem のように型安全にモジュールを参照できるようにする
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "make-me-study"

include(":app")
include(":core:designsystem")
include(":core:domain")
include(":core:model")
include(":feature:home")
