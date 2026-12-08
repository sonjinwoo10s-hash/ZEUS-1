plugins {
    alias(libs.plugins.zeus.android.library)
    alias(libs.plugins.zeus.android.compose)
    alias(libs.plugins.zeus.android.hilt)
}

android {
    namespace = "com.zeus.feature.settings"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:ui"))
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.hilt.navigation.compose)
}
