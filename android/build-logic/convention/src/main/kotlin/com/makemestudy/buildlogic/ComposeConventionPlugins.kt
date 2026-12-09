package com.makemestudy.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** Jetpack Compose を使うモジュールに共通の依存関係を追加する */
private fun Project.addComposeDependencies() {
    pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
    dependencies {
        // BOM（部品表）で Compose 関連ライブラリのバージョンをまとめて揃える
        val bom = platform(libs.library("androidx-compose-bom"))
        add("implementation", bom)
        add("androidTestImplementation", bom)
        add("implementation", libs.library("androidx-compose-ui-tooling-preview"))
        add("debugImplementation", libs.library("androidx-compose-ui-tooling"))
    }
}

class AndroidApplicationComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("makemestudy.android.application")
            extensions.configure<ApplicationExtension> {
                buildFeatures { compose = true }
            }
            addComposeDependencies()
        }
    }
}

class AndroidLibraryComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("makemestudy.android.library")
            extensions.configure<LibraryExtension> {
                buildFeatures { compose = true }
            }
            addComposeDependencies()
        }
    }
}
