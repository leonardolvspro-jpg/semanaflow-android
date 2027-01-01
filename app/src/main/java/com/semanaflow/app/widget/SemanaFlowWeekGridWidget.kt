package com.semanaflow.app.widget

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class SemanaFlowWeekGridWidget : SemanaFlowWidget(
    defaultMode = WidgetStateKeys.MODE_WEEK_GRID,
    widgetKindKey = WidgetKind.WEEK_GRID.key
)

class SemanaFlowWeekGridWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SemanaFlowWeekGridWidget()
}

class SemanaFlowComboWidget : SemanaFlowWidget(
    defaultMode = WidgetStateKeys.MODE_WEEK_COMBO,
    widgetKindKey = WidgetKind.COMBO.key
)

class SemanaFlowComboWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SemanaFlowComboWidget()
}
