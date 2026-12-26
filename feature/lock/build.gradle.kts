plugins {
    alias(libs.plugins.expense.android.feature)
}

android {
    namespace = "com.example.expensetracking.feature.lock"
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.security)
    implementation(libs.androidx.lifecycle.process)
}
