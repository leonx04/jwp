package com.jwp.app.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.jwp.app.JwpApplication
import com.jwp.app.MainActivity
import com.jwp.app.R
import com.jwp.app.core.format.HIDDEN_AMOUNT
import com.jwp.app.core.format.MoneyFormatter
import com.jwp.app.core.time.parseIso
import com.jwp.app.feature.budgets.list.DEFAULT_CYCLE_START_DAY
import com.jwp.app.feature.settings.currency.CurrencyOption
import com.jwp.app.feature.settings.preferences.FLAG_ON
import com.jwp.app.feature.settings.preferences.SettingKey
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Widget màn hình chính "Hôm nay còn được chi": số còn được chi, mức chi mỗi ngày, mốc tính (ngày nhận thu nhập
 * kế tiếp) và ngân sách đáng chú ý nhất. Tự cập nhật theo chu kỳ của hệ thống và ngay khi dữ liệu trong app đổi
 * (xem `AppContainer`). Chạm vào widget để mở app. Tôn trọng "Ẩn số dư".
 */
class TodayWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        scope.launch {
            try {
                update(context, manager, appWidgetIds)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        /** Cập nhật mọi widget đang có trên màn hình; không làm gì nếu chưa ai thêm widget. */
        suspend fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidgetProvider::class.java))
            if (ids.isNotEmpty()) update(context, manager, ids)
        }

        private suspend fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val container = (context.applicationContext as JwpApplication).container
            val views = runCatching {
                val loaded = container.gateway.query { core ->
                    val safe = core.safeToSpend()
                    val model = TodayWidgetModel(
                        remainingToday = safe.remainingToday,
                        perDay = safe.perDay,
                        untilDate = safe.untilDate,
                        days = safe.days.toInt(),
                        budget = pickWidgetBudget(core.budgetProgress(DEFAULT_CYCLE_START_DAY)),
                    )
                    val hidden = core.getSetting(SettingKey.HIDE_BALANCE.key) == FLAG_ON
                    val symbol = CurrencyOption.fromStorage(core.getSetting(SettingKey.CURRENCY.key)).symbol
                    Triple(model, hidden, symbol)
                }
                render(context, loaded.first, loaded.second, loaded.third)
            }.getOrElse { empty(context) }
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun render(context: Context, model: TodayWidgetModel, hidden: Boolean, symbol: String): RemoteViews {
            val money = MoneyFormatter(Locale.getDefault(), symbol)
            fun amount(value: Long) = if (hidden) HIDDEN_AMOUNT else money.full(value)
            val views = RemoteViews(context.packageName, R.layout.widget_today)
            views.setTextViewText(R.id.widget_label, context.getString(R.string.widget_label))
            views.setTextViewText(R.id.widget_amount, amount(model.remainingToday))
            views.setTextColor(
                R.id.widget_amount,
                context.getColor(if (model.remainingToday < 0) R.color.widget_negative else R.color.widget_text),
            )
            views.setTextViewText(R.id.widget_per_day, context.getString(R.string.widget_per_day, amount(model.perDay)))
            val untilText = parseIso(model.untilDate)?.let {
                context.getString(R.string.widget_until, it.dayOfMonth, it.monthValue, model.days)
            }.orEmpty()
            views.setTextViewText(R.id.widget_until, untilText)
            val budget = model.budget
            if (budget == null) {
                views.setViewVisibility(R.id.widget_budget, android.view.View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_budget, android.view.View.VISIBLE)
                views.setTextViewText(R.id.widget_budget, context.getString(R.string.widget_budget, budget.name, budget.percent))
                views.setTextColor(R.id.widget_budget, context.getColor(if (budget.over) R.color.widget_negative else R.color.widget_muted))
            }
            views.setOnClickPendingIntent(R.id.widget_root, openApp(context))
            return views
        }

        /** Chưa đọc được dữ liệu (DB chưa mở, lỗi tạm): hiện lời mời mở app thay vì để trống. */
        private fun empty(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_today)
            views.setTextViewText(R.id.widget_label, context.getString(R.string.widget_label))
            views.setTextViewText(R.id.widget_amount, context.getString(R.string.widget_open_app))
            views.setTextViewText(R.id.widget_per_day, "")
            views.setTextViewText(R.id.widget_until, "")
            views.setViewVisibility(R.id.widget_budget, android.view.View.GONE)
            views.setOnClickPendingIntent(R.id.widget_root, openApp(context))
            return views
        }
    }
}
