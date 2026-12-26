plugins {
    alias(libs.plugins.expense.android.library)
    alias(libs.plugins.expense.hilt)
    alias(libs.plugins.expense.android.room)
}

android {
    namespace = "com.example.expensetracking.core.database"
}

dependencies {
    implementation(projects.core.security)
    implementation(libs.sqlcipher.android)

    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
