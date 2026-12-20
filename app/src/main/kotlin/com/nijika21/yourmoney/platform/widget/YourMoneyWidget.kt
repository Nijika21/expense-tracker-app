package com.nijika21.yourmoney.platform.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.nijika21.yourmoney.MainActivity
import com.nijika21.yourmoney.data.db.dao.WalletDao
import com.nijika21.yourmoney.domain.money.Rupiah
import com.nijika21.yourmoney.domain.time.TimeProvider
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun widgetSnapshotStore(): WidgetSnapshotStore
    fun walletDao(): WalletDao
    fun timeProvider(): TimeProvider
}

/** Minimalist dark home-screen widget showing total balance with privacy toggle and quick cash entry CTA. */
class YourMoneyWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetEntryPoint::class.java,
        )
        val store = entryPoint.widgetSnapshotStore()
        provideContent {
            val revision by store.revision.collectAsState()
            val snapshot = remember(revision) { store.read() }
            WidgetContent(context = context, snapshot = snapshot)
        }
    }
}

@Composable
private fun WidgetContent(
    context: Context,
    snapshot: WidgetSnapshot,
) {
    val quickCashIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(MainActivity.EXTRA_QUICK_CASH_ENTRY, true)
    }

    val balanceText = if (snapshot.balanceHidden) {
        HIDDEN_BALANCE
    } else {
        Rupiah.format(snapshot.totalSaldoIdr)
    }

    // Outer 1dp container renders the subtle border since Glance AppWidget lacks Modifier.border.
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WidgetBorder)
            .cornerRadius(16.dp)
            .padding(1.dp),
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(WidgetCard)
                .cornerRadius(15.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Total saldo",
                    style = TextStyle(
                        color = ColorProvider(WidgetMutedText),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
                Spacer(modifier = GlanceModifier.defaultWeight())
                Box(
                    modifier = GlanceModifier
                        .height(32.dp)
                        .background(WidgetBg)
                        .cornerRadius(8.dp)
                        .clickable(actionRunCallback<ToggleWidgetBlurAction>())
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (snapshot.balanceHidden) "Lihat" else "Tutup",
                        style = TextStyle(
                            color = ColorProvider(WidgetPrimaryText),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
            }

            Text(
                text = balanceText,
                style = TextStyle(
                    color = ColorProvider(WidgetPrimaryText),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )

            Spacer(modifier = GlanceModifier.defaultWeight())

            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .background(WidgetLime)
                    .cornerRadius(12.dp)
                    .clickable(actionStartActivity(quickCashIntent)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+ Catat Tunai",
                    style = TextStyle(
                        color = ColorProvider(WidgetBg),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

/** Toggles whether the cached balance on the widget is masked. */
class ToggleWidgetBlurAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetEntryPoint::class.java,
        )
        entryPoint.widgetSnapshotStore().toggleHidden()
        YourMoneyWidget().updateAll(context)
    }
}

private val WidgetBg = Color(0xFF0C0F17)
private val WidgetCard = Color(0xFF161B23)
private val WidgetBorder = Color(0xFF232B36)
private val WidgetPrimaryText = Color(0xFFF4F7FA)
private val WidgetMutedText = Color(0xFF8B95A5)
private val WidgetLime = Color(0xFFC8F558)
private const val HIDDEN_BALANCE = "Rp •••••••"
