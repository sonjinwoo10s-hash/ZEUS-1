plugins {
    alias(libs.plugins.zeus.android.library)
    alias(libs.plugins.zeus.android.compose)
    alias(libs.plugins.zeus.android.hilt)
}

android {
    namespace = "com.zeus.feature.home"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:ui"))
    implementation(libs.coil3.compose)
    implementation(libs.androidx.hilt.navigation.compose)
}
