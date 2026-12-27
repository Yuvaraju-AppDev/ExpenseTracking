import java.util.Properties

plugins {
    alias(libs.plugins.expense.android.application)
    alias(libs.plugins.expense.android.compose)
    alias(libs.plugins.expense.hilt)
    alias(libs.plugins.kotlin.serialization)
}

// Signing secrets live in keystore.properties (git-ignored), never in this file.
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
}

android {
    namespace = "com.example.expensetracking"

    signingConfigs {
        if (!keystoreProperties.isEmpty) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "com.yuvaraju.expensetracker"
        versionCode = 4
        versionName = "1.3"
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            // R8 shrinks + obfuscates the release build, which makes the APK
            // much harder to reverse-engineer.
            optimization {
                enable = true
            }
        }
    }
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.data)
    implementation(projects.core.security)
    implementation(projects.core.ui)
    implementation(projects.core.automation)

    implementation(projects.feature.lock)
    implementation(projects.feature.dashboard)
    implementation(projects.feature.transactions)
    implementation(projects.feature.settings)
    implementation(projects.feature.review)
    implementation(projects.feature.widget)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
