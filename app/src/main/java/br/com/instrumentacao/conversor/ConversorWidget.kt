package br.com.instrumentacao.conversor

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.sqrt

internal object ConverterState {
    private const val PREFS = "converter_state"

    data class Values(
        val currentMa: Double,
        val rangeMin: Double,
        val rangeMax: Double,
        val unit: String,
        val squareRoot: Boolean
    )

    fun read(context: Context): Values {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val min = prefs.getFloat("range_min", 0f).toDouble()
        val max = prefs.getFloat("range_max", 10f).toDouble()
        return Values(
            prefs.getFloat("current_ma", 12f).toDouble().coerceIn(4.0, 20.0),
            min,
            if (max > min) max else min + 1.0,
            prefs.getString("unit", "bar") ?: "bar",
            prefs.getBoolean("square_root", false)
        )
    }

    fun write(context: Context, values: Values) {
        require(values.currentMa.isFinite() && values.rangeMin.isFinite() && values.rangeMax.isFinite())
        require(values.rangeMax > values.rangeMin)
        require(values.unit.length <= 12)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putFloat("current_ma", values.currentMa.coerceIn(4.0, 20.0).toFloat())
            .putFloat("range_min", values.rangeMin.toFloat())
            .putFloat("range_max", values.rangeMax.toFloat())
            .putString("unit", values.unit.ifBlank { "bar" })
            .putBoolean("square_root", values.squareRoot)
            .apply()
    }

    fun updateWidgets(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, ConversorWidget::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isNotEmpty()) ConversorWidget().onUpdate(context, manager, ids)
    }
}

class ConversorWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_WIDGET) return

        val state = ConverterState.read(context)
        val command = intent.getStringExtra(EXTRA_COMMAND)
        val current = when (command) {
            COMMAND_MINUS -> state.currentMa - 0.5
            COMMAND_PLUS -> state.currentMa + 0.5
            COMMAND_4 -> 4.0
            COMMAND_12 -> 12.0
            COMMAND_20 -> 20.0
            else -> state.currentMa
        }.coerceIn(4.0, 20.0)
        val squareRoot = if (command == COMMAND_MODE) !state.squareRoot else state.squareRoot
        ConverterState.write(context, state.copy(currentMa = current, squareRoot = squareRoot))
        ConverterState.updateWidgets(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, buildViews(context, it)) }
    }

    private fun buildViews(context: Context, widgetId: Int): RemoteViews {
        val state = ConverterState.read(context)
        val fraction = ((state.currentMa - 4.0) / 16.0).coerceIn(0.0, 1.0)
        val outputFraction = if (state.squareRoot) sqrt(fraction) else fraction
        val engineeringValue = state.rangeMin + outputFraction * (state.rangeMax - state.rangeMin)
        val locale = Locale("pt", "BR")
        val percent = format(outputFraction * 100.0, 1, locale)
        val voltage = state.currentMa * 250.0 / 1000.0
        return RemoteViews(context.packageName, R.layout.widget_conversor).apply {
            setTextViewText(R.id.txtTitle, "4–20 mA × ${state.unit}")
            setTextViewText(R.id.txtMa, "${format(state.currentMa, 2, locale)} mA")
            setTextViewText(R.id.txtBar, "${format(engineeringValue, 3, locale)} ${state.unit}")
            setTextViewText(
                R.id.txtSub,
                "${format(state.rangeMin, 0, locale)}–${format(state.rangeMax, 0, locale)} " +
                    "${state.unit} • $percent% • ${format(voltage, 2, locale)} V (250 Ω)"
            )
            setTextViewText(R.id.btnMode, if (state.squareRoot) "Raiz" else "Linear")
            setOnClickPendingIntent(R.id.btnMinus, action(context, widgetId, COMMAND_MINUS))
            setOnClickPendingIntent(R.id.btn4, action(context, widgetId, COMMAND_4))
            setOnClickPendingIntent(R.id.btn12, action(context, widgetId, COMMAND_12))
            setOnClickPendingIntent(R.id.btn20, action(context, widgetId, COMMAND_20))
            setOnClickPendingIntent(R.id.btnPlus, action(context, widgetId, COMMAND_PLUS))
            setOnClickPendingIntent(R.id.btnMode, action(context, widgetId, COMMAND_MODE))
        }
    }

    private fun action(context: Context, widgetId: Int, command: String): PendingIntent {
        val intent = Intent(context, ConversorWidget::class.java).apply {
            action = ACTION_WIDGET
            putExtra(EXTRA_COMMAND, command)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        }
        return PendingIntent.getBroadcast(
            context,
            widgetId * 10 + command.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun format(value: Double, digits: Int, locale: Locale): String =
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }.format(value)

    companion object {
        private const val ACTION_WIDGET = "br.com.instrumentacao.conversor.WIDGET_ACTION"
        private const val EXTRA_COMMAND = "command"
        private const val COMMAND_MINUS = "minus"
        private const val COMMAND_PLUS = "plus"
        private const val COMMAND_4 = "4"
        private const val COMMAND_12 = "12"
        private const val COMMAND_20 = "20"
        private const val COMMAND_MODE = "mode"
    }
}
