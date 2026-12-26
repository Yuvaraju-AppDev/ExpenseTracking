package com.example.expensetracking.feature.review

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object ReviewDestination

fun NavGraphBuilder.reviewScreen(
    onAddDetected: (detectedId: String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    composable<ReviewDestination> {
        ReviewRoute(onAddDetected = onAddDetected, onOpenSettings = onOpenSettings)
    }
}
