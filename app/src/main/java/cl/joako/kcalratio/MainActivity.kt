package cl.joako.kcalratio

import android.Manifest
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.app.DatePickerDialog
import android.content.pm.ActivityInfo
import androidx.activity.OnBackPressedCallback
import java.util.Locale
import java.time.format.DateTimeFormatter
import androidx.core.graphics.ColorUtils
import android.animation.ValueAnimator
import android.animation.LayoutTransition
import android.animation.ObjectAnimator
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.text.TextWatcher
import android.text.Editable
import android.widget.*
import android.view.animation.DecelerateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import com.googlecode.tesseract.android.TessBaseAPI
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalTime
import kotlin.concurrent.thread

private val KEYS = listOf("kcal", "sugar", "fiber", "protein", "carbs", "fat")
private val NAMES = listOf("Calorías (kcal)", "Azúcares (g)", "Fibra (g)", "Proteínas (g)", "Carbohidratos (g)", "Grasas (g)")
private val OFF = listOf("energy-kcal_100g", "sugars_100g", "fiber_100g", "proteins_100g", "carbohydrates_100g", "fat_100g")
private val USDA = listOf(listOf("208", "958", "957"), listOf("269", "269.3"), listOf("291"), listOf("203"), listOf("205"), listOf("204"))

private val MEALS = listOf("Desayuno", "Almuerzo", "Cena", "Snacks")
private val GREEN = Color.rgb(30, 170, 90)
private val RED = Color.rgb(220, 55, 55)
private val YELLOW = Color.rgb(245, 180, 0)
private var BLUE = 0
private var INK = 0
private var TRACK = 0
private var CARD = 0

internal class Style(val name: String, val accent: String, val sky: List<String> = emptyList(), val glow: Boolean = false)
internal val STYLES = listOf(
    Style("Rojo", "#D93636"),
    Style("Naranja", "#E8710A"),
    Style("Amarillo", "#B88A00"),
    Style("Verde", "#1E9E5A"),
    Style("Turquesa", "#0A9396"),
    Style("Azul", "#0066EE"),
    Style("Índigo", "#4F46E5"),
    Style("Morado", "#7C4DFF"),
    Style("Rosa", "#D6336C"),
    Style("Café", "#8D6346"),
    Style("Grafito", "#5F6B7A"),
    Style("Lava", "#E8440C", listOf("#5C0A0A", "#D9330B", "#FFB000")),
    Style("Atardecer", "#F2664B", listOf("#4B2A7B", "#D9486E", "#FF9F45")),
    Style("Durazno", "#E8774D", listOf("#FF7E5F", "#FEB47B", "#FFE0B2")),
    Style("Dorado", "#C98A00", listOf("#7A4A00", "#E0A100", "#FFE58A")),
    Style("Menta", "#0E9F8E", listOf("#11998E", "#38EF7D", "#D4FC79")),
    Style("Bosque", "#2F8F4E", listOf("#0B3D20", "#2F8F4E", "#A8D08D")),
    Style("Aurora", "#12B886", listOf("#3B1E8F", "#0CA678", "#94F5A8")),
    Style("Océano", "#0097A7", listOf("#0B3C8C", "#0097A7", "#5EE7C8")),
    Style("Cielo", "#2B8FE0", listOf("#1E3C72", "#2B8FE0", "#B3E5FC")),
    Style("Galaxia", "#8B5CF6", listOf("#0F0C45", "#5B21B6", "#DB2777")),
    Style("Lavanda", "#7E67D8", listOf("#8EC5FC", "#B79CF0", "#F5C3E8")),
    Style("Neón", "#E0249A", listOf("#12002F", "#E0249A", "#00E5FF"), glow = true),
    Style("Chicle", "#E64BA0", listOf("#A044FF", "#FF6EC4", "#FFD1FF")),
    Style("Cereza", "#D6246E", listOf("#6D0F3F", "#E0407B", "#FFB3C7")),
    Style("Carbón", "#6B7280", listOf("#000000", "#434343", "#9CA3AF")))

private val OLD_STYLES = listOf("Azul", "Verde", "Morado", "Atardecer", "Océano", "Aurora", "Galaxia", "Lava", "Cereza", "Lavanda", "Menta", "Dorado", "Neón")

internal fun styleOf(prefs: android.content.SharedPreferences): Style {
    val name = prefs.getString("styleName", null) ?: OLD_STYLES.getOrElse(prefs.getInt("style", 0)) { "Azul" }
    return STYLES.firstOrNull { it.name == name } ?: STYLES.first { it.name == "Azul" }
}

private val EN = mapOf("Calendario" to "Calendar", "Hora" to "Time", "Mover" to "Move", "Eliminar" to "Delete", "Mover a" to "Move to", "🗑  Eliminar" to "🗑  Delete",
    "Historial" to "History", "🕘  Historial" to "🕘  History", "Todavía no hay historial" to "No history yet", "Copia de seguridad" to "Backup", "Exportar / Importar" to "Export / Import",
    "Para pasar tus datos a otro dispositivo: exporta y elige Google Drive; en el otro, importa ese archivo. No se sincroniza solo." to "To move your data to another device: export and pick Google Drive; import that file on the other one. It does not sync by itself.",
    "⬆  Exportar datos" to "⬆  Export data", "⬇  Importar datos" to "⬇  Import data", "Copia guardada" to "Backup saved", "No se pudo guardar" to "Could not save",
    "Archivo no válido" to "Invalid file", "Esto reemplaza los datos de este teléfono. ¿Continuar?" to "This replaces the data on this phone. Continue?", "Importar" to "Import", "Actualización disponible" to "Update available", "NOVEDADES" to "WHAT'S NEW", "⌕  Buscar" to "⌕  Search", "Claro / Oscuro" to "Light / Dark", "Nuevo" to "New", "Guardar alimento en Mis alimentos" to "Save to My foods",
    "Modificar cantidad" to "Edit amount", "GUARDAR CAMBIO" to "SAVE CHANGE", "Tú solo pones CALORÍAS y PROTEÍNA; el resto se calcula según tu objetivo:" to "You only enter CALORIES and PROTEIN; the rest is calculated for your goal:",
    "Rojo" to "Red", "Naranja" to "Orange", "Amarillo" to "Yellow", "Turquesa" to "Teal", "Índigo" to "Indigo", "Rosa" to "Pink", "Café" to "Brown", "Grafito" to "Graphite",
    "Durazno" to "Peach", "Bosque" to "Forest", "Cielo" to "Sky", "Chicle" to "Bubblegum", "Carbón" to "Charcoal", "Más tarde" to "Later", "★  Mis alimentos" to "★  My foods", "Mis alimentos" to "My foods", "Aún no has creado alimentos" to "No foods yet", "Mantén presionado para borrar" to "Long press to delete",
    "Mis datos" to "My data", "Agua" to "Water", "Nueva actualización" to "New update", "Actualizar" to "Update", "Buscar en USDA (alimentos generales)" to "Search USDA (generic foods)",
    "Se recomienda configurarla para buscar alimentos generales." to "Recommended to search generic foods.", "Obtener clave gratis: api.data.gov/signup ↗" to "Get a free key: api.data.gov/signup ↗", "Colaboradores" to "Contributors", "Donación voluntaria" to "Voluntary donation", "Ir a Ko-fi" to "Go to Ko-fi",
    "Quienes donen se mostrarán como colaboradores en GitHub y en la página Colaboradores de la app. Escribe en el mensaje de Ko-fi el nombre con el que quieres aparecer." to "Donors will be listed as supporters on GitHub and in the app's Contributors page. Write the name you want shown in your Ko-fi message.",
    "Acepto aparecer como colaborador de la app (opcional)" to "I agree to be listed as a supporter of the app (optional)",
    "Si quieres aparecer como colaborador, marca la casilla y ESCRIBE TU NOMBRE O TU USUARIO DE GITHUB en el mensaje de Ko-fi. Sin eso no podemos agregarte. Es opcional: también puedes donar de forma anónima." to "To be listed as a supporter, tick the box and WRITE YOUR NAME OR GITHUB USERNAME in your Ko-fi message. Without it we can't add you. Optional: you can also donate anonymously.",
    "Código" to "Code", "Apoyan el proyecto" to "Supporters", "Todavía no hay nadie" to "Nobody yet", "No se pudo abrir el enlace" to "Could not open the link", "Progreso" to "Progress", "Tu peso" to "Your weight", "Tu altura" to "Your height", "Peso objetivo" to "Target weight",
    "Definir" to "Cut", "Mantener" to "Maintain", "Volumen" to "Bulk", "Peso por mes" to "Weight by month", "Sin registros todavía" to "No records yet",
    "GUARDAR PROGRESO" to "SAVE PROGRESS", "CALCULAR MACROS (calorías + proteína)" to "CALCULATE MACROS (calories + protein)",
    "Escribe calorías y proteína" to "Enter calories and protein", "Demasiada proteína para esas calorías" to "Too much protein for those calories",
    "Sobre ti" to "About you", "Tu objetivo" to "Your goal", "Desliza para ajustar. Opcional." to "Swipe to adjust. Optional.", "Opcional." to "Optional.", "Colores sólidos" to "Solid colors", "Degradados" to "Gradients", "porción" to "serving", "1 porción =   " to "1 serving =   ", "Hoy" to "Today", "Ayer" to "Yesterday", "Ajustes" to "Settings", "Apariencia" to "Appearance", "Temas" to "Themes", "Clara" to "Light", "Oscura" to "Dark", "Idioma" to "Language", "Mis metas" to "My goals", "Clave USDA" to "USDA key", "Guardada" to "Saved", "Sin configurar" to "Not set", "Calorías" to "Calories", "Nutrientes" to "Nutrients", "Calorías (kcal)" to "Calories (kcal)", "Azúcares (g)" to "Sugars (g)", "Fibra (g)" to "Fiber (g)", "Proteínas (g)" to "Protein (g)", "Carbohidratos (g)" to "Carbs (g)", "Grasas (g)" to "Fat (g)", "Desayuno" to "Breakfast", "Almuerzo" to "Lunch", "Cena" to "Dinner", "Snacks" to "Snacks", "＋ AGREGAR ALIMENTO" to "＋ ADD FOOD", "consumidas" to "eaten", "restantes" to "left", "proteínas" to "protein", "carbs" to "carbs", "grasas" to "fat", "▥  Escanear código de barras" to "▥  Scan barcode", "◉  Fotografiar etiqueta" to "◉  Photograph label", "✎  Ingresar a mano" to "✎  Manual entry", "▥  Escanear" to "▥  Scan", "✎  Manual" to "✎  Manual", "Buscar alimento" to "Search food", "Buscar en Open Food Facts" to "Search Open Food Facts", "Buscar en USDA (en inglés)" to "Search USDA", "Los resultados aparecerán aquí" to "Results appear here", "Sin resultados" to "No results", "Alimento" to "Food", "Nombre del alimento" to "Food name", "Producto sin nombre" to "Unnamed product", "Alimento propio" to "Own food", "Sin categoría" to "No category", "Información nutricional   ⌄" to "Nutrition facts   ⌄", "Valores por 100 g/ml (editables)" to "Values per 100 g/ml (editable)", "Sin dato" to "No data", "Cantidad   " to "Amount   ", "Datos de la base externa; compáralos con el envase. — = sin dato" to "External database data; check the package. — = no data", "Clave gratis de api.data.gov" to "Free key from api.data.gov", "Pega tu clave" to "Paste your key", "GUARDAR CLAVE" to "SAVE KEY", "GUARDAR METAS" to "SAVE GOALS", "Clave guardada" to "Key saved", "Metas guardadas" to "Goals saved", "Falta la cantidad" to "Enter an amount", "La base no tiene sus calorías; ingrésalo a mano" to "No calories in database; add it manually", "Escribe un alimento" to "Type a food", "Guarda tu clave USDA en Ajustes" to "Save your USDA key in Settings", "Cargando…" to "Loading…", "Falta el permiso de cámara" to "Camera permission needed", "Bienvenido a KcalRatio" to "Welcome to KcalRatio", "Tu registro de comidas, libre y en tu teléfono." to "Your food log, open source and on your phone.", "Tus metas" to "Your goals", "Opcional. Puedes cambiarlas después." to "Optional. You can change them later.", "Opcional. Solo para buscar en USDA." to "Optional. Only for USDA search.", "Continuar" to "Continue", "Omitir" to "Skip", "Empezar" to "Start")

