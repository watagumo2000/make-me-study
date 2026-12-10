plugins {
    alias(libs.plugins.makemestudy.jvm.library)
}

dependencies {
    api(projects.core.model)
    // @Inject だけ使う（Hilt 本体には依存しない）。Android 側の Hilt がこのクラスを組み立てられる
    implementation(libs.javax.inject)
}
