plugins {
    alias(libs.plugins.zeus.android.library)
    alias(libs.plugins.zeus.android.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.zeus.core.network"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.logging.interceptor)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.turbine)
    testImplementation(libs.mockk)
}
