package com.semanaflow.app.data.model

data class DeviceCalendar(
    val id: Long,
    val displayName: String,
    val accountName: String,
    val accountType: String,
    val colorInt: Int,
    val isVisible: Boolean,
    val isPrimary: Boolean,
    val canWrite: Boolean
) {
    val isGoogleAccount: Boolean
        get() = accountType.equals("com.google", ignoreCase = true) ||
            accountName.contains("@gmail.com", ignoreCase = true)
}
