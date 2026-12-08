plugins {
    alias(libs.plugins.zeus.android.library)
    alias(libs.plugins.zeus.android.compose)
    alias(libs.plugins.zeus.android.hilt)
}

android {
    namespace = "com.zeus.feature.series"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:ui"))

    implementation(libs.coil3.compose)
    implementation(libs.coil3.network.okhttp)
    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.paging.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
}
