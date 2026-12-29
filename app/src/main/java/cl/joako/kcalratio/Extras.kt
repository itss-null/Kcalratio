package cl.joako.kcalratio

import android.app.*
import android.content.*
import android.graphics.*
import android.view.*
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

/** Medio reloj que gira al arrastrar el dedo. */
class Dial(context: Context, var value: Float, private val min: Float, private val max: Float, private val step: Float,
           private val unit: String, private val accent: Int, private val ink: Int) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; strokeCap = Paint.Cap.ROUND }
    private val d = resources.displayMetrics.density
    private var lastX = 0f
    private var raw = value

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), (190 * d).toInt())

    override fun onDraw(c: Canvas) {
        val x = width / 2f
        val r = minOf(width / 2f - 8 * d, 160 * d)
        val y = r + 12 * d
        var v = Math.ceil((value - 30 * step).toDouble() / step).toFloat() * step
        while (v <= value + 30 * step) {
            if (v in min..max) {
                val n = Math.round(v / step)
                val a = Math.toRadians(-90.0 + (v - value) / step * 3.0)
                val len = if (n % 10 == 0) 22 * d else 11 * d
                paint.color = ink; paint.alpha = if (n % 10 == 0) 255 else 100; paint.strokeWidth = 2 * d
                val cos = Math.cos(a).toFloat()
                val sin = Math.sin(a).toFloat()
                c.drawLine(x + cos * r, y + sin * r, x + cos * (r - len), y + sin * (r - len), paint)
                if (n % 10 == 0) {
                    paint.textSize = 12 * d
                    c.drawText(Math.round(v).toString(), x + cos * (r - 36 * d), y + sin * (r - 36 * d), paint)
                }
            }
            v += step
        }
        paint.alpha = 255; paint.color = accent; paint.strokeWidth = 5 * d
        c.drawLine(x, y - r - 8 * d, x, y - r + 30 * d, paint)
        paint.textSize = 40 * d; paint.isFakeBoldText = true
        c.drawText((if (step < 1) "%.1f".format(value) else "%.0f".format(value)) + " " + unit, x, y - 20 * d, paint)
        paint.isFakeBoldText = false
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent.requestDisallowInterceptTouchEvent(true)
        if (e.action == MotionEvent.ACTION_MOVE) {
            raw = (raw - (e.x - lastX) / (10 * d) * step).coerceIn(min, max)
            value = Math.round(raw / step) * step
            invalidate()
        }
        lastX = e.x
        return true
    }
}

/** Peso por mes (último registro de cada mes). */
class Chart(context: Context, private val points: List<Pair<String, Float>>, private val target: Float,
            private val accent: Int, private val ink: Int) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val d = resources.displayMetrics.density
    override fun onDraw(c: Canvas) {
        if (points.isEmpty()) return
        val all = points.map { it.second } + listOfNotNull(target.takeIf { it > 0 })
        val low = all.min() - 2
        val high = all.max() + 2
        fun y(v: Float) = 20 * d + (height - 50 * d) * (high - v) / (high - low)
        fun x(i: Int) = if (points.size == 1) width / 2f else 24 * d + (width - 48 * d) * i / (points.size - 1)
        paint.textSize = 10 * d; paint.strokeWidth = 3 * d
        if (target > 0) {
            paint.color = Color.GRAY
            c.drawLine(0f, y(target), width.toFloat(), y(target), paint)
        }
        points.forEachIndexed { i, p ->
            paint.color = accent
            if (i > 0) c.drawLine(x(i - 1), y(points[i - 1].second), x(i), y(p.second), paint)
            c.drawCircle(x(i), y(p.second), 5 * d, paint)
            paint.color = ink
            c.drawText("%.1f".format(p.second), x(i), y(p.second) - 9 * d, paint)
            c.drawText(p.first, x(i), height - 6 * d, paint)
        }
    }
}

/** Recordatorio mensual para actualizar el peso. */
class Reminder : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel("peso", "Peso", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val en = context.getSharedPreferences("data", Context.MODE_PRIVATE).getString("lang", "es") == "en"
            manager.notify(1, Notification.Builder(context, "peso").setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("KcalRatio").setContentText(if (en) "Time to update your weight" else "Es hora de actualizar tu peso")
                .setContentIntent(open).setAutoCancel(true).build())
        }
        schedule(context)
    }

    companion object {
        fun schedule(context: Context) {
            val json = JSONObject(context.getSharedPreferences("data", Context.MODE_PRIVATE).getString("weights", "{}")!!)
            val last = json.keys().asSequence().maxOrNull() ?: return
            var date = LocalDate.parse(last).plusMonths(1)
            while (!date.atTime(10, 0).isAfter(java.time.LocalDateTime.now())) date = date.plusMonths(1)
            val time = date.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val pending = PendingIntent.getBroadcast(context, 0, Intent(context, Reminder::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC_WAKEUP, time, pending)
        }
    }
}
