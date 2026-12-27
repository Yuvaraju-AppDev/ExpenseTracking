package com.example.expensetracking.core.domain.widget

/** Lets screens offer "Add widget to home screen" without knowing how the widget is built. */
interface HomeWidgetController {
    /** True when the launcher lets an app place its widget directly. */
    fun canRequestPin(): Boolean

    /** Asks the launcher to place the widget; the launcher shows its own confirmation. */
    fun requestPin(): Boolean
}
