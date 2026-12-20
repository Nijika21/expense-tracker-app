package com.nijika21.yourmoney.platform.widget

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/** Broadcast receiver backing the home-screen Jetpack Glance widget. */
class YourMoneyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = YourMoneyWidget()
}
