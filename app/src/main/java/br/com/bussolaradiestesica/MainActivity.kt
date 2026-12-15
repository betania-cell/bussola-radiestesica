package br.com.bussolaradiestesica

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.hardware.GeomagneticField
import android.os.Bundle
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.Typeface
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.util.TypedValue
import android.text.InputType
import java.text.DecimalFormat
import java.util.Date

class MainActivity : Activity() {
    private lateinit var locationManager: LocationManager
    private lateinit var statusText: TextView
    private lateinit var coordinatesText: TextView
    private lateinit var declinationText: TextView
    private lateinit var bearingText: TextView
    private lateinit var explanationText: TextView
    private lateinit var trueBearingInput: EditText
    private lateinit var conversionResultText: TextView
    private lateinit var referenceInput: EditText
    private lateinit var dialView: DirectionDialView
    private lateinit var referenceStatus: TextView
    private val referencePrefs by lazy { getSharedPreferences("mesa_reference", Context.MODE_PRIVATE) }
    private var currentDeclination: Float? = null
    private var previousLocation: Location? = null
    private var lastLocation: Location? = null

    private val permissionRequest = 41
    private val decimal = DecimalFormat("0.0000")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        buildScreen()
        updatePermissionState()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(24), dp(22), dp(22))
            setBackgroundColor(Color.rgb(247, 248, 244))
        }

        val title = TextView(this).apply {
            text = "BÚSSOLA RADIESTÉSICA"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.rgb(35, 65, 48))
            gravity = Gravity.CENTER
        }
        page.addView(title, matchWrap())

        val subtitle = TextView(this).apply {
            text = "Referência geográfica e magnética"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(Color.DKGRAY)
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(18))
        }
        page.addView(subtitle, matchWrap())

        statusText = makeText("Aguardando localização", 16f, true)
        page.addView(statusText, matchWrap())

        coordinatesText = makeText("Latitude: —\nLongitude: —", 16f, false)
        coordinatesText.setPadding(0, dp(18), 0, dp(12))
        page.addView(coordinatesText, matchWrap())

        declinationText = makeText("Declinação magnética: —", 19f, true)
        declinationText.setTextColor(Color.rgb(35, 100, 65))
        page.addView(declinationText, matchWrap())

        bearingText = makeText("Direção de deslocamento: —", 17f, true)
        bearingText.setPadding(0, dp(18), 0, dp(8))
        page.addView(bearingText, matchWrap())

        val converterTitle = makeText("CONVERSOR DE DIREÇÃO", 17f, true)
        converterTitle.setPadding(0, dp(18), 0, dp(4))
        page.addView(converterTitle, matchWrap())

        val converterHint = makeText(
            "Informe um azimute medido a partir do norte geográfico (0° a 360°).",
            13f, false
        )
        page.addView(converterHint, matchWrap())

        trueBearingInput = EditText(this).apply {
            hint = "Ex.: 90"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            gravity = Gravity.CENTER
            setSingleLine(true)
        }
        page.addView(trueBearingInput, matchWidth())

        conversionResultText = makeText(
            "A conversão ficará disponível após obter a localização.",
            14f, true
        )
        conversionResultText.setPadding(0, dp(6), 0, dp(4))
        page.addView(conversionResultText, matchWrap())

        val convertButton = Button(this).apply {
            text = "CONVERTER PARA NORTE MAGNÉTICO"
            setOnClickListener { convertBearing() }
        }
        page.addView(convertButton, matchWidth())

        val dialTitle = makeText("MOSTRADOR DE REFERÊNCIA", 17f, true)
        dialTitle.setPadding(0, dp(24), 0, dp(6))
        page.addView(dialTitle, matchWrap())

        val dialHint = makeText(
            "A marca vermelha indica o norte geográfico (0°). A marca verde indica o norte magnético calculado. O mostrador é uma referência visual fixa, não acompanha o giro do telefone.",
            13f, false
        )
        page.addView(dialHint, matchWrap())

        dialView = DirectionDialView(this)
        dialView.setDeclination(currentDeclination)
        val dialParams = LinearLayout.LayoutParams(dp(280), dp(320))
        dialParams.gravity = Gravity.CENTER
        dialParams.topMargin = dp(10)
        dialParams.bottomMargin = dp(10)
        page.addView(dialView, dialParams)

        referenceInput = EditText(this).apply {
            hint = "Azimute geográfico de referência (0° a 360°)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            gravity = Gravity.CENTER
            setSingleLine(true)
        }
        page.addView(referenceInput, matchWidth())

        val referenceButton = Button(this).apply {
            text = "SALVAR REFERÊNCIA GEOGRÁFICA"
            setOnClickListener { setReferenceBearing() }
        }
        page.addView(referenceButton, matchWidth())

        referenceStatus = makeText(
            "Nenhuma referência geográfica salva.", 13f, false
        )
        referenceStatus.setPadding(0, dp(6), 0, dp(4))
        page.addView(referenceStatus, matchWrap())
        restoreReference()

        val locateButton = Button(this).apply {
            text = "OBTER / ATUALIZAR LOCALIZAÇÃO"
            setOnClickListener { startLocation() }
        }
        page.addView(locateButton, matchWidth())

        val noteButton = Button(this).apply {
            text = "COMO USAR NA MESA"
            setOnClickListener {
                explanationText.text =
                    "1. Obtenha a localização ao ar livre, se possível.\n\n" +
                    "2. A declinação informa o ângulo entre norte geográfico e magnético. " +
                    "Ela NÃO indica para que lado o telefone está apontando.\n\n" +
                    "3. Para descobrir a direção física sobre a mesa, será necessário " +
                    "uma referência externa: por exemplo, alinhar o telefone enquanto " +
                    "caminha em linha reta com o aparelho apontado para a frente, ou usar " +
                    "uma direção norte previamente conhecida.\n\n" +
                    "O Galaxy A03 não tem magnetômetro; portanto, este aplicativo não " +
                    "pode funcionar como uma bússola magnética tradicional."
            }
        }
        page.addView(noteButton, matchWidth())

        explanationText = makeText(
            "Este primeiro protótipo calcula a declinação magnética pela localização. " +
            "Ele ainda não mede a orientação do aparelho.",
            14f, false
        )
        explanationText.setPadding(dp(4), dp(16), dp(4), 0)
        page.addView(explanationText, matchWrap())

        scroll.addView(page)
        setContentView(scroll)
    }

    private fun startLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), permissionRequest)
            return
        }
        try {
            statusText.text = "Buscando localização GPS…"
            val lastGps = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            val lastNetwork = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            val best = listOfNotNull(lastGps, lastNetwork).maxByOrNull { it.time }
            if (best != null) acceptLocation(best)

            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                3000L,
                2f,
                locationListener,
                Looper.getMainLooper()
            )
            statusText.text = if (best == null) {
                "Aguardando sinal GPS. Tente perto de uma janela ou ao ar livre."
            } else {
                "Localização recebida; aguardando atualização."
            }
        } catch (e: SecurityException) {
            statusText.text = "Permissão de localização não concedida."
        } catch (e: IllegalArgumentException) {
            statusText.text = "Provedor de localização indisponível neste aparelho."
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            acceptLocation(location)
        }
        @Deprecated("Deprecated in Android")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {
            statusText.text = "GPS desligado. Ative a localização do celular."
        }
    }

    private fun acceptLocation(location: Location) {
        val previous = lastLocation
        lastLocation = location

        coordinatesText.text =
            "Latitude: ${decimal.format(location.latitude)}\n" +
            "Longitude: ${decimal.format(location.longitude)}\n" +
            "Precisão informada: ${location.accuracy.toInt()} m"

        val altitude = if (location.hasAltitude()) location.altitude.toFloat() else 0f
        val field = GeomagneticField(
            location.latitude.toFloat(),
            location.longitude.toFloat(),
            altitude,
            Date(location.time)
        )
        val declination = field.declination
        currentDeclination = declination
        if (::dialView.isInitialized) dialView.setDeclination(declination)
        val direction = if (declination >= 0) "leste" else "oeste"
        declinationText.text =
            "Declinação: ${decimal.format(kotlin.math.abs(declination.toDouble()))}° $direction"

        if (previous != null && previous.distanceTo(location) >= 5f) {
            val bearing = (previous.bearingTo(location) + 360f) % 360f
            bearingText.text =
                "Direção do deslocamento: ${decimal.format(bearing.toDouble())}°"
        }

        statusText.text = "Localização atualizada"
    }

    private fun setReferenceBearing() {
        val input = referenceInput.text.toString().trim().replace(',', '.')
        val bearing = input.toFloatOrNull()
        if (bearing == null || bearing < 0f || bearing > 360f) {
            referenceStatus.text = "Digite um azimute válido entre 0° e 360°."
            return
        }
        val normalized = if (bearing == 360f) 0f else bearing
        referencePrefs.edit().putFloat("table_reference_bearing", normalized).apply()
        dialView.setBearing(normalized)
        referenceStatus.text =
            "Referência salva: ${decimal.format(normalized.toDouble())}°. Este valor é uma direção conhecida informada por você."
    }

    private fun restoreReference() {
        val saved = referencePrefs.getFloat("table_reference_bearing", Float.NaN)
        if (!saved.isNaN()) {
            referenceInput.setText(saved.toString())
            dialView.setBearing(saved)
            referenceStatus.text =
                "Referência salva: ${decimal.format(saved.toDouble())}°. "
        }
    }

    private fun convertBearing() {
        val input = trueBearingInput.text.toString().trim().replace(',', '.')
        val trueBearing = input.toFloatOrNull()
        if (trueBearing == null || trueBearing < 0f || trueBearing > 360f) {
            conversionResultText.text = "Digite um ângulo válido entre 0° e 360°."
            return
        }
        val declination = currentDeclination
        if (declination == null) {
            conversionResultText.text = "Primeiro obtenha a localização para calcular a declinação local."
            return
        }

        // Declinação positiva significa leste; azimute magnético = azimute verdadeiro - declinação.
        val magneticBearing = ((trueBearing - declination) % 360f + 360f) % 360f
        conversionResultText.text =
            "Azimute geográfico: ${decimal.format(trueBearing.toDouble())}°\n" +
            "Azimute magnético calculado: ${decimal.format(magneticBearing.toDouble())}°"
    }

    private fun updatePermissionState() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            statusText.text = "Permissão concedida. Toque para obter localização."
        } else {
            statusText.text = "A localização só será usada quando você solicitar."
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == permissionRequest) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startLocation()
            } else {
                statusText.text = "Sem localização, não é possível calcular a declinação local."
            }
        }
    }

    override fun onPause() {
        super.onPause()
        try { locationManager.removeUpdates(locationListener) } catch (_: Exception) {}
    }

    private fun makeText(value: String, size: Float, bold: Boolean): TextView =
        TextView(this).apply {
            text = value
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            setTextColor(Color.rgb(45, 50, 45))
            gravity = Gravity.CENTER
            if (bold) setTypeface(null, Typeface.BOLD)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    )
    private fun matchWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(8) }
}


