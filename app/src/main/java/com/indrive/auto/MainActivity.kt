package com.indrive.auto

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.*

class MainActivity : Activity() {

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
    private lateinit var deepCb: CheckBox
    private lateinit var autoCb: CheckBox
    private lateinit var acceptEt: EditText
    private lateinit var statusTv: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("cfg", Context.MODE_PRIVATE)

        val scroll = ScrollView(this)
        val ll = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 36, 36, 36)
            setBackgroundColor(Color.parseColor("#121212"))
        }
        scroll.addView(ll)

        fun label(t: String) = TextView(this).apply {
            text = t; setTextColor(Color.WHITE); textSize = 14f; setPadding(0, 16, 0, 4)
        }
        fun input(hint: String, def: String, dec: Boolean = true) = EditText(this).apply {
            this.hint = hint; setText(def); setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY); setBackgroundColor(Color.parseColor("#2A2A2A"))
            setPadding(14, 14, 14, 14)
            inputType = if (dec) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                        else InputType.TYPE_CLASS_NUMBER
        }

        ll.addView(TextView(this).apply {
            text = "RideList SV v2 — multi viaje"
            setTextColor(Color.parseColor("#00E676")); textSize = 20f; setPadding(0, 0, 0, 12)
        })

        ll.addView(label("Zonas permitidas (coma)"))
        areasEt = input("Apopa, Cruz Roja", prefs.getString("areas", "Apopa"), false)
        ll.addView(areasEt)

        ll.addView(label("Lugares a omitir (coma)"))
        skipEt = input("Opcional", prefs.getString("skip", ""), false)
        ll.addView(skipEt)

        ll.addView(label("Distancia máx. hasta recogida (km) — 0 sin límite"))
        maxPickupKmEt = input("5", prefs.getString("maxPickupKm", "5"))
        ll.addView(maxPickupKmEt)

        ll.addView(label("Tiempo máx. para recoger (min) — 0 sin límite"))
        maxPickupMinEt = input("8", prefs.getString("maxPickupMin", "8"))
        ll.addView(maxPickupMinEt)

        ll.addView(label("Tarifa mínima aceptable (\$)"))
        minFareEt = input("3", prefs.getString("minFare", "3"))
        ll.addView(minFareEt)

        ll.addView(label("Mínimo \$/km del viaje (A→B) — 0 sin límite"))
        minPerKmEt = input("0.40", prefs.getString("minPerKm", "0"))
        ll.addView(minPerKmEt)

        ll.addView(label("Objetivo \$/km para contraoferta"))
        targetPerKmEt = input("0.70", prefs.getString("targetPerKm", "0.70"))
        ll.addView(targetPerKmEt)

        ll.addView(label("Máximo de ofertas por cliente+viaje"))
        maxOffersEt = input("3", prefs.getString("maxOffers", "3"), false)
        ll.addView(maxOffersEt)

        ll.addView(label("Caducar registro de ofertas tras (min)"))
        expireMinEt = input("20", prefs.getString("expireMin", "20"), false)
        ll.addView(expireMinEt)

        ll.addView(label("Penalización por km de recogida (\$) en el ranking"))
        penKmEt = input("0.30", prefs.getString("penKm", "0.30"))
        ll.addView(penKmEt)

        ll.addView(label("Penalización por min de recogida (\$) en el ranking"))
        penMinEt = input("0.10", prefs.getString("penMin", "0.10"))
        ll.addView(penMinEt)

        deepCb = CheckBox(this).apply {
            text = "Escaneo profundo (bajar/buscar más tarjetas)"
            setTextColor(Color.WHITE); isChecked = prefs.getBoolean("deep", true)
        }
        ll.addView(deepCb)

        autoCb = CheckBox(this).apply {
            text = "Actuar automáticamente (apagado = solo ranking en pantalla)"
            setTextColor(Color.WHITE); isChecked = prefs.getBoolean("auto", false)
        }
        ll.addView(autoCb)

        ll.addView(label("Texto botón Aceptar"))
        acceptEt = input("Aceptar", prefs.getString("accept", "Aceptar"), false)
        ll.addView(acceptEt)

        val saveBtn = Button(this).apply {
            text = "Guardar reglas"
            setBackgroundColor(Color.parseColor("#FFC107")); setTextColor(Color.BLACK)
        }
        saveBtn.setOnClickListener {
            prefs.edit()
                .putString("areas", areasEt.text.toString())
                .putString("skip", skipEt.text.toString())
                .putString("maxPickupKm", maxPickupKmEt.text.toString())
                .putString("maxPickupMin", maxPickupMinEt.text.toString())
                .putString("minFare", minFareEt.text.toString())
                .putString("minPerKm", minPerKmEt.text.toString())
                .putString("targetPerKm", targetPerKmEt.text.toString())
                .putString("maxOffers", maxOffersEt.text.toString())
                .putString("expireMin", expireMinEt.text.toString())
                .putString("penKm", penKmEt.text.toString())
                .putString("penMin", penMinEt.text.toString())
                .putBoolean("deep", deepCb.isChecked)
                .putBoolean("auto", autoCb.isChecked)
                .putString("accept", acceptEt.text.toString())
                .apply()
            Toast.makeText(this, "Guardado", Toast.LENGTH_SHORT).show()
        }
        ll.addView(saveBtn)

        val resetBtn = Button(this).apply {
            text = "Borrar registro de ofertas"
            setBackgroundColor(Color.parseColor("#B71C1C")); setTextColor(Color.WHITE)
        }
        resetBtn.setOnClickListener {
            prefs.edit().remove("offer_log").apply()
            Toast.makeText(this, "Registro borrado", Toast.LENGTH_SHORT).show()
        }
        ll.addView(resetBtn)

        val accBtn = Button(this).apply {
            text = "1. Abrir Accesibilidad"
            setBackgroundColor(Color.parseColor("#2979FF")); setTextColor(Color.WHITE)
        }
        accBtn.setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        ll.addView(accBtn)

        ll.addView(label("Estado en vivo:"))
        statusTv = TextView(this).apply {
            setTextColor(Color.parseColor("#B0BEC5")); textSize = 13f
            setBackgroundColor(Color.parseColor("#1E1E1E")); setPadding(14, 14, 14, 14)
        }
        ll.addView(statusTv)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        statusTv.post(object : Runnable {
            override fun run() {
                statusTv.text = ListService.lastLog
                statusTv.postDelayed(this, 1000)
            }
        })
    }
}
