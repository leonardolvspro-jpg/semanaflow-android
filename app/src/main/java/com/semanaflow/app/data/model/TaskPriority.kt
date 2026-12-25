package com.semanaflow.app.data.model

import androidx.compose.ui.graphics.Color

enum class TaskPriority(
    val label: String,
    val sortOrder: Int,
    val colorHex: Long
) {
    LOW("Baixa", 1, 0xFF0D9488),
    MEDIUM("Média", 2, 0xFFD97706),
    HIGH("Alta", 3, 0xFFEA580C),
    URGENT("Urgente", 4, 0xFFE11D48);

    val color: Color get() = Color(colorHex)

    companion object {
        fun fromString(value: String?): TaskPriority {
            if (value == null) return MEDIUM
            return entries.firstOrNull {
                it.name.equals(value, ignoreCase = true) ||
                    it.label.equals(value, ignoreCase = true)
            } ?: MEDIUM
        }
    }
}
