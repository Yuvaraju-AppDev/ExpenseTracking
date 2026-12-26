plugins {
    alias(libs.plugins.expense.android.library)
    alias(libs.plugins.expense.hilt)
}

android {
    namespace = "com.example.expensetracking.core.security"
}

dependencies {
    implementation(projects.core.common)
    api(libs.androidx.biometric)
    api(libs.androidx.fragment.ktx)
    implementation(libs.androidx.core.ktx)
}