/**
 * Mostrador visual: a seta representa somente o azimute digitado pelo usuário.
 * Não lê sensores nem determina automaticamente a orientação física do telefone.
 */
private class DirectionDialView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var declination: Float? = null
    private var referenceBearing: Float? = null

    fun setBearing(value: Float) {
        referenceBearing = value
        invalidate()
    }

    fun setDeclination(value: Float?) {
        declination = value
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = minOf(width, height).toFloat()
        val cx = width / 2f
        val cy = height / 2f
        val radius = side * 0.40f

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = side * 0.009f
        paint.color = Color.rgb(75, 95, 78)
        canvas.drawCircle(cx, cy, radius, paint)

        for (degree in 0 until 360 step 5) {
            val major = degree % 30 == 0
            val inner = radius - if (major) side * 0.075f else side * 0.035f
            val outer = radius - side * 0.012f
            val angle = Math.toRadians(degree.toDouble() - 90.0)
            paint.strokeWidth = if (major) side * 0.009f else side * 0.004f
            canvas.drawLine(
                cx + kotlin.math.cos(angle).toFloat() * inner,
                cy + kotlin.math.sin(angle).toFloat() * inner,
                cx + kotlin.math.cos(angle).toFloat() * outer,
                cy + kotlin.math.sin(angle).toFloat() * outer,
                paint
            )
        }

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = side * 0.075f
        val labels = listOf(
            Triple("N", 0.0, Color.rgb(175, 55, 45)),
            Triple("L", 90.0, Color.rgb(45, 65, 50)),
            Triple("S", 180.0, Color.rgb(45, 65, 50)),
            Triple("O", 270.0, Color.rgb(45, 65, 50))
        )
        for ((label, degrees, color) in labels) {
            val a = Math.toRadians(degrees - 90.0)
            paint.color = color
            canvas.drawText(
                label,
                cx + kotlin.math.cos(a).toFloat() * radius * 0.78f,
                cy + kotlin.math.sin(a).toFloat() * radius * 0.78f + paint.textSize * 0.34f,
                paint
            )
        }

        // Norte geográfico: zero grau, no topo.
        drawDirectionMarker(canvas, cx, cy, radius, 0f, Color.rgb(190, 55, 45))

        val localDeclination = declination
        if (localDeclination != null) {
            // O norte magnético tem azimute geográfico igual à declinação local.
            drawDirectionMarker(canvas, cx, cy, radius, localDeclination, Color.rgb(35, 115, 75))
        }
        val savedReference = referenceBearing
        if (savedReference != null) {
            drawDirectionMarker(canvas, cx, cy, radius, savedReference, Color.rgb(45, 90, 180))
        }

        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(50, 55, 50)
        canvas.drawCircle(cx, cy, side * 0.025f, paint)

        paint.textSize = side * 0.042f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        paint.color = Color.rgb(190, 55, 45)
        canvas.drawText("N geográfico", cx, cy + radius + side * 0.09f, paint)
        paint.color = if (localDeclination == null) Color.GRAY else Color.rgb(35, 115, 75)
        val magneticLabel = if (localDeclination == null) {
            "N magnético: aguardando localização"
        } else {
            "N magnético: \${"%.2f".format(java.util.Locale.US, localDeclination)}°"
        }
        canvas.drawText(magneticLabel, cx, cy + radius + side * 0.15f, paint)
        paint.color = if (savedReference == null) Color.GRAY else Color.rgb(45, 90, 180)
        val referenceLabel = if (savedReference == null) {
            "Referência: não definida"
        } else {
            "Referência salva: ${"%.1f".format(java.util.Locale.US, savedReference)}°"
        }
        canvas.drawText(referenceLabel, cx, cy + radius + side * 0.21f, paint)
    }

    private fun drawDirectionMarker(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        azimuth: Float,
        color: Int
    ) {
        canvas.save()
        canvas.rotate(azimuth, cx, cy)
        val marker = Path().apply {
            moveTo(cx, cy - radius * 0.78f)
            lineTo(cx - width * 0.035f, cy - radius * 0.60f)
            lineTo(cx + width * 0.035f, cy - radius * 0.60f)
            close()
        }
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawPath(marker, paint)
        canvas.restore()
    }
}
