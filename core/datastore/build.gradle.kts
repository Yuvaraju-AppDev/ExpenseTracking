plugins {
    alias(libs.plugins.expense.android.library)
    alias(libs.plugins.expense.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.example.expensetracking.core.datastore"
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.model)
    implementation(projects.core.security)
    implementation(libs.androidx.datastore)
    implementation(libs.kotlinx.serialization.json)
}