data class Food(val name: String, val values: List<Double?>, val editable: Boolean = true, val detail: String = "", val serving: Double? = null)

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("data", MODE_PRIVATE) }
    private lateinit var list: LinearLayout
    private var meal = "Snacks"
    private var screen = "home"
    private var calendarX: Int? = null
    private val selected = mutableSetOf<Int>()
    private lateinit var top: LinearLayout
    private var lastRing = 0f
    private var goingBack = false
    private val lastBars = IntArray(6)
    private lateinit var bar: LinearLayout
    private lateinit var footer: LinearLayout
    private var day: LocalDate = LocalDate.now()
    private var followToday = true
    private val dark get() = prefs.getBoolean("dark", false)
    private val style get() = styleOf(prefs)
    private val photo by lazy { File(cacheDir, "label.jpg") }
    private val photoUri: Uri by lazy { FileProvider.getUriForFile(this, "$packageName.files", photo) }

    private val scan = registerForActivityResult(ScanContract()) { r -> r.contents?.let(::byBarcode) }
    private val camera = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) readLabel() }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) camera.launch(photoUri) else toast("Falta el permiso de cámara")
    }

    override fun onCreate(state: Bundle?) {
        setTheme(if (dark) android.R.style.Theme_DeviceDefault_NoActionBar else android.R.style.Theme_DeviceDefault_Light_NoActionBar)
        BLUE = Color.parseColor(style.accent)
        INK = Color.parseColor(if (dark) "#ECEEF3" else "#1E222D")
        TRACK = Color.parseColor(if (dark) "#353A47" else "#E4E7EE")
        CARD = Color.parseColor(if (dark) "#1C1F28" else "#FFFFFF")
        super.onCreate(state)
        meal = state?.getString("meal") ?: "Snacks"
        state?.getString("day")?.let { day = LocalDate.parse(it); followToday = state?.getBoolean("follow") == true }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(14), dp(14), dp(14)) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; fitsSystemWindows = true; val base = Color.parseColor(if (dark) "#101218" else "#F2F3F7")
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, sky(style))
        }
        top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = rounded(CARD, 30); elevation = dp(10).toFloat(); visibility = View.GONE
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        root.addView(top, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(8) })
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        bar = LinearLayout(this).apply { background = rounded(CARD, 34); elevation = dp(10).toFloat() }
        fun quick() {
            meal = when (LocalTime.now().hour) { in 5..10 -> "Desayuno"; in 11..15 -> "Almuerzo"; in 19..23 -> "Cena"; else -> "Snacks" }
        }
        fun tab(t: String, action: () -> Unit) = bar.addView(
            centered(t, 16f, BLUE, true).apply { setPadding(0, dp(18), 0, dp(18)); setOnClickListener { action() } },
            LinearLayout.LayoutParams(0, -2, 1f))
        tab("▥  Escanear") { quick(); startScan() }
        tab("⌕  Buscar") { quick(); addScreen(meal, true) }
        tab("✎  Manual") { quick(); edit(Food("", List(6) { null })) }
        footer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = rounded(CARD, 30); elevation = dp(10).toFloat(); visibility = View.GONE
            setPadding(dp(16), dp(8), dp(16), dp(12))
        }
        root.addView(footer, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(16), dp(6), dp(16), dp(14)) })
        root.addView(bar, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(36), dp(6), dp(36), dp(14)) })
        setContentView(root)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (screen != "home") back() else if (selected.isNotEmpty()) { selected.clear(); render() } else finish() }
        })
        Reminder.schedule(this)
        render()
        if (state == null && prefs.getBoolean("introDone", false)) checkUpdate()
        if (state?.getString("screen") == "update") updateScreen()
        if (!prefs.getBoolean("introDone", false)) intro(prefs.getInt("introStep", 0))
        else when (state?.getString("screen")) {
            "goals" -> goalsScreen()
            "progress" -> progressScreen()
            "contributors" -> contributorsScreen()
            "settings" -> settings()
            "appearance" -> appearance()
            "language" -> languageScreen()
            "usda" -> usdaScreen()
        }
    }

    override fun onSaveInstanceState(out: Bundle) {
        out.putString("meal", meal)
        out.putString("screen", screen)
        out.putString("day", day.toString())
        out.putBoolean("follow", followToday)
        super.onSaveInstanceState(out)
    }

    private fun toast(t: String) = Toast.makeText(this, tr(t), Toast.LENGTH_LONG).show()
    private fun num(s: String) = s.trim().replace(',', '.').toDoubleOrNull()
    private fun log() = JSONArray(prefs.getString(day.toString(), "[]"))
    private fun save(a: JSONArray) = prefs.edit().putString(day.toString(), a.toString()).apply()
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun goal(k: String) = num(prefs.getString("goal_$k", "").orEmpty())?.takeIf { it > 0 }
    private fun fmt(v: Double) = "%.0f".format(v)

    private fun text(t: String, size: Float = 15f, color: Int = INK, bold: Boolean = false) = TextView(this).apply {
        text = tr(t); textSize = size; setTextColor(color); setPadding(0, dp(4), 0, dp(4))
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutTransition = LayoutTransition()
        setPadding(dp(16), dp(12), dp(16), dp(12))
        background = GradientDrawable().apply { setColor(CARD); cornerRadius = dp(14).toFloat()
            if (style.glow) setStroke(dp(2), BLUE)
        }
        list.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
    }

    private fun ring(progress: Float, center: String) = object : View(this) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var anim = 0f
        private val from = lastRing
        private val to = progress.coerceIn(0f, 1f).also { lastRing = it }
        init { if (style.glow) setLayerType(LAYER_TYPE_SOFTWARE, null) }
        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 700
                addUpdateListener { anim = it.animatedValue as Float; invalidate() }
                start()
            }
        }
        override fun onDraw(c: Canvas) {
            val r = minOf(width, height) / 2f - dp(8)
            val x = width / 2f
            val y = height / 2f
            paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(10).toFloat(); paint.color = TRACK
            c.drawCircle(x, y, r, paint)
            paint.color = if (progress > 1f) YELLOW else BLUE
            if (style.glow) paint.setShadowLayer(dp(7).toFloat(), 0f, 0f, paint.color)
            c.drawArc(x - r, y - r, x + r, y + r, -90f, 360f * (from + (to - from) * anim), false, paint)
            paint.clearShadowLayer()
            paint.style = Paint.Style.FILL; paint.textAlign = Paint.Align.CENTER
            paint.color = INK; paint.textSize = dp(24).toFloat(); paint.isFakeBoldText = true
            c.drawText(center, x, y + dp(4), paint)
            paint.color = Color.GRAY; paint.textSize = dp(11).toFloat(); paint.isFakeBoldText = false
            c.drawText(tr(if (goal("kcal") == null) "consumidas" else "restantes"), x, y + dp(22), paint)
        }
    }

    private fun startScan() = scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.PRODUCT_CODE_TYPES).setPrompt("Apunta al código (subir volumen = linterna)").setBeepEnabled(false).setOrientationLocked(false))

    private fun header() {
        val today = LocalDate.now()
        val title = when (day) {
            today -> "Hoy"
            today.minusDays(1) -> "Ayer"
            else -> day.format(DateTimeFormatter.ofPattern(if (english) "MMMM d" else "d 'de' MMMM", locale))
        }
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(centered("📅", 20f).apply {
            setPadding(0, 0, dp(10), 0); contentDescription = tr("Calendario")
            setOnClickListener {
                DatePickerDialog(this@MainActivity, { _, y, m, d ->
                    day = LocalDate.of(y, m + 1, d); followToday = day == LocalDate.now(); selected.clear(); render()
                }, day.year, day.monthValue - 1, day.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
            }
        })
        row.addView(text(title, 26f, INK, true), LinearLayout.LayoutParams(0, -2, 1f))
        if (pending() != null) row.addView(centered("⬇", 20f, Color.WHITE, true).apply {
            background = rounded(GREEN, 20); contentDescription = tr("Actualizar"); elevation = dp(4).toFloat()
            setOnClickListener { updateScreen() }
        }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(4) })
        row.addView(text("⚙", 28f, BLUE).apply {
            contentDescription = "Ajustes"; setPadding(dp(16), dp(4), dp(4), dp(4)); setOnClickListener { settings() }
        })
        list.addView(row)
    }

    /** Hoy queda al centro; los días futuros se ven en gris y no se pueden tocar. */
    private fun calendar() {
        val today = LocalDate.now()
        val first = day.withDayOfMonth(1).toEpochDay()
        val last = minOf(day.withDayOfMonth(day.lengthOfMonth()).toEpochDay(), today.toEpochDay() + 3)
        val row = LinearLayout(this)
        val side = 3 * ((resources.displayMetrics.widthPixels - dp(28)) / 7)
        row.setPadding(side, 0, side, 0)
        var todayCell: View? = null
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
        for (n in first..last) {
            val d = LocalDate.ofEpochDay(n)
            val active = d == day
            val future = d.isAfter(today)
            val mark = if (prefs.getString(d.toString(), "[]") != "[]") "•" else " "
            val week = d.format(DateTimeFormatter.ofPattern("EEE", locale))
            val cell = text("$week\n${d.dayOfMonth}\n$mark", 13f, if (active) Color.WHITE else if (future) Color.GRAY else INK, active).apply {
                gravity = Gravity.CENTER
                background = GradientDrawable().apply { setColor(if (active) BLUE else CARD); cornerRadius = dp(12).toFloat() }
                if (future) alpha = 0.45f
                else setOnClickListener {
                    val older = d.isBefore(day)
                    calendarX = scroll.scrollX; selected.clear(); day = d; followToday = d == LocalDate.now(); render()
                    enter(2, older)
                }
            }
            row.addView(cell, LinearLayout.LayoutParams((resources.displayMetrics.widthPixels - dp(28)) / 7 - dp(4), -2).apply { setMargins(dp(2), 0, dp(2), 0) })
            if (active) todayCell = cell
        }
        list.addView(scroll, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        val keep = calendarX
        calendarX = null
        scroll.post { todayCell?.let { scroll.scrollTo(keep ?: (it.left - (scroll.width - it.width) / 2), 0) } }
    }

    override fun onResume() {
        super.onResume()
        if (screen == "home" && followToday && day != LocalDate.now()) { day = LocalDate.now(); render() }
    }

    /** Transición igual a la bienvenida: cada bloque entra deslizándose, uno tras otro. */
    private fun enter(first: Int = 0, fromLeft: Boolean = goingBack) = list.post {
        for (i in first until list.childCount) list.getChildAt(i).apply {
            alpha = 0f
            translationX = if (fromLeft) -dp(60).toFloat() else dp(60).toFloat()
            animate().alpha(1f).translationX(0f).setStartDelay((i - first) * 70L).setDuration(380).setInterpolator(DecelerateInterpolator()).start()
        }
        goingBack = false
    }

    /** Las islas inferiores suben desde abajo. */
    private fun lift(v: View) {
        v.alpha = 0f
        v.translationY = dp(90).toFloat()
        v.animate().alpha(1f).translationY(0f).setStartDelay(120).setDuration(420).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun open(name: String, title: String) {
        enter()
        screen = name
        list.removeAllViews()
        footer.removeAllViews()
        footer.visibility = View.GONE
        bar.visibility = View.GONE
        selected.clear(); top.visibility = View.GONE
        (list.parent as ScrollView).scrollTo(0, 0)
        list.addView(text("←  " + tr(title), 22f, INK, true).apply { setPadding(0, dp(4), 0, dp(16)); setOnClickListener { back() } })
    }

    private fun back() {
        goingBack = true
        when (screen) {
            "edit", "mine", "history" -> addScreen(meal)
            "backup" -> settings()
            "progressEdit" -> progressScreen()
            "appearance", "language", "usda", "goals", "progress", "contributors" -> settings()
            "intro" -> { val n = prefs.getInt("introStep", 0); if (n == 0) finish() else intro(n - 1, false) }
            else -> render()
        }
    }

    private fun LinearLayout.action(t: String, run: () -> Unit) = addView(text(t, 16f, BLUE, true).apply {
        setPadding(0, dp(14), 0, dp(14)); setOnClickListener { run() }
    })

    private fun LinearLayout.input(hint: String, value: String = "", numeric: Boolean = false) = EditText(context).apply {
        this.hint = tr(hint)
        setText(value)
        setSingleLine()
        if (numeric) {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789.,")
        }
    }.also { addView(it) }

    private val english get() = prefs.getString("lang", "es") == "en"
    private fun tr(t: String) = if (english) EN[t] ?: t else t
    private val locale get() = Locale(if (english) "en" else "es")

    private fun sky(t: Style): IntArray {
        val base = Color.parseColor(if (dark) "#101218" else "#F2F3F7")
        if (t.sky.isEmpty()) return intArrayOf(base, base)
        return (t.sky.map { ColorUtils.blendARGB(base, Color.parseColor(it), if (dark) 0.5f else 0.38f) } + base).toIntArray()
    }

    private fun goalFields(box: LinearLayout): () -> Unit {
        val fields = NAMES.mapIndexed { i, n ->
            box.addView(text(n, 13f, Color.GRAY))
            box.input("Sin dato", prefs.getString("goal_${KEYS[i]}", "")!!, true)
        }
        box.addView(text("Tú solo pones CALORÍAS y PROTEÍNA; el resto se calcula según tu objetivo:", 14f, INK, true))
        box.addView(text(listOf("Definir", "Mantener", "Volumen")[aim], 14f, BLUE, true))
        box.action("CALCULAR MACROS (calorías + proteína)") { ratio(fields) }
        return {
            val e = prefs.edit(); KEYS.forEachIndexed { i, k -> e.putString("goal_$k", fields[i].text.toString()) }; e.apply()
        }
    }

    private val notify = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private val aim get() = prefs.getInt("aim", 1)

    private fun dial(box: LinearLayout, title: String, start: Float, min: Float, max: Float, step: Float, unit: String): Dial {
        box.addView(centered(title, 16f, INK, true))
        return Dial(this, start, min, max, step, unit, BLUE, INK).also { box.addView(it, LinearLayout.LayoutParams(-1, -2)) }
    }

    private fun weights() = JSONObject(prefs.getString("weights", "{}")!!)

    private fun saveWeight(kg: Float) {
        prefs.edit().putFloat("weight", kg).putString("weights", weights().put(LocalDate.now().toString(), kg.toDouble()).toString()).apply()
        Reminder.schedule(this)
        if (android.os.Build.VERSION.SDK_INT >= 33) notify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun bodyFields(): () -> Unit {
        var weight: Dial? = null
        var height: Dial? = null
        card().apply { weight = dial(this, "Tu peso", prefs.getFloat("weight", 70f), 30f, 250f, 0.5f, "kg") }
        card().apply { height = dial(this, "Tu altura", prefs.getFloat("height", 170f), 120f, 220f, 1f, "cm") }
        return { prefs.edit().putFloat("height", height!!.value).apply(); saveWeight(weight!!.value) }
    }

    private fun aimFields(withGoal: Boolean = true, withTarget: Boolean = true): () -> Unit {
        var chosen = aim
        val tiles = mutableListOf<LinearLayout>()
        fun paintTiles() = tiles.forEachIndexed { i, t ->
            t.background = rounded(CARD, 20).apply { if (i == chosen) setStroke(dp(3), BLUE) }
        }
        if (withGoal) {
            val row = LinearLayout(this)
            listOf("🔥" to "Definir", "⚖" to "Mantener", "💪" to "Volumen").forEachIndexed { i, (icon, title) ->
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(0, dp(14), 0, dp(14))
                    addView(centered(icon, 30f)); addView(centered(title, 15f, INK, true))
                    setOnClickListener { chosen = i; paintTiles() }
                }
                tiles.add(tile)
                row.addView(tile, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), dp(10)) })
            }
            list.addView(row)
            paintTiles()
        }
        var target: Dial? = null
        if (withTarget) card().apply { target = dial(this, "Peso objetivo", prefs.getFloat("target", prefs.getFloat("weight", 70f)), 30f, 250f, 0.5f, "kg") }
        return {
            val e = prefs.edit().putInt("aim", chosen)
            target?.let { e.putFloat("target", it.value) }
            e.apply()
        }
    }

    private fun chart(box: LinearLayout) {
        val data = weights()
        val months = data.keys().asSequence().sorted().associateBy { it.take(7) }.values.toList().takeLast(6)
        if (months.isEmpty()) box.addView(text("Sin registros todavía", 14f, Color.GRAY))
        else box.addView(Chart(this, months.map { it.substring(5, 7) + "/" + it.substring(2, 4) to data.getDouble(it).toFloat() },
            prefs.getFloat("target", 0f), BLUE, INK), LinearLayout.LayoutParams(-1, dp(180)))
    }

    private fun progressScreen() {
        open("progress", "Progreso")
        card().apply { addView(text("Peso por mes", 18f, INK, true)); chart(this) }
        card().apply {
            addView(text("Mis datos", 18f, INK, true))
            fun value(k: String, unit: String) = if (prefs.contains(k)) "%.1f %s".format(prefs.getFloat(k, 0f), unit) else "—"
            listOf("Tu altura" to value("height", "cm"), "Tu peso" to value("weight", "kg"), "Peso objetivo" to value("target", "kg"),
                "Tu objetivo" to tr(listOf("Definir", "Mantener", "Volumen")[aim])).forEachIndexed { i, (k, v) ->
                val line = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
                line.addView(text("${tr(k)}: $v", 16f), LinearLayout.LayoutParams(0, -2, 1f))
                line.addView(text("✏️", 20f).apply { setPadding(dp(16), dp(10), dp(4), dp(10)); setOnClickListener { progressEdit(i) } })
                addView(line)
            }
        }
    }

    private fun progressEdit(which: Int) {
        open("progressEdit", "Progreso")
        var dial: Dial? = null
        var store: () -> Unit = {}
        when (which) {
            0 -> card().apply { dial = dial(this, "Tu altura", prefs.getFloat("height", 170f), 120f, 220f, 1f, "cm") }
            1 -> card().apply { dial = dial(this, "Tu peso", prefs.getFloat("weight", 70f), 30f, 250f, 0.5f, "kg") }
            2 -> store = aimFields(withGoal = false)
            else -> store = aimFields(withTarget = false)
        }
        card().apply {
            action("GUARDAR PROGRESO") {
                when (which) {
                    0 -> prefs.edit().putFloat("height", dial!!.value).apply()
                    1 -> saveWeight(dial!!.value)
                    else -> store()
                }
                progressScreen()
            }
        }
    }

    private fun mine() = JSONArray(prefs.getString("myfoods", "[]"))

    /** Solo en el teléfono. Un alimento con el mismo nombre se reemplaza. */
    private fun saveMine(name: String, values: List<Double?>, serving: Double?) {
        val old = mine()
        val out = JSONArray()
        for (i in 0 until old.length()) if (old.getJSONObject(i).getString("name") != name) out.put(old.getJSONObject(i))
        val o = JSONObject().put("name", name).put("serving", serving ?: 0.0)
        KEYS.forEachIndexed { i, k -> values[i]?.let { o.put(k, it) } }
        prefs.edit().putString("myfoods", out.put(o).toString()).apply()
    }

    private fun mineScreen() {
        open("mine", "Mis alimentos")
        tabs(listOf("Nuevo", "Mis alimentos"), 1) { edit(Food("", List(6) { null })) }
        val foods = mine()
        if (foods.length() == 0) list.addView(text("Aún no has creado alimentos", 14f, Color.GRAY))
        for (i in 0 until foods.length()) {
            val o = foods.getJSONObject(i)
            card().apply {
                addView(text("🍳  " + o.getString("name"), 17f, INK, true))
                addView(text("Mantén presionado para borrar", 12f, Color.GRAY))
                setOnClickListener {
                    edit(Food(o.getString("name"), KEYS.map { k -> o.optDouble(k).takeUnless { it.isNaN() } }, true, "", o.optDouble("serving").takeIf { it > 0 }))
                }
                setOnLongClickListener {
                    foods.remove(i); prefs.edit().putString("myfoods", foods.toString()).apply(); mineScreen(); true
                }
            }
        }
    }

    /** Vaso dibujado: más ancho arriba, con agua cuando está lleno. */
    private fun glassView(full: Boolean) = object : View(this) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        private fun shape(top: Float, inset: Float): Path {
            val w = width.toFloat()
            val h = height.toFloat()
            val half = minOf(w * 0.42f, h * 0.36f)
            val bottom = h - dp(3)
            fun side(y: Float) = half * (1f - 0.28f * (y - dp(3)) / (bottom - dp(3))) - inset
            return Path().apply {
                moveTo(w / 2 - side(top), top)
                lineTo(w / 2 + side(top), top)
                lineTo(w / 2 + side(bottom), bottom - inset)
                lineTo(w / 2 - side(bottom), bottom - inset)
                close()
            }
        }

        override fun onDraw(c: Canvas) {
            if (full) {
                paint.style = Paint.Style.FILL; paint.color = BLUE
                c.drawPath(shape(height * 0.24f, dp(3).toFloat()), paint)
            }
            paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(2).toFloat()
            paint.strokeJoin = Paint.Join.ROUND; paint.color = if (full) INK else Color.GRAY
            c.drawPath(shape(dp(3).toFloat(), 0f), paint)
        }
    }

    /** Cambia la cantidad y ajusta los nutrientes en proporción. */
    private fun amountScreen(index: Int) {
        val items = log()
        val o = items.getJSONObject(index)
        val byPortion = o.has("portions")
        val old = o.getDouble(if (byPortion) "portions" else "grams")
        open("amount", "Modificar cantidad")
        card().apply {
            addView(text(o.getString("name"), 18f, INK, true))
            addView(text(if (byPortion) "porción" else o.optString("unit", "g"), 14f, Color.GRAY))
            val field = input("Cantidad", old.toString(), true)
            action("GUARDAR CAMBIO") {
                val new = num(field.text.toString())
                if (new == null || new <= 0) toast("Falta la cantidad")
                else {
                    val factor = new / old
                    (KEYS + "grams").forEach { k -> o.put(k, o.optDouble(k, 0.0) * factor) }
                    if (byPortion) o.put("portions", new)
                    save(items); render()
                }
            }
        }
    }

    private fun toggle(i: Int) {
        if (!selected.remove(i)) selected.add(i)
        render()
    }

    private fun changeItems(indexes: Set<Int>, meal: String?) {
        val items = log()
        val out = JSONArray()
        for (i in 0 until items.length()) {
            val o = items.getJSONObject(i)
            if (i !in indexes) out.put(o) else if (meal != null) out.put(o.put("meal", meal))
        }
        save(out); selected.clear(); render()
    }

    private fun mealChips(box: LinearLayout, skip: String?, pick: (String) -> Unit) {
        val row = LinearLayout(this)
        MEALS.filter { it != skip }.forEach { m ->
            row.addView(centered(m, 13f, BLUE, true).apply {
                setPadding(0, dp(12), 0, dp(12)); background = rounded(TRACK, 20); setOnClickListener { pick(m) }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), dp(6), dp(3), 0) })
        }
        box.addView(row)
    }

    /** Isla flotante superior para la selección múltiple. */
    private fun selectionBar(moving: Boolean = false) {
        top.removeAllViews()
        top.visibility = if (selected.isEmpty()) View.GONE else View.VISIBLE
        if (selected.isEmpty()) return
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
        fun button(t: String, run: () -> Unit) = row.addView(text(t, 15f, BLUE, true).apply {
            setPadding(dp(14), dp(6), dp(14), dp(6)); setOnClickListener { run() }
        })
        button("✕ ${selected.size}") { selected.clear(); render() }
        button(tr("Mover")) { selectionBar(true) }
        button("🗑 " + tr("Eliminar")) { changeItems(selected.toSet(), null) }
        top.addView(row)
        if (moving) mealChips(top, null) { changeItems(selected.toSet(), it) }
    }

    private fun detailScreen(i: Int) {
        val o = log().getJSONObject(i)
        open("detail", "Alimento")
        card().apply {
            addView(centered(o.getString("name"), 20f, INK, true))
            addView(centered("${o.getDouble("grams")} ${o.optString("unit", "g")} ${if (o.has("time")) "· " + o.getString("time") else ""}", 14f, Color.GRAY))
            KEYS.forEachIndexed { k, key -> addView(text("${tr(NAMES[k])}: ${"%.1f".format(o.optDouble(key, 0.0))}", 16f)) }
        }
        card().apply {
            addView(text("Mover a", 16f, INK, true))
            mealChips(this, o.optString("meal", "Snacks")) { changeItems(setOf(i), it) }
        }
        card().apply { action("🗑  Eliminar") { changeItems(setOf(i), null) } }
    }

    // 6 historial
    private fun history() = JSONArray(prefs.getString("history", "[]"))

    private fun remember(name: String, values: List<Double?>, serving: Double?, editable: Boolean, detail: String) {
        val old = history()
        val o = JSONObject().put("name", name).put("serving", serving ?: 0.0).put("editable", editable).put("detail", detail)
        KEYS.forEachIndexed { i, k -> values[i]?.let { o.put(k, it) } }
        val out = JSONArray().put(o)
        for (i in 0 until old.length()) if (out.length() < 50 && old.getJSONObject(i).getString("name") != name) out.put(old.getJSONObject(i))
        prefs.edit().putString("history", out.toString()).apply()
    }

    private fun historyScreen() {
        open("history", "Historial")
        val foods = history()
        if (foods.length() == 0) list.addView(text("Todavía no hay historial", 14f, Color.GRAY))
        else card().apply {
            for (i in 0 until foods.length()) {
                val o = foods.getJSONObject(i)
                action(o.getString("name")) {
                    edit(Food(o.getString("name"), KEYS.map { k -> o.optDouble(k).takeUnless { it.isNaN() } }, o.optBoolean("editable"),
                        o.optString("detail"), o.optDouble("serving").takeIf { it > 0 }))
                }
            }
        }
    }

    // 3 y 4 copia de seguridad (Drive aparece en el selector del teléfono)
    private val exporter = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            val data = JSONObject()
            prefs.all.filterKeys { it != "key" && it != "release" }.forEach { (k, v) ->
                val type = when (v) { is Boolean -> "b"; is Int -> "i"; is Float -> "f"; is Long -> "l"; else -> "s" }
                data.put(k, JSONObject().put("t", type).put("v", v.toString()))
            }
            contentResolver.openOutputStream(uri, "wt")!!.use { it.write(JSONObject().put("app", "KcalRatio").put("data", data).toString().toByteArray()) }
        }.fold({ toast("Copia guardada") }, { toast("No se pudo guardar") })
    }

    private val importer = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val json = JSONObject(contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() })
            require(json.getString("app") == "KcalRatio")
            json.getJSONObject("data")
        }.fold({ confirmImport(it) }, { toast("Archivo no válido") })
    }

    private fun confirmImport(data: JSONObject) {
        AlertDialog.Builder(this).setMessage(tr("Esto reemplaza los datos de este teléfono. ¿Continuar?"))
            .setPositiveButton(tr("Importar")) { _, _ ->
                runCatching {
                    val key = prefs.getString("key", "")!!
                    val e = prefs.edit().clear()
                    data.keys().forEach { k ->
                        val o = data.getJSONObject(k)
                        val v = o.getString("v")
                        when (o.getString("t")) {
                            "b" -> e.putBoolean(k, v.toBoolean()); "i" -> e.putInt(k, v.toInt()); "f" -> e.putFloat(k, v.toFloat())
                            "l" -> e.putLong(k, v.toLong()); else -> e.putString(k, v)
                        }
                    }
                    e.putString("key", key).apply()
                }.fold({ recreate() }, { toast("Archivo no válido") })
            }.setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun backupScreen() {
        open("backup", "Copia de seguridad")
        card().apply {
            addView(text("Para pasar tus datos a otro dispositivo: exporta y elige Google Drive; en el otro, importa ese archivo. No se sincroniza solo.", 14f))
            action("⬆  Exportar datos") { exporter.launch("KcalRatio-backup.json") }
            action("⬇  Importar datos") { importer.launch(arrayOf("*/*")) }
        }
    }

    private fun waterCard() = card().apply {
        val key = "water_$day"
        val count = prefs.getInt(key, 0)
        addView(text("${tr("Agua")}: ${count * 200} / 2000 ml", 17f, INK, true))
        for (line in 0..1) {
            val row = LinearLayout(context)
            for (i in line * 5 until line * 5 + 5) {
                val glass = glassView(i < count).apply {
                    contentDescription = "200 ml"
                    setOnClickListener { prefs.edit().putInt(key, if (count == i + 1) i else i + 1).apply(); render() }
                }
                row.addView(glass, LinearLayout.LayoutParams(0, dp(58), 1f).apply { setMargins(dp(3), dp(6), dp(3), 0) })
            }
            addView(row)
        }
    }

    private val words = ("arroz=rice,pollo=chicken,pechuga=breast,carne=beef,vacuno=beef,cerdo=pork,pavo=turkey,pescado=fish,atún=tuna,salmón=salmon,huevo=egg,huevos=egg," +
        "leche=milk,queso=cheese,yogurt=yogurt,mantequilla=butter,pan=bread,avena=oats,fideos=pasta,tallarines=spaghetti,papa=potato,papas=potato,camote=sweet potato," +
        "tomate=tomato,lechuga=lettuce,zanahoria=carrot,cebolla=onion,palta=avocado,brócoli=broccoli,espinaca=spinach,zapallo=squash,choclo=corn,pepino=cucumber," +
        "manzana=apple,plátano=banana,naranja=orange,frutilla=strawberry,uva=grape,pera=pear,durazno=peach,sandía=watermelon,piña=pineapple,arándano=blueberry," +
        "porotos=beans,lentejas=lentils,garbanzos=chickpeas,maní=peanut,nuez=walnut,almendra=almond,aceite=oil,azúcar=sugar,miel=honey,harina=flour," +
        "cocido=cooked,crudo=raw,frito=fried,asado=roasted,entero=whole,descremada=skim,integral=whole wheat,blanco=white,molida=ground")
        .split(",").associate { plain(it.substringBefore("=")) to it.substringAfter("=") }

    private fun plain(t: String) = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "")

    private fun toEnglish(q: String) = plain(q).split(" ").filter { it !in listOf("de", "con", "sin", "la", "el") }.joinToString(" ") { words[it] ?: it }

    private fun installed() = packageManager.getPackageInfo(packageName, 0).versionName ?: "0"

    private fun newer(version: String): Boolean {
        fun number(v: String) = v.split(".").take(3).plus(listOf("0", "0")).take(3)
            .fold(0L) { total, part -> total * 1000 + (part.toLongOrNull() ?: 0L) }
        return number(version) > number(installed())
    }

    /** Última versión conocida, solo si es más nueva que la instalada. */
    private fun pending(): JSONObject? = prefs.getString("release", null)?.let { JSONObject(it) }
        ?.takeIf { newer(it.getString("tag_name").removePrefix("v")) }

    private val spanish by lazy {
        words.entries.associate { (es, en) -> en to es } + ("raw=crudo,cooked=cocido,fried=frito,roasted=asado,boiled=hervido,baked=horneado,grilled=a la parrilla,stewed=guisado,canned=en lata," +
            "frozen=congelado,fresh=fresco,dried=seco,drained=escurrido,with=con,without=sin,and=y,or=o,in=en,salt=sal,added=añadido,meat=carne,only=solo,skin=piel,bone=hueso," +
            "boneless=deshuesado,skinless=sin piel,fat=grasa,lean=magro,lowfat=bajo en grasa,whole=entero,white=blanco,brown=integral,red=rojo,green=verde,yellow=amarillo," +
            "sweet=dulce,juice=jugo,sauce=salsa,soup=sopa,water=agua,broilers=pollo de engorda,fryers=para freír,leg=pierna,thigh=muslo,wing=ala,loin=lomo,steak=bistec," +
            "cheddar=cheddar,greek=griego,plain=natural,flavor=sabor,vanilla=vainilla,chocolate=chocolate,mature=maduro,seeds=semillas,peeled=pelado,unsalted=sin sal")
            .split(",").associate { it.substringBefore("=") to it.substringAfter("=") }
    }

    private fun toSpanish(name: String) = Regex("[A-Za-z]+").replace(name) { m ->
        val w = m.value.lowercase()
        spanish[w] ?: spanish[w.removeSuffix("s")] ?: spanish[w.removeSuffix("es")] ?: m.value
    }.replaceFirstChar { it.uppercase() }

    private fun checkUpdate() = thread {
        runCatching {
            val r = get("https://api.github.com/repos/itss-null/Kcalratio/releases/latest")
            prefs.edit().putString("release", r.toString()).apply()
            runOnUiThread {
                if (!isFinishing && !isDestroyed && screen == "home") {
                    if (pending() == null) render() else updateScreen()
                }
            }
        }
    }

    /** Descarga la APK y abre el instalador; Android pide confirmación. */
    private fun install(url: String) {
        if (!url.endsWith(".apk")) return openLink(url)
        background({
            val file = File(cacheDir, "update.apk")
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 15000; c.readTimeout = 60000
            try {
                if (c.responseCode != 200) error("Servidor respondió ${c.responseCode}")
                c.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
            } finally { c.disconnect() }
            file
        }) { file ->
            val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
            runCatching {
                startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }.onFailure { openLink(url) }
        }
    }

    private fun updateScreen() {
        val r = pending() ?: return render()
        val version = r.getString("tag_name").removePrefix("v")
        val page = r.getString("html_url")
        val asset = r.optJSONArray("assets")?.optJSONObject(0)
        val apk = asset?.optString("browser_download_url") ?: page
        val body = r.optString("body").replace("\r", "")
        val notes = body.substringAfter(if (english) "## en" else "## es", body).substringBefore("\n## ").trim()
            .lines().joinToString("\n\n") { if (it.startsWith("- ")) "•  " + it.drop(2) else it }

        open("update", "Actualización disponible")
        card().apply {
            background = rounded(ColorUtils.blendARGB(CARD, BLUE, 0.25f), 24)
            addView(text(if (english) "Version $version is available" else "La versión $version está disponible", 20f, INK, true))
            addView(text(if (english) "You have ${installed()}. Install on top: your data is kept." else "Tienes ${installed()}. Instala encima: tus datos se conservan.", 15f))
            val size = (asset?.optLong("size") ?: 0L) / 1048576.0
            addView(text("KcalRatio.apk · %.1f MB · GitHub ↗".format(size), 13f, Color.GRAY).apply { setOnClickListener { openLink(page) } })
        }
        list.addView(text("NOVEDADES", 13f, Color.GRAY, true))
        card().apply {
            addView(text("KcalRatio $version", 17f, INK, true))
            addView(text(notes, 15f))
        }

        footer.visibility = View.VISIBLE
        lift(footer)
        val row = LinearLayout(this)
        fun button(label: String, color: Int, textColor: Int, run: () -> Unit) = row.addView(
            centered(label, 16f, textColor, true).apply {
                setPadding(0, dp(15), 0, dp(15)); background = rounded(color, 24); setOnClickListener { run() }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), dp(4), dp(4), 0) })
        button("Más tarde", TRACK, INK) { back() }
        button("Actualizar", GREEN, Color.WHITE) { install(apk) }
        footer.addView(row)
    }

    /** Reparte las calorías restantes según el objetivo, a partir de calorías y proteína. */
    private fun ratio(fields: List<EditText>) {
        val kcal = num(fields[0].text.toString())
        val protein = num(fields[3].text.toString())
        if (kcal == null || protein == null) return toast("Escribe calorías y proteína")
        val fat = kcal * listOf(0.25, 0.30, 0.22)[aim] / 9
        val carbs = (kcal - protein * 4 - fat * 9) / 4
        if (carbs < 0) return toast("Demasiada proteína para esas calorías")
        fields[1].setText(fmt(kcal * 0.10 / 4))
        fields[2].setText(fmt(kcal * 14 / 1000))
        fields[4].setText(fmt(carbs))
        fields[5].setText(fmt(fat))
    }

    private fun goalsScreen() {
        open("goals", "Mis metas")
        card().apply {
            val store = goalFields(this)
            action("GUARDAR METAS") { store(); toast("Metas guardadas") }
        }
    }

    private fun options(title: String, names: List<String>, current: Int, pick: (Int) -> Unit) = card().apply {
        addView(text(title, 18f, INK, true))
        val row = LinearLayout(context)
        names.forEachIndexed { i, n ->
            val chip = centered(n, 15f, if (i == current) Color.WHITE else INK, true).apply {
                setPadding(0, dp(12), 0, dp(12)); background = rounded(if (i == current) BLUE else TRACK, 24)
                setOnClickListener { pick(i); recreate() }
            }
            row.addView(chip, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), dp(8), dp(4), dp(4)) })
        }
        addView(row)
    }

    private fun appearanceOptions() = options("Apariencia", listOf("Clara", "Oscura"), if (dark) 1 else 0) { prefs.edit().putBoolean("dark", it == 1).apply() }
    private fun languageOptions() = options("Idioma", listOf("Español", "English"), if (english) 1 else 0) { prefs.edit().putString("lang", if (it == 1) "en" else "es").apply() }

    private fun themeStrip() = card().apply {
        addView(text("Temas", 18f, INK, true))
        listOf("Colores sólidos" to true, "Degradados" to false).forEach { (title, solid) ->
        addView(text(title, 13f, Color.GRAY))
        val row = LinearLayout(context)
        STYLES.forEachIndexed { i, t ->
            if (t.sky.isEmpty() != solid) return@forEachIndexed
            val dot = centered(if (t == style) "✓" else "", 20f, Color.WHITE, true).apply {
                val colors = if (t.sky.isEmpty()) listOf(t.accent, t.accent) else t.sky
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors.map { Color.parseColor(it) }.toIntArray()).apply {
                    shape = GradientDrawable.OVAL
                    if (t == style) setStroke(dp(3), INK)
                }
                contentDescription = t.name
                setOnClickListener { prefs.edit().putString("styleName", t.name).apply(); recreate() }
            }
            row.addView(dot, LinearLayout.LayoutParams(dp(52), dp(52)).apply { setMargins(dp(4), dp(8), dp(4), dp(4)) })
        }
        addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = true; isScrollbarFadingEnabled = false; scrollBarSize = dp(4)
            row.setPadding(0, 0, 0, dp(18)); addView(row)
        })
        }
    }

    /** Bienvenida de 3 páginas que se muestra la primera vez. */
    private fun intro(step: Int, forward: Boolean = true) {
        screen = "intro"
        prefs.edit().putInt("introStep", step).apply()
        list.removeAllViews(); footer.removeAllViews()
        bar.visibility = View.GONE; footer.visibility = View.VISIBLE
        lift(footer)
        (list.parent as ScrollView).scrollTo(0, 0)
        var store: () -> Unit = {}
        val compact = step == 2
        list.addView(centered(listOf("🥑", "📏", "🎯", "🍽", "🔑")[step], if (compact) 34f else 64f))
        list.addView(centered(listOf("Bienvenido a KcalRatio", "Sobre ti", "Tu objetivo", "Tus metas", "Clave USDA")[step], if (compact) 22f else 28f, INK, true))
        list.addView(centered(listOf("Tu registro de comidas, libre y en tu teléfono.", "Desliza para ajustar. Opcional.", "Opcional.", "Opcional. Puedes cambiarlas después.", "Opcional. Solo para buscar en USDA.")[step], 15f, Color.GRAY).apply { setPadding(0, 0, 0, dp(if (compact) 6 else 20)) })
        when (step) {
            0 -> { appearanceOptions(); themeStrip(); languageOptions() }
            1 -> store = bodyFields()
            2 -> store = aimFields()
            3 -> card().apply { store = goalFields(this) }
            else -> card().apply {
                addView(text("Clave gratis de api.data.gov", 13f, Color.GRAY))
                val key = input("Pega tu clave", prefs.getString("key", "")!!)
                store = { prefs.edit().putString("key", key.text.toString().trim()).apply() }
                addView(text("Se recomienda configurarla para buscar alimentos generales.", 14f, INK, true))
                action("Obtener clave gratis: api.data.gov/signup ↗") { openLink("https://api.data.gov/signup") }
            }
        }
        for (i in 0 until list.childCount) list.getChildAt(i).apply {
            alpha = 0f
            translationX = if (forward) dp(60).toFloat() else -dp(60).toFloat()
            animate().alpha(1f).translationX(0f).setStartDelay(i * 70L).setDuration(380).setInterpolator(DecelerateInterpolator()).start()
        }
        fun next() {
            if (step < 4) intro(step + 1) else { prefs.edit().putBoolean("introDone", true).apply(); render() }
        }
        footer.addView(centered((0..4).joinToString("  ") { if (it == step) "●" else "○" }, 12f, BLUE))
        footer.addView(centered(if (step == 4) "Empezar" else "Continuar", 17f, Color.WHITE, true).apply {
            setPadding(0, dp(15), 0, dp(15)); background = rounded(BLUE, 28); setOnClickListener { store(); next() }
        })
        if (step > 0) footer.addView(centered("Omitir", 15f, Color.GRAY).apply { setPadding(0, dp(12), 0, dp(4)); setOnClickListener { next() } })
    }

    private fun settings() {
        open("settings", "Ajustes")
        card().apply {
            addView(text(tr("Progreso") + "   ›", 18f, INK, true))
            chart(this)
            setOnClickListener { progressScreen() }
        }
        entry("Mis metas", "") { goalsScreen() }
        entry("Apariencia", if (dark) "Oscura" else "Clara") { appearance() }
        entry("Idioma", if (english) "English" else "Español") { languageScreen() }
        entry("Clave USDA", if (prefs.getString("key", "").isNullOrBlank()) "Sin configurar" else "Guardada") { usdaScreen() }
        entry("Colaboradores", "") { contributorsScreen() }
        entry("Copia de seguridad", "Exportar / Importar") { backupScreen() }
        socialRow()
    }

    private fun openLink(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure { toast("No se pudo abrir el enlace") }
    }

    /** Los logos se leen de res/drawable por nombre. */
    private fun socialRow() {
        val row = LinearLayout(this)
        fun icon(file: String, label: String, run: () -> Unit) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setPadding(0, dp(12), 0, dp(10)); background = rounded(CARD, 24)
                contentDescription = label
                setOnClickListener { run() }
            }
            val id = resources.getIdentifier(file, "drawable", packageName)
            if (id != 0) box.addView(ImageView(this).apply { setImageResource(id) }, LinearLayout.LayoutParams(dp(36), dp(36)))
            box.addView(centered(label, 12f, Color.GRAY))
            row.addView(box, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(5), 0, dp(5), 0) })
        }
        icon("logo_discord", "Discord") { openLink("https://discord.gg/nZuGxB5RPJ") }
        icon("logo_kofi", "Ko-fi") { donate() }
        icon("logo_github", "GitHub") { openLink("https://github.com/itss-null/Kcalratio") }
        list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    private fun donate() {
        val accept = CheckBox(this).apply { text = tr("Acepto aparecer como colaborador de la app (opcional)") }
        val box = LinearLayout(this).apply { setPadding(dp(20), 0, dp(20), 0); addView(accept) }
        AlertDialog.Builder(this).setTitle(tr("Donación voluntaria"))
            .setMessage(tr("Si quieres aparecer como colaborador, marca la casilla y ESCRIBE TU NOMBRE O TU USUARIO DE GITHUB en el mensaje de Ko-fi. Sin eso no podemos agregarte. Es opcional: también puedes donar de forma anónima."))
            .setView(box)
            .setPositiveButton(tr("Continuar")) { _, _ -> openLink("https://ko-fi.com/eljuako") }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    /** Lee GitHub cada vez que se abre; sin internet muestra la última lista guardada. */
    private fun contributorsScreen() {
        open("contributors", "Colaboradores")
        val box = card()
        fun show(data: JSONObject) {
            box.removeAllViews()
            listOf("code" to "Código", "donors" to "Apoyan el proyecto").forEach { (key, title) ->
                box.addView(text(title, 18f, INK, true))
                val names = data.optJSONArray(key) ?: JSONArray()
                if (names.length() == 0) box.addView(text("Todavía no hay nadie", 14f, Color.GRAY))
                for (i in 0 until names.length()) box.addView(text(names.getString(i), 16f))
            }
        }
        show(JSONObject(prefs.getString("people", "{}")!!))
        background({
            val users = JSONArray(download("https://api.github.com/repos/itss-null/Kcalratio/contributors?per_page=100"))
            val code = (0 until users.length()).map { users.getJSONObject(it) }.filter { it.optString("type") != "Bot" }.map { it.getString("login") }
            val donors = download("https://raw.githubusercontent.com/itss-null/Kcalratio/main/COLABORADORES.md")
                .lines().filter { it.startsWith("- ") }.map { it.drop(2).trim() }
            JSONObject().put("code", JSONArray(code)).put("donors", JSONArray(donors))
        }) { data ->
            prefs.edit().putString("people", data.toString()).apply()
            if (box.isAttachedToWindow) show(data)
        }
    }

    private fun entry(title: String, detail: String, go: () -> Unit) = card().apply {
        addView(text(tr(title) + "   ›", 18f, INK, true))
        addView(text(detail, 13f, Color.GRAY))
        setOnClickListener { go() }
    }

    private fun tabs(names: List<String>, current: Int, pick: (Int) -> Unit) {
        val row = LinearLayout(this)
        names.forEachIndexed { i, n ->
            row.addView(centered(n, 15f, if (i == current) Color.WHITE else INK, true).apply {
                setPadding(0, dp(12), 0, dp(12)); background = rounded(if (i == current) BLUE else CARD, 24)
                setOnClickListener { if (i != current) pick(i) }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), dp(12)) })
        }
        list.addView(row)
    }

    private fun appearance() {
        open("appearance", "Apariencia")
        val tab = prefs.getInt("appTab", 0)
        tabs(listOf("Claro / Oscuro", "Temas"), tab) { prefs.edit().putInt("appTab", it).apply(); appearance() }
        if (tab == 0) appearanceOptions() else themes()
    }

    private fun languageScreen() {
        open("language", "Idioma")
        languageOptions()
    }

    private fun themes() {
        listOf("Colores sólidos" to true, "Degradados" to false).forEach { (title, solid) ->
            list.addView(text(title, 18f, INK, true))
            STYLES.forEachIndexed { i, t -> if (t.sky.isEmpty() == solid) preview(i, t) }
        }
    }

    /** Miniatura con el fondo, la tarjeta, el brillo y el color de cada tema. */
    private fun preview(index: Int, t: Style) {
        val accent = Color.parseColor(t.accent)
        val base = Color.parseColor(if (dark) "#101218" else "#F2F3F7")
                val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(14))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, sky(t)).apply {
                cornerRadius = dp(16).toFloat()
                setStroke(dp(if (t == style) 3 else 1), if (t == style) accent else TRACK)
            }
            setOnClickListener { prefs.edit().putString("styleName", t.name).apply(); recreate() }
        }
        box.addView(text((if (t == style) "✓  " else "") + tr(t.name), 16f, INK, true))
        val mini = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(CARD); cornerRadius = dp(12).toFloat()
                if (t.glow) setStroke(dp(2), accent)
            }
        }
        mini.addView(text("Calorías", 13f, INK, true))
        mini.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progress = 65
            progressTintList = ColorStateList.valueOf(accent)
        })
        mini.addView(text("＋ AGREGAR ALIMENTO", 12f, accent, true))
        box.addView(mini)
        list.addView(box, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
    }

    private fun usdaScreen() {
        open("usda", "Clave USDA")
        card().apply {
            addView(text("Clave gratis de api.data.gov", 13f, Color.GRAY))
            val key = input("Pega tu clave", prefs.getString("key", "")!!)
            action("GUARDAR CLAVE") { prefs.edit().putString("key", key.text.toString().trim()).apply(); toast("Clave guardada") }
        }
    }

    private fun addScreen(target: String, onlySearch: Boolean = false) {
        meal = target
        open("add", tr(target))
        if (!onlySearch) card().apply {
            action("▥  Escanear código de barras") { startScan() }
            action("◉  Fotografiar etiqueta") { permission.launch(Manifest.permission.CAMERA) }
            action("✎  Ingresar a mano") { edit(Food("", List(6) { null })) }
            action("🕘  Historial") { historyScreen() }
        }
        var query: EditText? = null
        var results: LinearLayout? = null
        card().apply {
            query = input("Buscar alimento")
            action("Buscar en Open Food Facts") { search(false, query!!.text.toString(), results!!) }
            action("Buscar en USDA (alimentos generales)") { search(true, query!!.text.toString(), results!!) }
        }
        results = card()
        results!!.addView(text("Los resultados aparecerán aquí", 13f, Color.GRAY))
    }

    private fun search(usda: Boolean, query: String, results: LinearLayout) {
        val key = prefs.getString("key", "")!!
        if (query.isBlank()) return toast("Escribe un alimento")
        if (usda && key.isBlank()) return toast("Guarda tu clave USDA en Ajustes")
        val q = URLEncoder.encode(if (usda) toEnglish(query.trim()) else query.trim(), "UTF-8")
        background({
            val a = if (usda) get("https://api.nal.usda.gov/fdc/v1/foods/search?api_key=${URLEncoder.encode(key, "UTF-8")}&query=$q&pageSize=20&dataType=Foundation,SR%20Legacy").getJSONArray("foods")
            else get("https://world.openfoodfacts.org/cgi/search.pl?search_terms=$q&search_simple=1&action=process&json=1&page_size=20").getJSONArray("products")
            (0 until a.length()).map { a.getJSONObject(it) }.map { if (usda) usdaFood(it) else offFood(it) }.filter { it.name.isNotBlank() }
        }) { foods ->
            if (results.isAttachedToWindow) {
                results.removeAllViews()
                if (foods.isEmpty()) results.addView(text("Sin resultados", 14f))
                foods.forEach { f -> results.action(if (f.detail.isBlank()) f.name else "${f.name}\n${f.detail}") { edit(f) } }
            }
        }
    }

    private fun EditText.onChange(run: () -> Unit) = addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun afterTextChanged(t: Editable?) = run()
    })

    private fun rounded(color: Int, radius: Int = 16) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun centered(t: String, size: Float, color: Int = INK, bold: Boolean = false) =
        text(t, size, color, bold).apply { gravity = Gravity.CENTER }

    /** Datos de bases externas: solo lectura. Alimentos propios (a mano o foto): editables. */
    private fun edit(f: Food) {
        open("edit", "Alimento")
        if (f.editable) tabs(listOf("Nuevo", "Mis alimentos"), 0) { mineScreen() }
        var unit = "g"
        var name: EditText? = null
        card().apply {
            background = rounded(ColorUtils.blendARGB(CARD, BLUE, 0.2f))
            addView(centered(if (f.editable) "🍳" else "🍽", 48f))
            if (f.editable) name = input("Nombre del alimento", f.name)
            else addView(centered(f.name.ifBlank { "Producto sin nombre" }, 22f, INK, true))
            addView(centered(f.detail.ifBlank { if (f.editable) "Alimento propio" else "Sin categoría" }, 15f, Color.GRAY))
        }
        val caption = centered("", 14f, Color.GRAY).also { list.addView(it) }
        val boxes = LinearLayout(this)
        val tiles = listOf("kcal", "proteínas", "carbs", "grasas").map { label ->
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(CARD); setPadding(0, dp(10), 0, dp(10)) }
            val value = centered("", 18f, INK, true)
            box.addView(value)
            box.addView(centered(label, 12f, Color.GRAY))
            boxes.addView(box, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), dp(6), dp(3), dp(12)) })
            value
        }
        list.addView(boxes)

        val colors = listOf(BLUE, ColorUtils.blendARGB(BLUE, Color.WHITE, 0.35f), ColorUtils.blendARGB(BLUE, Color.WHITE, 0.65f))
        val macroBar = LinearLayout(this)
        val segments = colors.map { c -> View(this).apply { background = rounded(c, 4); macroBar.addView(this) } }
        list.addView(macroBar, LinearLayout.LayoutParams(-1, dp(8)))
        val legend = centered("", 13f).also { list.addView(it, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }) }

        var details: TextView? = null
        if (!f.editable) card().apply {
            val title = text("Información nutricional   ⌄", 16f, INK, true)
            addView(title)
            details = text("", 15f).apply { visibility = View.GONE }.also { addView(it) }
            setOnClickListener { details!!.visibility = if (details!!.visibility == View.GONE) View.VISIBLE else View.GONE }
        }
        var inputs = emptyList<EditText>()
        if (f.editable) card().apply {
            addView(text("Valores por 100 g/ml (editables)", 16f, INK, true))
            inputs = NAMES.mapIndexed { i, n ->
                addView(text(n, 13f, Color.GRAY))
                input("Sin dato", f.values[i]?.toString() ?: "", true)
            }
        } else list.addView(centered("Datos de la base externa; compáralos con el envase. — = sin dato", 12f, Color.GRAY))

        fun per100(i: Int) = if (f.editable) num(inputs[i].text.toString()) else f.values[i]

        footer.visibility = View.VISIBLE
        lift(footer)
        val amountRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        amountRow.addView(text("Cantidad   ", 14f, Color.GRAY))
        val amount = EditText(this).apply {
            setText("100"); gravity = Gravity.CENTER; setSelectAllOnFocus(true)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789.,")
        }
        amountRow.addView(amount, LinearLayout.LayoutParams(0, -2, 1f))

        var portion = f.serving != null
        if (portion) amount.setText("1")
        val sizeRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; visibility = if (portion) View.VISIBLE else View.GONE }
        sizeRow.addView(text("1 porción =   ", 14f, Color.GRAY))
        val size = EditText(this).apply {
            setText(f.serving?.let(::fmt) ?: ""); hint = "120"; gravity = Gravity.CENTER
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789.,")
        }
        sizeRow.addView(size, LinearLayout.LayoutParams(0, -2, 1f))
        fun total(): Double? = num(amount.text.toString())?.let { n -> if (portion) num(size.text.toString())?.times(n) else n }

        fun refresh() {
            val q = total() ?: 0.0
            val v = List(KEYS.size) { per100(it)?.times(q / 100) }
            fun show(i: Int) = v[i]?.let { if (i == 0) fmt(it) else "%.1f g".format(it) } ?: "—"
            caption.text = (if (english) "Per " else "Datos por ") + "${"%.0f".format(q)} $unit"
            listOf(0, 3, 4, 5).forEachIndexed { t, i -> tiles[t].text = show(i) }
            val energy = listOf((v[3] ?: 0.0) * 4, (v[4] ?: 0.0) * 4, (v[5] ?: 0.0) * 9)
            val total = energy.sum()
            val percent = energy.map { if (total > 0) (it / total * 100).toInt() else 0 }
            segments.forEachIndexed { i, seg ->
                seg.layoutParams = LinearLayout.LayoutParams(0, -1, energy[i].toFloat()).apply { marginEnd = dp(2) }
            }
            legend.text = "${tr("proteínas")} ${percent[0]}%  ·  carbs ${percent[1]}%  ·  ${tr("grasas")} ${percent[2]}%"
            details?.text = NAMES.indices.joinToString("\n") { "${tr(NAMES[it])}: ${show(it).removeSuffix(" g")}" }
        }

        fun chip(label: () -> String, onTap: () -> Unit) = text(label(), 16f, BLUE, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(18), dp(12), dp(18), dp(12))
            setOnClickListener { onTap(); text = tr(label()); refresh() }
        }
        val sizeUnit = chip({ "$unit  ⇄" }) { unit = if (unit == "g") "ml" else "g" }
        sizeRow.addView(sizeUnit)
        var units: TextView? = null
        units = chip({ (if (portion) tr("porción") else unit) + "  ⇄" }) {
            if (portion) { portion = false; unit = "g"; amount.setText("100") }
            else if (unit == "g") unit = "ml"
            else { portion = true; unit = "g"; amount.setText("1") }
            sizeRow.visibility = if (portion) View.VISIBLE else View.GONE
            sizeUnit.text = "$unit  ⇄"
        }
        amountRow.addView(units)
        footer.addView(amountRow)
        footer.addView(sizeRow)
        size.onChange { refresh() }

        var time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
        val timeRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val clock = text(time, 14f, INK)
        val useTime = Switch(this).apply { text = tr("Hora") + "  "; textSize = 13f; setTextColor(Color.GRAY); isChecked = prefs.getBoolean("useTime", true) }
        fun paintClock() { clock.setTextColor(if (useTime.isChecked) INK else Color.GRAY); clock.alpha = if (useTime.isChecked) 1f else 0.4f }
        useTime.setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("useTime", on).apply(); paintClock() }
        clock.setPadding(dp(16), dp(6), dp(16), dp(6))
        clock.setOnClickListener {
            if (useTime.isChecked) TimePickerDialog(this, { _, h, m -> time = "%02d:%02d".format(h, m); clock.text = time },
                time.substringBefore(":").toInt(), time.substringAfter(":").toInt(), true).show()
        }
        paintClock()
        timeRow.addView(useTime); timeRow.addView(clock)
        footer.addView(timeRow)

        val meals = LinearLayout(this).apply { visibility = View.GONE }
        val addRow = LinearLayout(this)
        val add = centered((if (english) "Add to " else "Agregar a ") + tr(meal), 17f, Color.WHITE, true).apply { setPadding(0, dp(14), 0, dp(14)) }
        val arrow = centered("⌄", 17f, Color.WHITE, true)
        MEALS.forEach { m ->
            meals.addView(centered(m, 13f, BLUE, true).apply {
                setPadding(0, dp(12), 0, dp(12))
                setOnClickListener { meal = m; add.text = (if (english) "Add to " else "Agregar a ") + tr(m); meals.visibility = View.GONE }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        arrow.setOnClickListener { meals.visibility = if (meals.visibility == View.GONE) View.VISIBLE else View.GONE }
        addRow.background = rounded(BLUE, 28)
        addRow.addView(add, LinearLayout.LayoutParams(0, -2, 1f))
        addRow.addView(arrow, LinearLayout.LayoutParams(dp(64), -1))
        val keep = CheckBox(this).apply { text = tr("Guardar alimento en Mis alimentos") }
        if (f.editable) footer.addView(keep)
        footer.addView(meals)
        footer.addView(addRow)

        add.setOnClickListener {
            val q = total()
            if (q == null || q <= 0) toast("Falta la cantidad")
            else if (!f.editable && per100(0) == null) toast("La base no tiene sus calorías; ingrésalo a mano")
            else {
                val label = (name?.text?.toString() ?: f.name).ifBlank { "Alimento" }
                val o = JSONObject().put("name", label).put("grams", q).put("unit", unit).put("meal", meal)
                if (portion) o.put("portions", num(amount.text.toString()))
                if (useTime.isChecked) o.put("time", time)
                remember(label, List(KEYS.size) { per100(it) }, if (portion) num(size.text.toString()) else f.serving, f.editable, f.detail)
                KEYS.forEachIndexed { i, k -> o.put(k, (per100(i) ?: 0.0) * q / 100) }
                if (keep.isChecked) saveMine(label, List(KEYS.size) { per100(it) }, if (portion) num(size.text.toString()) else f.serving)
                save(log().put(o)); render()
            }
        }
        amount.onChange { refresh() }
        inputs.forEach { it.onChange { refresh() } }
        refresh()
    }

    private fun render() {
        if (screen != "home") {
            enter(fromLeft = true)
            lift(bar)
        }
        screen = "home"
        footer.visibility = View.GONE
        bar.visibility = View.VISIBLE
        list.removeAllViews()
        val items = log()
        val all = (0 until items.length()).map { items.getJSONObject(it) }
        val totals = KEYS.map { k -> all.sumOf { it.optDouble(k, 0.0) } }

        header()
        calendar()
        card().apply {
            addView(text("Calorías", 18f, INK, true))
            val g = goal("kcal")
            val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
            row.addView(ring(if (g == null) 0f else (totals[0] / g).toFloat(), fmt(if (g == null) totals[0] else g - totals[0])),
                LinearLayout.LayoutParams(dp(140), dp(140)))
            row.addView(text("${if (english) "Goal" else "Meta"}\n${g?.let(::fmt) ?: "—"}\n\n${if (english) "Eaten" else "Consumidas"}\n${fmt(totals[0])}").apply { setPadding(dp(24), 0, 0, 0) })
            addView(row)
        }
        card().apply {
            addView(text("Nutrientes", 18f, INK, true))
            for (i in 1 until KEYS.size) {
                val g = goal(KEYS[i])
                addView(text("${tr(NAMES[i])}: ${"%.1f".format(totals[i])}" + (g?.let { " / ${fmt(it)}" } ?: ""), 14f))
                if (g != null) addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 1000
                    val to = (totals[i] / g * 1000).toInt().coerceIn(0, 1000)
                    ObjectAnimator.ofInt(this, "progress", lastBars[i], to).apply { duration = 900; startDelay = 150L + i * 90; start() }
                    progress = lastBars[i]
                    lastBars[i] = to
                    progressTintList = ColorStateList.valueOf(if (totals[i] <= g) BLUE else if (KEYS[i] == "sugar") RED else YELLOW)
                })
            }
        }
        for (m in MEALS) card().apply {
            val mine = all.indices.filter { all[it].optString("meal", "Snacks") == m }
            addView(text("${tr(m)}   ·   ${fmt(mine.sumOf { all[it].optDouble("kcal", 0.0) })} kcal", 17f, INK, true))
            for (i in mine) {
                val o = all[i]
                addView(View(context).apply { setBackgroundColor(TRACK) }, LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(6); bottomMargin = dp(6) })
                val line = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
                line.addView(text("${o.getString("name")}\n${if (o.has("time")) o.getString("time") + " · " else ""}${if (o.has("portions")) "${o.getDouble("portions")} ${tr("porción")} · " else ""}${o.getDouble("grams")} ${o.optString("unit", "g")}  ·  ${fmt(o.optDouble("kcal", 0.0))} kcal", 14f).apply {
                    if (i in selected) background = rounded(ColorUtils.blendARGB(CARD, BLUE, 0.4f), 10)
                    setOnClickListener { if (selected.isEmpty()) detailScreen(i) else toggle(i) }
                    setOnLongClickListener { toggle(i); true }
                }, LinearLayout.LayoutParams(0, -2, 1f))
                line.addView(text("✏️", 20f).apply { setPadding(dp(16), dp(10), dp(4), dp(10)); setOnClickListener { amountScreen(i) } })
                addView(line)
            }
            addView(text("＋ AGREGAR ALIMENTO", 14f, BLUE, true).apply {
                setPadding(0, dp(12), 0, dp(4)); setOnClickListener { addScreen(m) }
            })
        }
        waterCard()
        Widgets.refresh(this)
        selectionBar()
        list.addView(text("Datos: Open Food Facts (ODbL) y USDA FoodData Central", 11f, Color.GRAY))
    }

    private fun <T> background(work: () -> T, done: (T) -> Unit) {
        toast("Cargando…")
        thread {
            val result = runCatching(work)
            runOnUiThread { if (!isDestroyed) result.fold(done) { toast("Error: ${it.message}") } }
        }
    }

    private fun get(url: String) = JSONObject(download(url))

    /** Reintenta en silencio antes de mostrar un error. */
    private fun download(url: String): String {
        repeat(2) { attempt ->
            val result = runCatching { fetch(url) }
            if (result.isSuccess || result.exceptionOrNull()?.message == "No encontrado") return result.getOrThrow()
            Thread.sleep(800L * (attempt + 1))
        }
        return fetch(url)
    }

    private fun fetch(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", "KcalRatio/1.0 (Android; codigo abierto)")
        c.connectTimeout = 15000; c.readTimeout = 20000
        try {
            if (c.responseCode == 404) error("No encontrado")
            if (c.responseCode != 200) error("Servidor respondió ${c.responseCode}")
            return c.inputStream.bufferedReader().readText()
        } finally { c.disconnect() }
    }

    private fun offFood(p: JSONObject): Food {
        val n = p.optJSONObject("nutriments") ?: JSONObject()
        val detail = listOf(p.optString("brands"), p.optString("categories").substringBefore(",")).filter { it.isNotBlank() }.joinToString(" · ")
        return Food(p.optString("product_name"), OFF.map { k -> n.optDouble(k).takeUnless { it.isNaN() } }, false, detail,
            p.optDouble("serving_quantity").takeIf { it > 0 })
    }

    private fun usdaFood(p: JSONObject): Food {
        val a = p.getJSONArray("foodNutrients")
        val n = (0 until a.length()).map { a.getJSONObject(it) }.filter { it.has("value") }
            .associate { it.optString("nutrientNumber") to it.getDouble("value") }
        return Food(p.getString("description").let { if (english) it else toSpanish(it) }, USDA.map { ids -> ids.firstNotNullOfOrNull { n[it] } }, false, p.optString("foodCategory"),
            p.optDouble("servingSize").takeIf { it > 0 })
    }

    private fun byBarcode(code: String) = background({
        val r = get("https://world.openfoodfacts.org/api/v2/product/${URLEncoder.encode(code, "UTF-8")}.json?fields=product_name,brands,categories,nutriments,serving_quantity")
        if (r.optInt("status") != 1) error("Producto no encontrado; fotografía la etiqueta")
        offFood(r.getJSONObject("product"))
    }, ::edit)

    private fun readLabel() = background({
        val dir = File(filesDir, "tess")
        val data = File(dir, "tessdata/spa.traineddata")
        if (!data.exists()) {
            data.parentFile!!.mkdirs()
            val tmp = File(data.path + ".tmp")
            assets.open("tessdata/spa.traineddata").use { i -> tmp.outputStream().use { i.copyTo(it) } }
            tmp.renameTo(data)
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photo.path, bounds)
        val opts = BitmapFactory.Options().apply { inSampleSize = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 2000) }
        val raw = BitmapFactory.decodeFile(photo.path, opts) ?: error("No se pudo leer la foto")
        val angle = when (ExifInterface(photo.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f }
        val bmp = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(angle) }, true)
        val tess = TessBaseAPI()
        try {
            if (!tess.init(dir.path, "spa")) error("No se pudo iniciar el OCR")
            tess.setImage(bmp)
            parse(tess.utF8Text)
        } finally { tess.recycle() }
    }, ::edit)

    /** Toma el primer número tras cada nutriente (en Chile suele ser la columna 100 g). */
    private fun parse(text: String): Food {
        val lines = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "").lines()
        val words = listOf("energia|calorias", "azucar", "fibra", "proteina", "carbono|h\\. ?de ?c|carbohidrato", "grasas? total|lipidos")
        val number = Regex("\\d+([.,]\\d+)?")
        val portion = Regex("porcion.*?(\\d+([.,]\\d+)?)\\s*(g|ml)\\b").find(lines.joinToString("\n"))?.groupValues?.get(1)?.let(::num)
        return Food(serving = portion, name = "", values = words.map { w ->
            val key = Regex(w)
            lines.firstNotNullOfOrNull { line ->
                key.find(line)?.let { m -> number.find(line.substring(m.range.last + 1))?.value?.let(::num) }
            }
        })
    }
}
