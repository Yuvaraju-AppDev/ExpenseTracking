plugins {
    alias(libs.plugins.expense.android.library)
    alias(libs.plugins.expense.hilt)
}

android {
    namespace = "com.example.expensetracking.core.automation"
}

dependencies {
    api(projects.core.domain)
    implementation(projects.core.common)
    implementation(libs.androidx.core.ktx)
    api(libs.androidx.work.runtime.ktx)
    api(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
}
