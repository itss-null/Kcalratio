package cl.joako.kcalratio

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.widget.RemoteViews
import org.json.JSONArray
import java.time.LocalDate

/** 0 = barras, 1 = círculo, 2 = círculo y barras. */
open class Widgets(private val kind: Int) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget)
        views.setImageViewBitmap(R.id.img, draw(context, kind))
        views.setOnClickPendingIntent(R.id.img, PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        manager.updateAppWidget(ids, views)
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            listOf(WidgetBars(), WidgetRing(), WidgetFull()).forEach {
                val ids = manager.getAppWidgetIds(ComponentName(context, it.javaClass))
                if (ids.isNotEmpty()) it.onUpdate(context, manager, ids)
            }
        }

        private fun draw(context: Context, kind: Int): Bitmap {
            val prefs = context.getSharedPreferences("data", Context.MODE_PRIVATE)
            val dark = prefs.getBoolean("dark", false)
            val en = prefs.getString("lang", "es") == "en"
            val style = styleOf(prefs)
            val accent = Color.parseColor(style.accent)
            val ink = Color.parseColor(if (dark) "#ECEEF3" else "#1E222D")
            val track = Color.parseColor(if (dark) "#353A47" else "#D9DDE6")
            val base = Color.parseColor(if (dark) "#1C1F28" else "#FFFFFF")
            val log = JSONArray(prefs.getString(LocalDate.now().toString(), "[]"))
            fun total(k: String) = (0 until log.length()).sumOf { log.getJSONObject(it).optDouble(k, 0.0) }
            fun goal(k: String) = prefs.getString("goal_$k", "").orEmpty().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }

            val w = if (kind == 2) 640 else 320
            val bitmap = Bitmap.createBitmap(w, 320, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val tints = style.sky.map {
                val c = Color.parseColor(it)
                val r = if (dark) 0.45f else 0.30f
                Color.rgb((Color.red(base) * (1 - r) + Color.red(c) * r).toInt(), (Color.green(base) * (1 - r) + Color.green(c) * r).toInt(),
                    (Color.blue(base) * (1 - r) + Color.blue(c) * r).toInt())
            }
            paint.color = base
            if (tints.isNotEmpty()) paint.shader = LinearGradient(0f, 0f, w.toFloat(), 320f, tints.toIntArray(), null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), 320f), 48f, 48f, paint)
            paint.shader = null

            fun text(t: String, x: Float, y: Float, size: Float, align: Paint.Align = Paint.Align.LEFT, color: Int = ink) {
                paint.style = Paint.Style.FILL; paint.color = color; paint.textSize = size; paint.textAlign = align
                canvas.drawText(t, x, y, paint)
            }
            fun bars(keys: List<Pair<String, String>>, left: Float, right: Float) {
                val step = 288f / keys.size
                keys.forEachIndexed { i, (key, name) ->
                    val y = 16f + i * step + step / 2
                    val now = total(key)
                    val g = goal(key)
                    text(name, left, y, 24f)
                    text("%.0f".format(now) + (g?.let { " / %.0f".format(it) } ?: ""), right, y, 24f, Paint.Align.RIGHT)
                    paint.color = track
                    canvas.drawRoundRect(RectF(left, y + 10, right, y + 22), 6f, 6f, paint)
                    paint.color = if (g == null || now <= g) accent else if (key == "sugar") Color.rgb(220, 55, 55) else Color.rgb(245, 180, 0)
                    val part = if (g == null) 0f else (now / g).toFloat().coerceIn(0f, 1f)
                    if (part > 0) canvas.drawRoundRect(RectF(left, y + 10, left + (right - left) * part, y + 22), 6f, 6f, paint)
                }
            }
            fun ring() {
                val now = total("kcal")
                val g = goal("kcal")
                val box = RectF(40f, 40f, 280f, 280f)
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 24f; paint.color = track
                canvas.drawOval(box, paint)
                paint.color = if (g != null && now > g) Color.rgb(245, 180, 0) else accent; paint.strokeCap = Paint.Cap.ROUND
                if (g != null && now > 0) canvas.drawArc(box, -90f, (360 * now / g).toFloat().coerceAtMost(360f), false, paint)
                text("%.0f".format(if (g == null) now else g - now), 160f, 170f, 56f, Paint.Align.CENTER)
                text(if (g == null) (if (en) "eaten" else "consumidas") else (if (en) "left" else "restantes"), 160f, 208f, 24f, Paint.Align.CENTER)
            }
            val protein = "protein" to if (en) "Protein" else "Proteínas"
            val carbs = "carbs" to "Carbs"
            when (kind) {
                0 -> bars(listOf("kcal" to "Kcal", protein, carbs, "fat" to if (en) "Fat" else "Grasas"), 28f, 292f)
                1 -> ring()
                else -> { ring(); bars(listOf(protein, carbs, "sugar" to if (en) "Sugar" else "Azúcar"), 324f, 608f) }
            }
            return bitmap
        }
    }
}

class WidgetBars : Widgets(0)
class WidgetRing : Widgets(1)
class WidgetFull : Widgets(2)
