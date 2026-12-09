package com.makemestudy.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * アプリ本体（:app）向けの共通設定。
 * AGP 9 からは Kotlin のコンパイルが AGP に組み込まれたため、kotlin-android プラグインは適用しない。
 */
class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.application")

            extensions.configure<ApplicationExtension> {
                compileSdk = libs.intVersion("compileSdk")
                compileSdkMinor = libs.intVersion("compileSdkMinor")
                defaultConfig {
                    minSdk = libs.intVersion("minSdk")
                    targetSdk = libs.intVersion("targetSdk")
                }
                compileOptions {
                    sourceCompatibility = JAVA_VERSION
                    targetCompatibility = JAVA_VERSION
                }
            }
            configureKotlinCompile()

            dependencies {
                add("testImplementation", libs.library("junit4"))
            }
        }
    }
}
