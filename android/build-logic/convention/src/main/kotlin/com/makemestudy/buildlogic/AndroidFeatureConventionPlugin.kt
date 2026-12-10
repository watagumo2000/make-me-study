package com.makemestudy.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * 画面単位の機能モジュール（:feature:*）向け。
 * Compose・Hilt・ViewModel・画面遷移・データ層・デザインシステムをまとめて使えるようにする。
 */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("makemestudy.android.library.compose")
            pluginManager.apply("makemestudy.hilt")
            // 画面遷移の行き先（@Serializable なクラス）を定義するため
            pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")

            dependencies {
                add("implementation", project(":core:data"))
                add("implementation", project(":core:designsystem"))
                add("implementation", libs.library("androidx-compose-material3"))
                add("implementation", libs.library("androidx-lifecycle-runtime-compose"))
                add("implementation", libs.library("androidx-lifecycle-viewmodel-compose"))
                add("implementation", libs.library("androidx-hilt-lifecycle-viewmodel-compose"))
                add("implementation", libs.library("androidx-navigation-compose"))

                add("testImplementation", libs.library("kotlinx-coroutines-test"))
                add("testImplementation", libs.library("turbine"))
                add("testImplementation", project(":core:testing"))
            }
        }
    }
}
