plugins {
    alias(libs.plugins.expense.android.library)
    alias(libs.plugins.expense.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.example.expensetracking.core.data"
}

dependencies {
    api(projects.core.domain)
    implementation(projects.core.common)
    implementation(projects.core.database)
    implementation(projects.core.datastore)
    implementation(libs.kotlinx.serialization.json)
}
