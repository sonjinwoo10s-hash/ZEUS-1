plugins {
    alias(libs.plugins.zeus.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.zeus.core.domain"
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui) // provides @Immutable / @Stable runtime annotations
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.paging.runtime)
}
