plugins {
    alias(libs.plugins.expense.android.feature)
}

android {
    namespace = "com.example.expensetracking.feature.settings"
}

dependencies {
    implementation(projects.core.security)
}
