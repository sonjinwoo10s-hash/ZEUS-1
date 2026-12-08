plugins {
    alias(libs.plugins.zeus.android.library)
    alias(libs.plugins.zeus.android.compose)
}

android {
    namespace = "com.zeus.core.ui"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.coil3.compose)
    implementation(libs.coil3.network.okhttp)
}
