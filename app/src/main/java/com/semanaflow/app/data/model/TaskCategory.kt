package com.semanaflow.app.data.model

enum class TaskCategory(val label: String, val colorHex: Long) {
    WORK("Trabalho", 0xFF4F46E5),
    PERSONAL("Pessoal", 0xFF0D9488),
    STUDY("Estudos", 0xFF7C3AED),
    HEALTH("Saúde", 0xFF16A34A),
    FINANCE("Finanças", 0xFFD97706),
    GENERAL("Geral", 0xFF64748B);

    companion object {
        val defaultLabels: List<String> = entries.map { it.label }

        fun colorHexFor(categoryName: String): Long {
            return entries.firstOrNull {
                it.label.equals(categoryName, ignoreCase = true) ||
                    it.name.equals(categoryName, ignoreCase = true)
            }?.colorHex ?: GENERAL.colorHex
        }
    }
}
