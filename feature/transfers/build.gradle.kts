plugins {
    alias(libs.plugins.zeus.android.library)
    alias(libs.plugins.zeus.android.compose)
    alias(libs.plugins.zeus.android.hilt)
}

android {
    namespace = "com.zeus.feature.transfers"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:ui"))
    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.paging.compose)
    implementation(libs.androidx.hilt.navigation.compose)
}
