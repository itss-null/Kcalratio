package cl.joako.kcalratio

import android.Manifest
import android.app.AlertDialog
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
private val BLUE = Color.rgb(0, 102, 238)
private val INK = Color.rgb(30, 34, 45)
private val TRACK = Color.rgb(228, 231, 238)

data class Food(val name: String, val values: List<Double?>)

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("data", MODE_PRIVATE) }
    private lateinit var list: LinearLayout
    private var meal = "Snacks"
    private val photo by lazy { File(cacheDir, "label.jpg") }
    private val photoUri: Uri by lazy { FileProvider.getUriForFile(this, "$packageName.files", photo) }

    private val scan = registerForActivityResult(ScanContract()) { r -> r.contents?.let(::byBarcode) }
    private val camera = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) readLabel() }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) camera.launch(photoUri) else toast("Falta el permiso de cámara")
    }

    override fun onCreate(state: Bundle?) {
        setTheme(android.R.style.Theme_DeviceDefault_Light_NoActionBar)
        super.onCreate(state)
        meal = state?.getString("meal") ?: "Snacks"
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(14), dp(14), dp(14)) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; fitsSystemWindows = true; setBackgroundColor(Color.rgb(242, 243, 247))
        }
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        val bar = LinearLayout(this).apply { setBackgroundColor(Color.WHITE) }
        fun tab(t: String, action: () -> Unit) = bar.addView(
            text(t, 14f, BLUE, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(18), 0, dp(18)); setOnClickListener { action() } },
            LinearLayout.LayoutParams(0, -2, 1f))
        tab("◎ Metas") { goals() }
        tab("▥ Escanear") {
            meal = when (LocalTime.now().hour) { in 5..10 -> "Desayuno"; in 11..15 -> "Almuerzo"; in 19..23 -> "Cena"; else -> "Snacks" }
            startScan()
        }
        tab("⚙ Clave USDA") { usdaKey() }
        root.addView(bar)
        setContentView(root)
        render()
    }

    override fun onSaveInstanceState(out: Bundle) {
        out.putString("meal", meal)
        super.onSaveInstanceState(out)
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()
    private fun num(s: String) = s.trim().replace(',', '.').toDoubleOrNull()
    private fun log() = JSONArray(prefs.getString(LocalDate.now().toString(), "[]"))
    private fun save(a: JSONArray) = prefs.edit().putString(LocalDate.now().toString(), a.toString()).apply()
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
        background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(14).toFloat() }
        list.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
    }

    private fun ring(progress: Float, center: String) = object : View(this) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val r = minOf(width, height) / 2f - dp(8)
            val x = width / 2f
            val y = height / 2f
            paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(10).toFloat(); paint.color = TRACK
            c.drawCircle(x, y, r, paint)
            paint.color = if (progress > 1f) Color.rgb(220, 60, 60) else BLUE
            c.drawArc(x - r, y - r, x + r, y + r, -90f, 360f * progress.coerceIn(0f, 1f), false, paint)
            paint.style = Paint.Style.FILL; paint.textAlign = Paint.Align.CENTER
            paint.color = INK; paint.textSize = dp(24).toFloat(); paint.isFakeBoldText = true
            c.drawText(center, x, y + dp(4), paint)
            paint.color = Color.GRAY; paint.textSize = dp(11).toFloat(); paint.isFakeBoldText = false
            c.drawText(if (goal("kcal") == null) "consumidas" else "restantes", x, y + dp(22), paint)
        }
    }

    private fun addMenu(target: String) {
        meal = target
        val options = arrayOf("Escanear código de barras", "Fotografiar etiqueta", "Buscar en Open Food Facts", "Buscar en USDA (en inglés)", "Ingresar a mano")
        AlertDialog.Builder(this).setTitle("Agregar a $target").setItems(options) { _, i ->
            when (i) {
                0 -> startScan()
                1 -> permission.launch(Manifest.permission.CAMERA)
                2 -> search(false)
                3 -> search(true)
                else -> edit(Food("", List(6) { null }))
            }
        }.show()
    }

    private fun startScan() = scan.launch(ScanOptions().setPrompt("Apunta al código").setBeepEnabled(false).setOrientationLocked(false))

    private fun goals() = form("Mis metas diarias", NAMES, KEYS.map { prefs.getString("goal_$it", "")!! }) { v ->
        val e = prefs.edit(); KEYS.forEachIndexed { i, k -> e.putString("goal_$k", v[i]) }; e.apply(); render()
    }

    private fun usdaKey() = form("Clave gratis de api.data.gov", listOf("Clave"), listOf(prefs.getString("key", "")!!), false) {
        prefs.edit().putString("key", it[0].trim()).apply()
    }

    private fun render() {
        list.removeAllViews()
        val items = log()
        val all = (0 until items.length()).map { items.getJSONObject(it) }
        val totals = KEYS.map { k -> all.sumOf { it.optDouble(k, 0.0) } }

        list.addView(text("Hoy", 26f, INK, true))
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
                addView(text("${o.getString("name")}\n${o.getDouble("grams")} g  ·  ${fmt(o.optDouble("kcal", 0.0))} kcal", 14f).apply {
                    setOnClickListener {
                        AlertDialog.Builder(context).setMessage("¿Borrar ${o.getString("name")}?")
                            .setPositiveButton("Borrar") { _, _ -> items.remove(i); save(items); render() }
                            .setNegativeButton("Cancelar", null).show()
                    }
                })
            }
            addView(text("＋ AGREGAR ALIMENTO", 14f, BLUE, true).apply {
                setPadding(0, dp(12), 0, dp(4)); setOnClickListener { addMenu(m) }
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

    /** Todo alimento pasa por aquí para que la persona revise los valores. */
    private fun edit(f: Food) {
        val name = EditText(this).apply { setText(f.name); hint = "Nombre" }
        AlertDialog.Builder(this).setTitle("Alimento").setView(name).setPositiveButton("Siguiente") { _, _ ->
            val hints = listOf("Cantidad consumida (g o ml)") + NAMES.map { "$it por 100 g" }
            form("Revisa los valores", hints, listOf("") + f.values.map { it?.toString() ?: "" }) { v ->
                val grams = num(v[0])
                if (grams == null) { toast("Falta la cantidad; no se guardó"); return@form }
                val o = JSONObject().put("name", name.text.toString().ifBlank { "Alimento" }).put("grams", grams).put("meal", meal)
                KEYS.forEachIndexed { i, k -> o.put(k, (num(v[i + 1]) ?: 0.0) * grams / 100) }
                save(log().put(o)); render()
            }
        }.setNegativeButton("Cancelar", null).show()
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
        return Food(listOf(p.optString("product_name"), p.optString("brands")).filter { it.isNotBlank() }.joinToString(" - "),
            OFF.map { k -> n.optDouble(k).takeUnless { it.isNaN() } })
    }

    private fun usdaFood(p: JSONObject): Food {
        val a = p.getJSONArray("foodNutrients")
        val n = (0 until a.length()).map { a.getJSONObject(it) }.filter { it.has("value") }
            .associate { it.optString("nutrientNumber") to it.getDouble("value") }
        return Food(p.getString("description"), USDA.map { ids -> ids.firstNotNullOfOrNull { n[it] } })
    }

    private fun byBarcode(code: String) = background({
        val r = get("https://world.openfoodfacts.org/api/v2/product/${URLEncoder.encode(code, "UTF-8")}.json?fields=product_name,brands,nutriments")
        if (r.optInt("status") != 1) error("Producto no encontrado; fotografía la etiqueta")
        offFood(r.getJSONObject("product"))
    }, ::edit)

    private fun search(usda: Boolean) {
        val key = prefs.getString("key", "")!!
        if (usda && key.isBlank()) return toast("Primero guarda tu clave USDA")
        form("Buscar alimento", listOf("Nombre"), listOf(""), false) { v ->
            val q = URLEncoder.encode(v[0].trim(), "UTF-8")
            background({
                val a = if (usda) get("https://api.nal.usda.gov/fdc/v1/foods/search?api_key=${URLEncoder.encode(key, "UTF-8")}&query=$q&pageSize=20&dataType=Foundation,SR%20Legacy").getJSONArray("foods")
                else get("https://world.openfoodfacts.org/cgi/search.pl?search_terms=$q&search_simple=1&action=process&json=1&page_size=20").getJSONArray("products")
                (0 until a.length()).map { a.getJSONObject(it) }.map { if (usda) usdaFood(it) else offFood(it) }.filter { it.name.isNotBlank() }
            }) { foods ->
                if (foods.isEmpty()) toast("Sin resultados")
                else AlertDialog.Builder(this).setTitle("Resultados")
                    .setItems(foods.map { it.name }.toTypedArray()) { _, i -> edit(foods[i]) }.show()
            }
        }
    }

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
