package com.joation.pushups.data

data class AlarmItem(
    val hour: Int = 7,
    val minute: Int = 0,
    val pushupGoal: Int = 10,
    val isEnabled: Boolean = false
)
