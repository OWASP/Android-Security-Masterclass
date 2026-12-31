plugins {
    id("mobsec.android.application")
}

dependencies {
    implementation(project(":common"))
    implementation(project(":core-auditor"))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}

