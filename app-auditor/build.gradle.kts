plugins {
    id("mobsec.android.application")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(project(":common"))
    implementation(project(":core-auditor"))
    implementation(libs.androidx.lifecycle.runtime.compose)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}

