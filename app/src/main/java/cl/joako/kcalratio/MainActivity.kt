package cl.joako.kcalratio

import android.Manifest
import android.app.AlertDialog
import android.content.pm.ActivityInfo
import androidx.activity.OnBackPressedCallback
import java.util.Locale
import java.time.format.DateTimeFormatter
import androidx.core.graphics.ColorUtils
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.text.TextWatcher
import android.text.Editable
import android.widget.*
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
private var BLUE = 0
private var INK = 0
private var TRACK = 0
private var CARD = 0

private class Style(val name: String, val accent: String, val gradient: Boolean = false, val glow: Boolean = false)
private val STYLES = listOf(
    Style("Azul", "#0066EE"), Style("Verde", "#1E9E5A"), Style("Morado", "#7C4DFF"),
    Style("Atardecer (degradado)", "#F4672A", gradient = true),
    Style("Océano (degradado)", "#0097A7", gradient = true),
    Style("Neón (brillo)", "#E0249A", gradient = true, glow = true))

data class Food(val name: String, val values: List<Double?>, val editable: Boolean = true, val detail: String = "")

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("data", MODE_PRIVATE) }
    private lateinit var list: LinearLayout
    private var meal = "Snacks"
    private var screen = "home"
    private var calendarX: Int? = null
    private lateinit var bar: LinearLayout
    private lateinit var footer: LinearLayout
    private var day: LocalDate = LocalDate.now()
    private var followToday = true
    private val dark get() = prefs.getBoolean("dark", false)
    private val style get() = STYLES[prefs.getInt("style", 0).coerceIn(STYLES.indices)]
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
            val top = if (style.gradient) ColorUtils.blendARGB(base, BLUE, 0.35f) else base
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, base))
        }
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        bar = LinearLayout(this).apply { setBackgroundColor(CARD) }
        fun tab(t: String, action: () -> Unit) = bar.addView(
            text(t, 14f, BLUE, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(18), 0, dp(18)); setOnClickListener { action() } },
            LinearLayout.LayoutParams(0, -2, 1f))
        tab("◎ Metas") { goals() }
        tab("▥ Escanear") {
            meal = when (LocalTime.now().hour) { in 5..10 -> "Desayuno"; in 11..15 -> "Almuerzo"; in 19..23 -> "Cena"; else -> "Snacks" }
            startScan()
        }
        footer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(CARD); visibility = View.GONE
            setPadding(dp(16), dp(8), dp(16), dp(12))
        }
        root.addView(footer)
        root.addView(bar)
        setContentView(root)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (screen == "home") finish() else back() }
        })
        render()
        when (state?.getString("screen")) {
            "settings" -> settings()
            "appearance" -> appearance()
            "themes" -> themes()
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

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()
    private fun num(s: String) = s.trim().replace(',', '.').toDoubleOrNull()
    private fun log() = JSONArray(prefs.getString(day.toString(), "[]"))
    private fun save(a: JSONArray) = prefs.edit().putString(day.toString(), a.toString()).apply()
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun goal(k: String) = num(prefs.getString("goal_$k", "").orEmpty())?.takeIf { it > 0 }
    private fun fmt(v: Double) = "%.0f".format(v)

    private fun text(t: String, size: Float = 15f, color: Int = INK, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color); setPadding(0, dp(4), 0, dp(4))
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(12), dp(16), dp(12))
        background = GradientDrawable().apply { setColor(CARD); cornerRadius = dp(14).toFloat()
            if (style.glow) setStroke(dp(2), BLUE)
        }
        list.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
    }

    private fun ring(progress: Float, center: String) = object : View(this) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var anim = 0f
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
            paint.color = if (progress > 1f) Color.rgb(220, 60, 60) else BLUE
            if (style.glow) paint.setShadowLayer(dp(7).toFloat(), 0f, 0f, paint.color)
            c.drawArc(x - r, y - r, x + r, y + r, -90f, 360f * progress.coerceIn(0f, 1f) * anim, false, paint)
            paint.clearShadowLayer()
            paint.style = Paint.Style.FILL; paint.textAlign = Paint.Align.CENTER
            paint.color = INK; paint.textSize = dp(24).toFloat(); paint.isFakeBoldText = true
            c.drawText(center, x, y + dp(4), paint)
            paint.color = Color.GRAY; paint.textSize = dp(11).toFloat(); paint.isFakeBoldText = false
            c.drawText(if (goal("kcal") == null) "consumidas" else "restantes", x, y + dp(22), paint)
        }
    }

    private fun startScan() = scan.launch(ScanOptions().setPrompt("Apunta al código").setBeepEnabled(false).setOrientationLocked(false))

    private fun goals() = form("Mis metas diarias", NAMES, KEYS.map { prefs.getString("goal_$it", "")!! }) { v ->
        val e = prefs.edit(); KEYS.forEachIndexed { i, k -> e.putString("goal_$k", v[i]) }; e.apply(); render()
    }

    private fun header() {
        val today = LocalDate.now()
        val title = when (day) {
            today -> "Hoy"
            today.minusDays(1) -> "Ayer"
            else -> day.format(DateTimeFormatter.ofPattern("d 'de' MMMM", Locale("es")))
        }
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(text(title, 26f, INK, true), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(text("⚙", 28f, BLUE).apply {
            contentDescription = "Ajustes"; setPadding(dp(16), dp(4), dp(4), dp(4)); setOnClickListener { settings() }
        })
        list.addView(row)
    }

    /** Hoy queda al centro; los días futuros se ven en gris y no se pueden tocar. */
    private fun calendar() {
        val today = LocalDate.now()
        val first = (prefs.all.keys.filter { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }.map { LocalDate.parse(it) } +
            today.minusDays(60)).minOf { it.toEpochDay() }
        val row = LinearLayout(this)
        var todayCell: View? = null
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
        for (n in first..today.toEpochDay() + 30) {
            val d = LocalDate.ofEpochDay(n)
            val active = d == day
            val future = d.isAfter(today)
            val mark = if (prefs.getString(d.toString(), "[]") != "[]") "•" else " "
            val week = d.format(DateTimeFormatter.ofPattern("EEE", Locale("es")))
            val cell = text("$week\n${d.dayOfMonth}\n$mark", 13f, if (active) Color.WHITE else if (future) Color.GRAY else INK, active).apply {
                gravity = Gravity.CENTER
                background = GradientDrawable().apply { setColor(if (active) BLUE else CARD); cornerRadius = dp(12).toFloat() }
                if (future) alpha = 0.45f
                else setOnClickListener { calendarX = scroll.scrollX; day = d; followToday = d == LocalDate.now(); render() }
            }
            row.addView(cell, LinearLayout.LayoutParams(dp(48), -2).apply { marginEnd = dp(6) })
            if (d == today) todayCell = cell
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

    private fun open(name: String, title: String) {
        screen = name
        list.removeAllViews()
        footer.removeAllViews()
        footer.visibility = View.GONE
        bar.visibility = View.GONE
        (list.parent as ScrollView).scrollTo(0, 0)
        list.addView(text("←  $title", 22f, INK, true).apply { setPadding(0, dp(4), 0, dp(16)); setOnClickListener { back() } })
    }

    private fun back() {
        when (screen) {
            "edit" -> addScreen(meal)
            "appearance", "themes", "usda" -> settings()
            else -> render()
        }
    }

    private fun LinearLayout.action(t: String, run: () -> Unit) = addView(text(t, 16f, BLUE, true).apply {
        setPadding(0, dp(14), 0, dp(14)); setOnClickListener { run() }
    })

    private fun LinearLayout.input(hint: String, value: String = "", numeric: Boolean = false) = EditText(context).apply {
        this.hint = hint
        setText(value)
        setSingleLine()
        if (numeric) {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789.,")
        }
    }.also { addView(it) }

    private fun settings() {
        open("settings", "Ajustes")
        entry("Apariencia", if (dark) "Oscura" else "Clara") { appearance() }
        entry("Temas", style.name) { themes() }
        entry("Clave USDA", if (prefs.getString("key", "").isNullOrBlank()) "Sin configurar" else "Guardada") { usdaScreen() }
    }

    private fun entry(title: String, detail: String, go: () -> Unit) = card().apply {
        addView(text("$title   ›", 18f, INK, true))
        addView(text(detail, 13f, Color.GRAY))
        setOnClickListener { go() }
    }

    private fun appearance() {
        open("appearance", "Apariencia")
        card().apply {
            listOf("Clara", "Oscura").forEachIndexed { i, n ->
                action((if (dark == (i == 1)) "●  " else "○  ") + n) { prefs.edit().putBoolean("dark", i == 1).apply(); recreate() }
            }
        }
    }

    private fun themes() {
        open("themes", "Temas")
        STYLES.forEachIndexed { i, t -> preview(i, t) }
    }

    /** Miniatura con el fondo, la tarjeta, el brillo y el color de cada tema. */
    private fun preview(index: Int, t: Style) {
        val accent = Color.parseColor(t.accent)
        val base = Color.parseColor(if (dark) "#101218" else "#F2F3F7")
        val top = if (t.gradient) ColorUtils.blendARGB(base, accent, 0.35f) else base
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(14))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, base)).apply {
                cornerRadius = dp(16).toFloat()
                setStroke(dp(if (t == style) 3 else 1), if (t == style) accent else TRACK)
            }
            setOnClickListener { prefs.edit().putInt("style", index).apply(); recreate() }
        }
        box.addView(text((if (t == style) "✓  " else "") + t.name, 16f, INK, true))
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

    private fun addScreen(target: String) {
        meal = target
        open("add", "Agregar a $target")
        card().apply {
            action("▥  Escanear código de barras") { startScan() }
            action("◉  Fotografiar etiqueta") { permission.launch(Manifest.permission.CAMERA) }
            action("✎  Ingresar a mano") { edit(Food("", List(6) { null })) }
        }
        var query: EditText? = null
        var results: LinearLayout? = null
        card().apply {
            query = input("Buscar alimento")
            action("Buscar en Open Food Facts") { search(false, query!!.text.toString(), results!!) }
            action("Buscar en USDA (en inglés)") { search(true, query!!.text.toString(), results!!) }
        }
        results = card()
        results!!.addView(text("Los resultados aparecerán aquí", 13f, Color.GRAY))
    }

    private fun search(usda: Boolean, query: String, results: LinearLayout) {
        val key = prefs.getString("key", "")!!
        if (query.isBlank()) return toast("Escribe un alimento")
        if (usda && key.isBlank()) return toast("Guarda tu clave USDA en Ajustes")
        val q = URLEncoder.encode(query.trim(), "UTF-8")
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
        var unit = "g"
        var name: EditText? = null
        card().apply {
            background = rounded(ColorUtils.blendARGB(CARD, BLUE, 0.2f))
            addView(centered("🍽", 48f))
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
        card().apply {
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
        val amountRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        amountRow.addView(text("Cantidad   ", 14f, Color.GRAY))
        val amount = EditText(this).apply {
            setText("100"); gravity = Gravity.CENTER; setSelectAllOnFocus(true)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789.,")
        }
        amountRow.addView(amount, LinearLayout.LayoutParams(0, -2, 1f))

        fun refresh() {
            val q = num(amount.text.toString()) ?: 0.0
            val v = List(KEYS.size) { per100(it)?.times(q / 100) }
            fun show(i: Int) = v[i]?.let { if (i == 0) fmt(it) else "%.1f g".format(it) } ?: "—"
            caption.text = "Datos por ${amount.text} $unit"
            listOf(0, 3, 4, 5).forEachIndexed { t, i -> tiles[t].text = show(i) }
            val energy = listOf((v[3] ?: 0.0) * 4, (v[4] ?: 0.0) * 4, (v[5] ?: 0.0) * 9)
            val total = energy.sum()
            val percent = energy.map { if (total > 0) (it / total * 100).toInt() else 0 }
            segments.forEachIndexed { i, seg ->
                seg.layoutParams = LinearLayout.LayoutParams(0, -1, energy[i].toFloat()).apply { marginEnd = dp(2) }
            }
            legend.text = "Proteínas ${percent[0]}%  ·  Carbs ${percent[1]}%  ·  Grasas ${percent[2]}%"
            details!!.text = NAMES.indices.joinToString("\n") { "${NAMES[it]}: ${show(it).removeSuffix(" g")}" }
        }

        val units = text("g  ⇄", 16f, BLUE, true).apply { gravity = Gravity.CENTER; setPadding(dp(20), dp(12), dp(20), dp(12)) }
        units.setOnClickListener { unit = if (unit == "g") "ml" else "g"; units.text = "$unit  ⇄"; refresh() }
        amountRow.addView(units)
        footer.addView(amountRow)

        val meals = LinearLayout(this).apply { visibility = View.GONE }
        val addRow = LinearLayout(this)
        val add = centered("Agregar a $meal", 17f, Color.WHITE, true).apply { setPadding(0, dp(14), 0, dp(14)) }
        val arrow = centered("⌄", 17f, Color.WHITE, true)
        MEALS.forEach { m ->
            meals.addView(centered(m, 13f, BLUE, true).apply {
                setPadding(0, dp(12), 0, dp(12))
                setOnClickListener { meal = m; add.text = "Agregar a $m"; meals.visibility = View.GONE }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        arrow.setOnClickListener { meals.visibility = if (meals.visibility == View.GONE) View.VISIBLE else View.GONE }
        addRow.background = rounded(BLUE, 28)
        addRow.addView(add, LinearLayout.LayoutParams(0, -2, 1f))
        addRow.addView(arrow, LinearLayout.LayoutParams(dp(64), -1))
        footer.addView(meals)
        footer.addView(addRow)

        add.setOnClickListener {
            val q = num(amount.text.toString())
            if (q == null || q <= 0) toast("Falta la cantidad")
            else if (!f.editable && per100(0) == null) toast("La base no tiene sus calorías; ingrésalo a mano")
            else {
                val label = (name?.text?.toString() ?: f.name).ifBlank { "Alimento" }
                val o = JSONObject().put("name", label).put("grams", q).put("unit", unit).put("meal", meal)
                KEYS.forEachIndexed { i, k -> o.put(k, (per100(i) ?: 0.0) * q / 100) }
                save(log().put(o)); render()
            }
        }
        amount.onChange { refresh() }
        inputs.forEach { it.onChange { refresh() } }
        refresh()
    }

    private fun render() {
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
            row.addView(text("Meta\n${g?.let(::fmt) ?: "sin definir"}\n\nConsumidas\n${fmt(totals[0])}").apply { setPadding(dp(24), 0, 0, 0) })
            addView(row)
        }
        card().apply {
            addView(text("Nutrientes", 18f, INK, true))
            for (i in 1 until KEYS.size) {
                val g = goal(KEYS[i])
                addView(text("${NAMES[i]}: ${"%.1f".format(totals[i])}" + (g?.let { " / ${fmt(it)}" } ?: ""), 14f))
                if (g != null) addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 1000; progress = (totals[i] / g * 1000).toInt()
                    progressTintList = ColorStateList.valueOf(BLUE)
                })
            }
        }
        for (m in MEALS) card().apply {
            val mine = all.indices.filter { all[it].optString("meal", "Snacks") == m }
            addView(text("$m   ·   ${fmt(mine.sumOf { all[it].optDouble("kcal", 0.0) })} kcal", 17f, INK, true))
            for (i in mine) {
                val o = all[i]
                addView(text("${o.getString("name")}\n${o.getDouble("grams")} ${o.optString("unit", "g")}  ·  ${fmt(o.optDouble("kcal", 0.0))} kcal", 14f).apply {
                    setOnClickListener {
                        AlertDialog.Builder(context).setMessage("¿Borrar ${o.getString("name")}?")
                            .setPositiveButton("Borrar") { _, _ -> items.remove(i); save(items); render() }
                            .setNegativeButton("Cancelar", null).show()
                    }
                })
            }
            addView(text("＋ AGREGAR ALIMENTO", 14f, BLUE, true).apply {
                setPadding(0, dp(12), 0, dp(4)); setOnClickListener { addScreen(m) }
            })
        }
        list.addView(text("Datos: Open Food Facts (ODbL) y USDA FoodData Central", 11f, Color.GRAY))
    }

    private fun form(title: String, hints: List<String>, initial: List<String>, numeric: Boolean = true, done: (List<String>) -> Unit) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 16, 48, 16) }
        val fields = hints.mapIndexed { i, h ->
            box.addView(TextView(this).apply { text = h })
            EditText(this).apply {
                setText(initial[i])
                inputType = if (numeric) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_TEXT
                if (numeric) keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789.,")
                box.addView(this)
            }
        }
        AlertDialog.Builder(this).setTitle(title).setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Guardar") { _, _ -> done(fields.map { it.text.toString() }) }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun <T> background(work: () -> T, done: (T) -> Unit) {
        toast("Cargando…")
        thread {
            val result = runCatching(work)
            runOnUiThread { if (!isDestroyed) result.fold(done) { toast("Error: ${it.message}") } }
        }
    }

    private fun get(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", "KcalRatio/1.0 (Android; codigo abierto)")
        c.connectTimeout = 15000; c.readTimeout = 20000
        try {
            if (c.responseCode == 404) error("No encontrado")
            if (c.responseCode != 200) error("Servidor respondió ${c.responseCode}")
            return JSONObject(c.inputStream.bufferedReader().readText())
        } finally { c.disconnect() }
    }

    private fun offFood(p: JSONObject): Food {
        val n = p.optJSONObject("nutriments") ?: JSONObject()
        val detail = listOf(p.optString("brands"), p.optString("categories").substringBefore(",")).filter { it.isNotBlank() }.joinToString(" · ")
        return Food(p.optString("product_name"), OFF.map { k -> n.optDouble(k).takeUnless { it.isNaN() } }, false, detail)
    }

    private fun usdaFood(p: JSONObject): Food {
        val a = p.getJSONArray("foodNutrients")
        val n = (0 until a.length()).map { a.getJSONObject(it) }.filter { it.has("value") }
            .associate { it.optString("nutrientNumber") to it.getDouble("value") }
        return Food(p.getString("description"), USDA.map { ids -> ids.firstNotNullOfOrNull { n[it] } }, false, p.optString("foodCategory"))
    }

    private fun byBarcode(code: String) = background({
        val r = get("https://world.openfoodfacts.org/api/v2/product/${URLEncoder.encode(code, "UTF-8")}.json?fields=product_name,brands,categories,nutriments")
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
        return Food("", words.map { w ->
            val key = Regex(w)
            lines.firstNotNullOfOrNull { line ->
                key.find(line)?.let { m -> number.find(line.substring(m.range.last + 1))?.value?.let(::num) }
            }
        })
    }
}
