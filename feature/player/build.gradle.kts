plugins {
    alias(libs.plugins.zeus.android.library)
    alias(libs.plugins.zeus.android.compose)
    alias(libs.plugins.zeus.android.hilt)
}

android {
    namespace = "com.zeus.feature.player"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:ui"))
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.hilt.navigation.compose)
}
