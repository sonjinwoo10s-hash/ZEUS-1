import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "com.zeus.buildlogic"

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
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
    compileOnly(libs.hilt.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = libs.plugins.zeus.android.application.get().pluginId
            implementationClass = "ZeusAndroidApplicationPlugin"
        }
        register("androidLibrary") {
            id = libs.plugins.zeus.android.library.get().pluginId
            implementationClass = "ZeusAndroidLibraryPlugin"
        }
        register("androidCompose") {
            id = libs.plugins.zeus.android.compose.get().pluginId
            implementationClass = "ZeusAndroidComposePlugin"
        }
        register("androidHilt") {
            id = libs.plugins.zeus.android.hilt.get().pluginId
            implementationClass = "ZeusAndroidHiltPlugin"
        }
    }
}
