plugins {
    alias(libs.plugins.expense.android.feature)
}

android {
    namespace = "com.example.expensetracking.feature.widget"
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
}
