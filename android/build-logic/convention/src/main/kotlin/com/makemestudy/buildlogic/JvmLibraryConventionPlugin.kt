package com.makemestudy.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * Android に依存しない純粋な Kotlin モジュール（:core:model, :core:domain など）向け。
 * Android の仕組みを使わないので、テストが速く、PC 上だけで動かせる。
 */
class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.jvm")

            extensions.configure<JavaPluginExtension> {
                sourceCompatibility = JAVA_VERSION
                targetCompatibility = JAVA_VERSION
            }
            configureKotlinCompile()

            dependencies {
                add("testImplementation", libs.library("junit4"))
            }
        }
    }
}
