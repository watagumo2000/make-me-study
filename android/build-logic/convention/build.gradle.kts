import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "com.makemestudy.buildlogic"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    // compileOnly：実際のバージョンはルートの plugins { ... apply false } で決まる
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
    compileOnly(libs.room.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "makemestudy.android.application"
            implementationClass = "com.makemestudy.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidApplicationCompose") {
            id = "makemestudy.android.application.compose"
            implementationClass = "com.makemestudy.buildlogic.AndroidApplicationComposeConventionPlugin"
        }
        register("androidLibrary") {
            id = "makemestudy.android.library"
            implementationClass = "com.makemestudy.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("androidLibraryCompose") {
            id = "makemestudy.android.library.compose"
            implementationClass = "com.makemestudy.buildlogic.AndroidLibraryComposeConventionPlugin"
        }
        register("androidFeature") {
            id = "makemestudy.android.feature"
            implementationClass = "com.makemestudy.buildlogic.AndroidFeatureConventionPlugin"
        }
        register("jvmLibrary") {
            id = "makemestudy.jvm.library"
            implementationClass = "com.makemestudy.buildlogic.JvmLibraryConventionPlugin"
        }
        register("androidRoom") {
            id = "makemestudy.android.room"
            implementationClass = "com.makemestudy.buildlogic.AndroidRoomConventionPlugin"
        }
        register("hilt") {
            id = "makemestudy.hilt"
            implementationClass = "com.makemestudy.buildlogic.HiltConventionPlugin"
        }
    }
}
