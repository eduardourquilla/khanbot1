package com.indrive.auto

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {

    private val prefs by lazy { getSharedPreferences("cfg", Context.MODE_PRIVATE) }

    private val cBg = Color.parseColor("#0B0F14")
    private val cCard = Color.parseColor("#151B23")
    private val cCard2 = Color.parseColor("#1E2630")
    private val cStroke = Color.parseColor("#26303D")
    private val cText = Color.parseColor("#F8FAFC")
    private val cMuted = Color.parseColor("#94A3B8")
    private val cGreen = Color.parseColor("#22C55E")
    private val cAmber = Color.parseColor("#F59E0B")
    private val cBlue = Color.parseColor("#3B82F6")
    private val cRed = Color.parseColor("#EF4444")

    private lateinit var areasEt: EditText
    private lateinit var skipEt: EditText
    private lateinit var maxPickupKmEt: EditText
    private lateinit var maxPickupMinEt: EditText
    private lateinit var minFareEt: EditText
    private lateinit var minPerKmEt: EditText
    private lateinit var targetPerKmEt: EditText
    private lateinit var maxOffersEt: EditText
    private lateinit var expireMinEt: EditText
    private lateinit var penKmEt: EditText
    private lateinit var penMinEt: EditText
    private lateinit var acceptEt: EditText
    private lateinit var deepSw: Switch
    private lateinit var autoSw: Switch

    private lateinit var statusPill: TextView
    private lateinit var statReadTv: TextView
    private lateinit var statMatchTv: TextView
    private lateinit var statOfferTv: TextView
    private lateinit var statAccTv: TextView
    private lateinit var liveRankTv: TextView
    private lateinit var pauseBtn: Button
    private lateinit var contentPanel: LinearLayout
    private lateinit var tabPanelBtn: TextView
    private lateinit var tabRulesBtn: TextView
    private lateinit var tabAdvBtn: TextView

    private var currentTab = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = cBg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(cBg)
            setPadding(dp(14), dp(12), dp(14), dp(8))
        }

        root.addView(buildHeader())
        root.addView(buildStatusRow())
        root.addView(buildMetricsRow())
        root.addView(buildTabs())

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            isFillViewport = true
        }
        contentPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(90))
        }
        scroll.addView(contentPanel)
        root.addView(scroll)

        root.addView(buildBottomBar())

        setContentView(root)
        renderTab()
        startLiveUiUpdater()
    }

    private fun buildHeader(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(10))
        }
        val title = TextView(this).apply {
            text = "RideList SV"
            setTextColor(cText)
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
        }
        val sub = TextView(this).apply {
            text = "  Multi-viaje · Ranking · Ofertas"
            setTextColor(cGreen)
            textSize = 12f
        }
        row.addView(title)
        row.addView(sub)
        return row
    }

    private fun buildStatusRow(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(2), dp(10))
        }
        statusPill = TextView(this).apply {
            text = "● SERVICIO INACTIVO"
            setTextColor(cRed)
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = roundBg(Color.parseColor("#221A1A"), cRed, 20f, 1f)
        }
        val spacer = View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) }
        val accBtn = TextView(this).apply {
            text = "Abrir Accesibilidad ⚙"
            setTextColor(cText)
            textSize = 12f
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = roundBg(cCard2, cStroke, 10f, 1f)
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        row.addView(statusPill)
        row.addView(spacer)
        row.addView(accBtn)
        return row
    }

    private fun buildMetricsRow(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = roundBg(cCard, cStroke, 14f, 1f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        statReadTv = metricCell(card, "LEÍDOS", "0", cBlue)
        statMatchTv = metricCell(card, "COINCIDEN", "0", cGreen)
        statOfferTv = metricCell(card, "OFERTAS", "0", cAmber)
        statAccTv = metricCell(card, "ACEPTADOS", "0", cGreen)
        return card
    }

    private fun metricCell(parent: LinearLayout, label: String, value: String, color: Int): TextView {
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val v = TextView(this).apply {
            text = value; setTextColor(color); textSize = 18f; setTypeface(typeface, Typeface.BOLD)
        }
        val l = TextView(this).apply {
            text = label; setTextColor(cMuted); textSize = 10f
        }
        cell.addView(v)
        cell.addView(l)
        parent.addView(cell)
        return v
    }

    private fun buildTabs(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundBg(cCard, cStroke, 12f, 1f)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        tabPanelBtn = tabButton("Panel", 0, row)
        tabRulesBtn = tabButton("Reglas", 1, row)
        tabAdvBtn = tabButton("Avanzado", 2, row)
        return row
    }

    private fun tabButton(title: String, index: Int, parent: LinearLayout): TextView {
        val tv = TextView(this).apply {
            text = title
            gravity = Gravity.CENTER
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(8), 0, dp(8))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                currentTab = index
                renderTab()
            }
        }
        parent.addView(tv)
        return tv
    }

    private fun buildBottomBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(8), dp(2), dp(4))
        }
        pauseBtn = Button(this).apply {
            text = if (ListService.isPaused) "Reanudar" else "Pausar"
            setTextColor(cText)
            textSize = 13f
            background = roundBg(cCard2, cStroke, 12f, 1f)
            layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f).apply { rightMargin = dp(8) }
            setOnClickListener {
                ListService.isPaused = !ListService.isPaused
                text = if (ListService.isPaused) "Reanudar" else "Pausar"
                Toast.makeText(this@MainActivity, if (ListService.isPaused) "Bot pausado" else "Bot activo", Toast.LENGTH_SHORT).show()
            }
        }
        val save = Button(this).apply {
            text = "Guardar y aplicar"
            setTextColor(Color.BLACK)
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            background = roundBg(cAmber, null, 12f, 0f)
            layoutParams = LinearLayout.LayoutParams(0, dp(46), 1.4f)
            setOnClickListener {
                saveValues()
                Toast.makeText(this@MainActivity, "Reglas guardadas", Toast.LENGTH_SHORT).show()
                renderTab()
            }
        }
        bar.addView(pauseBtn)
        bar.addView(save)
        return bar
    }

    private fun renderTab() {
        styleTab(tabPanelBtn, currentTab == 0)
        styleTab(tabRulesBtn, currentTab == 1)
        styleTab(tabAdvBtn, currentTab == 2)

        contentPanel.removeAllViews()
        when (currentTab) {
            0 -> renderPanelTab()
            1 -> renderRulesTab()
            2 -> renderAdvancedTab()
        }
    }

    private fun styleTab(tv: TextView, active: Boolean) {
        if (active) {
            tv.setTextColor(Color.BLACK)
            tv.background = roundBg(cAmber, null, 9f, 0f)
        } else {
            tv.setTextColor(cMuted)
            tv.background = null
        }
    }

    private fun renderPanelTab() {
        val card = sectionCard("Ranking en vivo", "Mejor viaje detectado en la lista de inDrive")
        liveRankTv = TextView(this).apply {
            text = ListService.lastLog
            setTextColor(cText)
            textSize = 13f
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = roundBg(cCard2, cStroke, 10f, 1f)
            typeface = Typeface.MONOSPACE
        }
        card.addView(liveRankTv)
        contentPanel.addView(card)

        val info = sectionCard("Resumen rápido", "Reglas activas en este momento")
        info.addView(chipRow(listOf(
            "Zonas: ${prefs.getString("areas", "Apopa") ?: "Apopa"}",
            "Máx rec: ${prefs.getString("maxPickupKm", "5") ?: "5"} km / ${prefs.getString("maxPickupMin", "8") ?: "8"} min",
            "Mín tarifa: \$${prefs.getString("minFare", "3") ?: "3"}",
            "Objetivo: \$${prefs.getString("targetPerKm", "0.70") ?: "0.70"}/km",
            "Ofertas máx: ${prefs.getString("maxOffers", "3") ?: "3"}",
            "Auto: ${if (prefs.getBoolean("auto", false)) "ON" else "OFF"}"
        )))
        contentPanel.addView(info)
    }

    private fun renderRulesTab() {
        val c1 = sectionCard("Zonas y filtros", "Dónde recoger o dejar y qué omitir")
        areasEt = addInput(c1, "Zonas permitidas (coma)", prefs.getString("areas", "Apopa, Cruz Roja") ?: "Apopa, Cruz Roja", false)
        skipEt = addInput(c1, "Lugares a omitir (coma)", prefs.getString("skip", "") ?: "", false)
        maxPickupKmEt = addInput(c1, "Distancia máx. hasta recogida (km) — 0 sin límite", prefs.getString("maxPickupKm", "5") ?: "5", true)
        maxPickupMinEt = addInput(c1, "Tiempo máx. para recoger (min) — 0 sin límite", prefs.getString("maxPickupMin", "8") ?: "8", true)
        contentPanel.addView(c1)

        val c2 = sectionCard("Precios y ofertas", "Tarifas mínimas y cálculo de contraoferta")
        minFareEt = addInput(c2, "Tarifa mínima aceptable (\$)", prefs.getString("minFare", "3") ?: "3", true)
        minPerKmEt = addInput(c2, "Mínimo \$/km del viaje A→B — 0 sin límite", prefs.getString("minPerKm", "0") ?: "0", true)
        targetPerKmEt = addInput(c2, "Objetivo \$/km para contraoferta", prefs.getString("targetPerKm", "0.70") ?: "0.70", true)
        maxOffersEt = addInput(c2, "Máximo de ofertas por cliente+viaje", prefs.getString("maxOffers", "3") ?: "3", false)
        expireMinEt = addInput(c2, "Caducar registro de ofertas (min)", prefs.getString("expireMin", "20") ?: "20", false)
        contentPanel.addView(c2)
    }

    private fun renderAdvancedTab() {
        val c1 = sectionCard("Ranking", "Penalizaciones para elegir el mejor viaje")
        penKmEt = addInput(c1, "Penalización por km de recogida (\$)", prefs.getString("penKm", "0.30") ?: "0.30", true)
        penMinEt = addInput(c1, "Penalización por min de recogida (\$)", prefs.getString("penMin", "0.10") ?: "0.10", true)
        contentPanel.addView(c1)

        val c2 = sectionCard("Comportamiento", "Escaneo y acción automática")
        deepSw = addSwitch(c2, "Escaneo profundo (bajar/buscar más tarjetas)", prefs.getBoolean("deep", true))
        autoSw = addSwitch(c2, "Actuar automáticamente (apagado = solo ranking)", prefs.getBoolean("auto", false))
        acceptEt = addInput(c2, "Texto botón Aceptar", prefs.getString("accept", "Aceptar") ?: "Aceptar", false)
        contentPanel.addView(c2)

        val c3 = sectionCard("Registro de ofertas", "Reinicia los contadores de ofertas enviadas")
        val reset = Button(this).apply {
            text = "Borrar registro de ofertas"
            setTextColor(Color.WHITE)
            background = roundBg(cRed, null, 10f, 0f)
            setOnClickListener {
                prefs.edit().remove("offer_log").apply()
                Toast.makeText(this@MainActivity, "Registro borrado", Toast.LENGTH_SHORT).show()
            }
        }
        c3.addView(reset)
        contentPanel.addView(c3)
    }

    private fun sectionCard(title: String, subtitle: String): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = roundBg(cCard, cStroke, 14f, 1f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        val t = TextView(this).apply {
            text = title; setTextColor(cText); textSize = 15f; setTypeface(typeface, Typeface.BOLD)
        }
        val s = TextView(this).apply {
            text = subtitle; setTextColor(cMuted); textSize = 12f
            setPadding(0, dp(2), 0, dp(10))
        }
        card.addView(t)
        card.addView(s)
        return card
    }

    private fun addInput(parent: LinearLayout, label: String, value: String, decimal: Boolean): EditText {
        val lbl = TextView(this).apply {
            text = label
            setTextColor(cMuted)
            textSize = 12f
            setPadding(0, dp(8), 0, dp(4))
        }
        val et = EditText(this).apply {
            setText(value)
            setTextColor(cText)
            textSize = 14f
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundBg(cCard2, cStroke, 10f, 1f)
            inputType = if (decimal) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                        else InputType.TYPE_CLASS_TEXT
        }
        parent.addView(lbl)
        parent.addView(et)
        return et
    }

    private fun addSwitch(parent: LinearLayout, label: String, checked: Boolean): Switch {
        val sw = Switch(this).apply {
            text = label
            setTextColor(cText)
            textSize = 13f
            isChecked = checked
            setPadding(0, dp(8), 0, dp(8))
        }
        parent.addView(sw)
        return sw
    }

    private fun chipRow(chips: List<String>): View {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (c in chips) {
            val tv = TextView(this).apply {
                text = "• $c"
                setTextColor(cText)
                textSize = 13f
                setPadding(dp(8), dp(5), dp(8), dp(5))
                background = roundBg(cCard2, null, 8f, 0f)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
            }
            wrap.addView(tv)
        }
        return wrap
    }

    private fun roundBg(fill: Int, stroke: Int?, radiusDp: Float, strokeDp: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = dp(radiusDp.toInt()).toFloat()
            if (stroke != null && strokeDp > 0f) {
                setStroke(dp(strokeDp.toInt().coerceAtLeast(1)), stroke)
            }
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun saveValues() {
        prefs.edit()
            .putString("areas", areasEt?.text?.toString() ?: (prefs.getString("areas", "Apopa") ?: "Apopa"))
            .putString("skip", skipEt?.text?.toString() ?: (prefs.getString("skip", "") ?: ""))
            .putString("maxPickupKm", maxPickupKmEt?.text?.toString() ?: (prefs.getString("maxPickupKm", "5") ?: "5"))
            .putString("maxPickupMin", maxPickupMinEt?.text?.toString() ?: (prefs.getString("maxPickupMin", "8") ?: "8"))
            .putString("minFare", minFareEt?.text?.toString() ?: (prefs.getString("minFare", "3") ?: "3"))
            .putString("minPerKm", minPerKmEt?.text?.toString() ?: (prefs.getString("minPerKm", "0") ?: "0"))
            .putString("targetPerKm", targetPerKmEt?.text?.toString() ?: (prefs.getString("targetPerKm", "0.70") ?: "0.70"))
            .putString("maxOffers", maxOffersEt?.text?.toString() ?: (prefs.getString("maxOffers", "3") ?: "3"))
            .putString("expireMin", expireMinEt?.text?.toString() ?: (prefs.getString("expireMin", "20") ?: "20"))
            .putString("penKm", penKmEt?.text?.toString() ?: (prefs.getString("penKm", "0.30") ?: "0.30"))
            .putString("penMin", penMinEt?.text?.toString() ?: (prefs.getString("penMin", "0.10") ?: "0.10"))
            .putString("accept", acceptEt?.text?.toString() ?: (prefs.getString("accept", "Aceptar") ?: "Aceptar"))
            .putBoolean("deep", deepSw?.isChecked ?: prefs.getBoolean("deep", true))
            .putBoolean("auto", autoSw?.isChecked ?: prefs.getBoolean("auto", false))
            .apply()
    }

    private fun startLiveUiUpdater() {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        handler.post(object : Runnable {
            override fun run() {
                val enabled = ListService.isRunning
                statusPill.text = if (enabled) "● SERVICIO ACTIVO" else "● SERVICIO INACTIVO"
                statusPill.setTextColor(if (enabled) cGreen else cRed)
                statusPill.background = roundBg(
                    if (enabled) Color.parseColor("#12281C") else Color.parseColor("#221A1A"),
                    if (enabled) cGreen else cRed, 20f, 1f
                )

                statReadTv.text = ListService.statRead.toString()
                statMatchTv.text = ListService.statMatches.toString()
                statOfferTv.text = ListService.statOffers.toString()
                statAccTv.text = ListService.statAccepted.toString()

                if (::liveRankTv.isInitialized) {
                    liveRankTv.text = ListService.lastLog
                }

                handler.postDelayed(this, 700)
            }
        })
    }
}
