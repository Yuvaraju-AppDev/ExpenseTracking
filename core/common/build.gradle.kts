plugins {
    alias(libs.plugins.expense.android.library)
    alias(libs.plugins.expense.hilt)
}

android {
    namespace = "com.example.expensetracking.core.common"
}

dependencies {
    api(libs.kotlinx.coroutines.android)
}
