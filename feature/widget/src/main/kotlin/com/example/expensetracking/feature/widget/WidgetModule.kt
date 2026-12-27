package com.example.expensetracking.feature.widget

import com.example.expensetracking.core.domain.widget.HomeWidgetController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class WidgetModule {
    @Binds
    abstract fun bindHomeWidgetController(impl: AndroidHomeWidgetController): HomeWidgetController
}
