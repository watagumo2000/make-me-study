package com.makemestudy.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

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
            // JDK 25 でビルドしても、Java 17 にない API を使ったらコンパイルエラーにする
            // （ここのコードは Android 上でも動くため、新しすぎる API は使えない）
            tasks.withType<KotlinJvmCompile>().configureEach {
                compilerOptions.freeCompilerArgs.add("-Xjdk-release=${JAVA_VERSION.majorVersion}")
            }
            tasks.withType<JavaCompile>().configureEach {
                options.release.set(JAVA_VERSION.majorVersion.toInt())
            }

            dependencies {
                add("testImplementation", libs.library("junit4"))
            }
        }
    }
}
