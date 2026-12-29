package cl.joako.kcalratio

import android.Manifest
import android.app.AlertDialog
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
import kotlin.concurrent.thread

private val KEYS = listOf("kcal", "sugar", "fiber", "protein", "carbs", "fat")
private val NAMES = listOf("Calorías (kcal)", "Azúcares (g)", "Fibra (g)", "Proteínas (g)", "Carbohidratos (g)", "Grasas (g)")
private val OFF = listOf("energy-kcal_100g", "sugars_100g", "fiber_100g", "proteins_100g", "carbohydrates_100g", "fat_100g")
private val USDA = listOf(listOf("208", "958", "957"), listOf("269", "269.3"), listOf("291"), listOf("203"), listOf("205"), listOf("204"))

data class Food(val name: String, val values: List<Double?>)

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("data", MODE_PRIVATE) }
    private lateinit var list: LinearLayout
    private val photo by lazy { File(cacheDir, "label.jpg") }
    private val photoUri: Uri by lazy { FileProvider.getUriForFile(this, "$packageName.files", photo) }

    private val scan = registerForActivityResult(ScanContract()) { r -> r.contents?.let(::byBarcode) }
    private val camera = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) readLabel() }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) camera.launch(photoUri) else toast("Falta el permiso de cámara")
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 32) }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(list) })
        render()
    }

    private fun button(text: String, action: () -> Unit) =
        list.addView(Button(this).apply { this.text = text; setOnClickListener { action() } })
    private fun label(text: String, size: Float = 16f) =
        TextView(this).apply { this.text = text; textSize = size; setPadding(0, 12, 0, 12) }.also { list.addView(it) }
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()
    private fun num(s: String) = s.trim().replace(',', '.').toDoubleOrNull()
    private fun log() = JSONArray(prefs.getString(LocalDate.now().toString(), "[]"))
    private fun save(a: JSONArray) = prefs.edit().putString(LocalDate.now().toString(), a.toString()).apply()

    private fun render() {
        list.removeAllViews()
        val items = log()
        label("Hoy", 24f)
        KEYS.forEachIndexed { i, k ->
            val total = (0 until items.length()).sumOf { items.getJSONObject(it).optDouble(k, 0.0) }
            val goal = prefs.getString("goal_$k", "").orEmpty()
            label("${NAMES[i]}: ${"%.1f".format(total)}" + if (goal.isBlank()) "" else " / $goal")
        }
        button("Escanear código de barras") {
            scan.launch(ScanOptions().setPrompt("Apunta al código").setBeepEnabled(false).setOrientationLocked(false))
        }
        button("Fotografiar etiqueta") { permission.launch(Manifest.permission.CAMERA) }
        button("Buscar en Open Food Facts") { search(false) }
        button("Buscar en USDA (en inglés)") { search(true) }
        button("Ingresar a mano") { edit(Food("", List(6) { null })) }
        button("Mis metas") { form("Mis metas diarias", NAMES, KEYS.map { prefs.getString("goal_$it", "")!! }) { v ->
            val e = prefs.edit(); KEYS.forEachIndexed { i, k -> e.putString("goal_$k", v[i]) }; e.apply(); render()
        } }
        button("Clave USDA") { form("Clave gratis de api.data.gov", listOf("Clave"), listOf(prefs.getString("key", "")!!), false) {
            prefs.edit().putString("key", it[0].trim()).apply()
        } }
        label("Registro (toca para borrar)", 20f)
        for (i in 0 until items.length()) {
            val o = items.getJSONObject(i)
            label("• ${o.getString("name")} · ${o.getDouble("grams")} g · ${"%.0f".format(o.optDouble("kcal", 0.0))} kcal").setOnClickListener {
                AlertDialog.Builder(this).setMessage("¿Borrar ${o.getString("name")}?")
                    .setPositiveButton("Borrar") { _, _ -> items.remove(i); save(items); render() }
                    .setNegativeButton("Cancelar", null).show()
            }
        }
        label("Datos: Open Food Facts (ODbL) y USDA FoodData Central", 12f)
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
                val o = JSONObject().put("name", name.text.toString().ifBlank { "Alimento" }).put("grams", grams)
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
