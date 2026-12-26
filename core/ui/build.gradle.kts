plugins {
    alias(libs.plugins.expense.android.library)
    alias(libs.plugins.expense.android.compose)
}

android {
    namespace = "com.example.expensetracking.core.ui"
}

dependencies {
    api(projects.core.model)
    api(libs.androidx.lifecycle.viewmodel.compose)
    api(libs.androidx.lifecycle.runtime.compose)
    api(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)
}
