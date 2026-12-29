package com.indrive.auto

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONObject
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.ceil

data class Trip(
    val fare: Double,
    val pickupAddr: String,
    val pickupKm: Double,
    val dropAddr: String,
    val tripKm: Double,
    val client: String,
    val pickupMin: Double,
    val priceNode: AccessibilityNodeInfo
) {
    val key: String get() = norm("$client|$pickupAddr|$dropAddr")
    val perKm: Double get() = if (tripKm > 0) fare / tripKm else 0.0

    companion object {
        fun norm(s: String): String {
            val n = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            return n.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .replace(Regex("[^a-z0-9 ]"), " ")
                .replace(Regex("\\s+"), " ").trim()
        }
    }
}

class ListService : AccessibilityService() {

    companion object {
        @Volatile var lastLog: String = "Esperando lista de inDrive..."
        @Volatile var isRunning: Boolean = false
        @Volatile var isPaused: Boolean = false
        @Volatile var statRead: Int = 0
        @Volatile var statMatches: Int = 0
        @Volatile var statOffers: Int = 0
        @Volatile var statAccepted: Int = 0

        private const val TARGET_PKG = "sinet.startup.inDriver"
        private const val STAGE_NONE = 0
        private const val STAGE_OPENING_CARD = 1
        private const val STAGE_WAITING_DETAIL = 2
        private const val STAGE_TAPPED_OFFER = 3
        private const val STAGE_ENTERING_AMOUNT = 4
        private const val STAGE_CONFIRMING = 5
        private const val STAGE_GOING_BACK = 6
    }

    private val handler = Handler(Looper.getMainLooper())
    private var busyUntil = 0L

    private var pendingTrip: Trip? = null
    private var pendingOffer: Double? = null
    private var pendingSince = 0L
    private var pendingStage = STAGE_NONE

    private var scrollDir = 1
    private var scrollSteps = 0

    private val kmRegex = Regex("""^([0-9]+(?:[.,][0-9]+)?)\s*km$""", RegexOption.IGNORE_CASE)
    private val minRegex = Regex("""^([0-9]+(?:[.,][0-9]+)?)\s*min$""", RegexOption.IGNORE_CASE)
    private val priceRegex = Regex("""^\s*(?:\$|S\/\.?|₡|Q)\s*([0-9]+(?:[.,][0-9]+)?)\s*$""", RegexOption.IGNORE_CASE)

    private val tagsIgnorar = setOf(
        "precio justo", "moto", "auto", "promo", "taxi", "comodidad",
        "efectivo", "tarjeta", "nuevo", "viaje", "solicitud de viaje"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        handler.post(loop)
        lastLog = "Accesibilidad activa. Abre Solicitudes de viaje de inDrive."
    }

    override fun onDestroy() {
        isRunning = false
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No se usa: el servicio trabaja con su propio bucle (handler)
    }

    private val loop = object : Runnable {
        override fun run() {
            if (!isPaused) {
                try { tick() } catch (e: Exception) { lastLog = "Error: ${e.message}" }
            }
            handler.postDelayed(this, 900)
        }
    }

    private fun collect(root: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>) {
        out.add(root)
        for (i in 0 until root.childCount) {
            val c = root.getChild(i) ?: continue
            collect(c, out)
        }
    }

    private fun tap(node: AccessibilityNodeInfo) {
        val r = Rect(); node.getBoundsInScreen(r)
        if (r.width() <= 0) return
        val p = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, 80)).build()
        dispatchGesture(g, null, null)
    }

    private fun beep() {
        try {
            val uri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
            android.media.RingtoneManager.getRingtone(applicationContext, uri)?.play()
        } catch (_: Exception) {}
    }

    private fun loadOffers(prefs: android.content.SharedPreferences): MutableMap<String, Long> {
        val raw = prefs.getString("offer_log", "{}") ?: "{}"
        val map = mutableMapOf<String, Long>()
        try {
            val j = JSONObject(raw)
            val it = j.keys()
            while (it.hasNext()) {
                val k = it.next()
                val o = j.optJSONObject(k) ?: continue
                val count = o.optInt("count", 0)
                val last = o.optLong("last", 0L)
                map[k] = last * 1000 + count
            }
        } catch (_: Exception) {}
        return map
    }

    private fun saveOffers(prefs: android.content.SharedPreferences, map: Map<String, Long>) {
        val j = JSONObject()
        for ((k, v) in map) {
            val last = v / 1000
            val count = (v % 1000).toInt()
            val o = JSONObject()
            o.put("count", count)
            o.put("last", last)
            j.put(k, o)
        }
        prefs.edit().putString("offer_log", j.toString()).apply()
    }

    private fun offerCount(map: Map<String, Long>, key: String, expireMs: Long): Int {
        val v = map[key] ?: return 0
        val last = v / 1000
        val count = (v % 1000).toInt()
        return if (System.currentTimeMillis() - last > expireMs) 0 else count
    }

    private fun incOffer(map: MutableMap<String, Long>, key: String) {
        val v = map[key]
        val count = if (v == null) 1 else (v % 1000).toInt() + 1
        map[key] = System.currentTimeMillis() * 1000 + count
    }

    private fun tick() {
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg != TARGET_PKG) {
            lastLog = "Esperando inDrive (pantalla: $pkg)"; return
        }
        val prefs = getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val nodes = mutableListOf<AccessibilityNodeInfo>()
        collect(root, nodes)
        val now = System.currentTimeMillis()

        when (pendingStage) {
            STAGE_OPENING_CARD, STAGE_WAITING_DETAIL -> handleDetail(nodes, prefs, now)
            STAGE_TAPPED_OFFER, STAGE_ENTERING_AMOUNT, STAGE_CONFIRMING -> handleOfferFlow(nodes, prefs, now)
            STAGE_GOING_BACK -> {
                performGlobalAction(GLOBAL_ACTION_BACK)
                pendingStage = STAGE_NONE
                pendingTrip = null
                pendingOffer = null
                busyUntil = now + 1500
            }
            else -> {
                if (now < busyUntil) return
                handleList(nodes, prefs, now)
            }
        }
    }

    private fun handleDetail(nodes: List<AccessibilityNodeInfo>, prefs: android.content.SharedPreferences, now: Long) {
        val trip = pendingTrip ?: run { pendingStage = STAGE_NONE; return }
        val elapsed = now - pendingSince

        val acceptTxt = Trip.norm(prefs.getString("accept", "Aceptar") ?: "Aceptar")
        val acceptNode = nodes.firstOrNull {
            it.isVisibleToUser && Trip.norm(it.text?.toString() ?: "").startsWith(acceptTxt)
        }

        val targetPerKm = prefs.getString("targetPerKm", "0.70")?.toDoubleOrNull() ?: 0.70
        val targetFare = maxOf(trip.fare, roundUp05(trip.tripKm * targetPerKm))
        val shouldAccept = trip.fare >= targetFare - 0.01

        if (shouldAccept && acceptNode != null) {
            tap(acceptNode)
            if (acceptNode.isClickable) acceptNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            statAccepted++
            lastLog = "✅ ACEPTADO directo: ${trip.client} ${trip.pickupAddr}→${trip.dropAddr} \$${trip.fare}"
            beep()
            pendingStage = STAGE_GOING_BACK
            return
        }

        val offerNode = nodes.firstOrNull {
            it.isVisibleToUser && Trip.norm(it.text?.toString() ?: "").let { t ->
                t.contains("ofrecer") || t.contains("contraofert")
            }
        }

        if (offerNode != null && elapsed > 900) {
            pendingOffer = targetFare
            tap(offerNode)
            if (offerNode.isClickable) offerNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            pendingStage = STAGE_TAPPED_OFFER
            pendingSince = now
            lastLog = "💬 Tocar Ofrecer en ${trip.client}: objetivo \$${targetFare}"
            return
        }

        if (elapsed > 5000) {
            lastLog = "⚠️ Sin Aceptar/Ofrecer detectado, regresando..."
            pendingStage = STAGE_GOING_BACK
        }
    }

    private fun handleOfferFlow(nodes: List<AccessibilityNodeInfo>, prefs: android.content.SharedPreferences, now: Long) {
        val trip = pendingTrip ?: run { pendingStage = STAGE_GOING_BACK; return }
        val offer = pendingOffer ?: trip.fare
        val elapsed = now - pendingSince

        val editNode = nodes.firstOrNull { it.className?.toString()?.contains("EditText") == true && it.isVisibleToUser }

        if (editNode != null && pendingStage != STAGE_CONFIRMING) {
            val args = Bundle()
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, formatMoney(offer))
            editNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            pendingStage = STAGE_ENTERING_AMOUNT
            pendingSince = now
            lastLog = "✏️ Monto \$${formatMoney(offer)} escrito. Buscando enviar..."
            return
        }

        val sendNode = nodes.firstOrNull {
            it.isVisibleToUser && Trip.norm(it.text?.toString() ?: "").let { t ->
                t.contains("enviar") || t.contains("confirmar") || t == "ofrecer" || t.contains("hacer oferta")
            }
        }

        if (sendNode != null && (pendingStage == STAGE_ENTERING_AMOUNT || pendingStage == STAGE_CONFIRMING) && elapsed > 400) {
            tap(sendNode)
            if (sendNode.isClickable) sendNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)

            val map = loadOffers(prefs)
            incOffer(map, trip.key)
            saveOffers(prefs, map)
            statOffers++
            val c = offerCount(map, trip.key, (prefs.getString("expireMin", "20")?.toIntOrNull() ?: 20) * 60_000L)

            lastLog = "📤 OFERTA #$c enviada a ${trip.client} → \$${formatMoney(offer)} (${trip.pickupAddr}→${trip.dropAddr})"
            beep()
            pendingStage = STAGE_GOING_BACK
            return
        }

        if (elapsed > 5000) {
            lastLog = "⚠️ Flujo de oferta sin respuesta, regresando..."
            pendingStage = STAGE_GOING_BACK
        }
    }

    private fun handleList(nodes: List<AccessibilityNodeInfo>, prefs: android.content.SharedPreferences, now: Long) {
        val priceNodes = nodes.filter {
            priceRegex.matches(it.text?.toString() ?: "") && it.isVisibleToUser
        }.sortedBy { val r = Rect(); it.getBoundsInScreen(r); r.top }

        val kmNodes = nodes.filter {
            kmRegex.matches(it.text?.toString() ?: "") && it.isVisibleToUser
        }
        val minNodes = nodes.filter {
            minRegex.matches(it.text?.toString() ?: "") && it.isVisibleToUser
        }

        if (priceNodes.isEmpty()) {
            lastLog = "Sin tarjetas visibles. Baja la lista de inDrive."
            maybeScroll(nodes, prefs, now)
            return
        }

        val trips = mutableListOf<Trip>()
        for ((idx, pNode) in priceNodes.withIndex()) {
            val fare = priceRegex.find(pNode.text.toString().replace(",", "."))
                ?.groupValues?.get(1)?.toDoubleOrNull() ?: continue
            val pRect = Rect(); pNode.getBoundsInScreen(pRect)
            val nextTop = if (idx + 1 < priceNodes.size) {
                val nr = Rect(); priceNodes[idx + 1].getBoundsInScreen(nr); nr.top
            } else pRect.bottom + 900
            val cardTop = pRect.top - 60
            val cardBottom = nextTop - 10

            val cardKms = kmNodes.filter {
                val r = Rect(); it.getBoundsInScreen(r); r.centerY() in cardTop..cardBottom
            }.sortedBy { val r = Rect(); it.getBoundsInScreen(r); r.top }.take(2)
            if (cardKms.isEmpty()) continue

            val km1Rect = Rect(); cardKms[0].getBoundsInScreen(km1Rect)
            val pickupKm = kmRegex.find(cardKms[0].text.toString())?.groupValues?.get(1)
                ?.replace(",", ".")?.toDoubleOrNull() ?: 0.0
            var tripKm = 0.0
            var km2Rect: Rect? = null
            if (cardKms.size >= 2) {
                km2Rect = Rect(); cardKms[1].getBoundsInScreen(km2Rect)
                tripKm = kmRegex.find(cardKms[1].text.toString())?.groupValues?.get(1)
                    ?.replace(",", ".")?.toDoubleOrNull() ?: 0.0
            }

            val pickupMin = minNodes.filter {
                val r = Rect(); it.getBoundsInScreen(r); r.centerY() in cardTop..cardBottom
            }.minByOrNull { val r = Rect(); it.getBoundsInScreen(r); abs(r.centerY() - km1Rect.centerY()) }
                ?.let { minRegex.find(it.text.toString())?.groupValues?.get(1)?.replace(",", ".")?.toDoubleOrNull() } ?: 0.0

            fun extractAddr(kmRect: Rect, maxBottom: Int): String {
                val base = nodes.filter { n ->
                    val t = n.text?.toString()?.trim() ?: ""
                    if (t.length < 2 || kmRegex.matches(t) || priceRegex.matches(t) || minRegex.matches(t)) return@filter false
                    if (tagsIgnorar.any { tag -> Trip.norm(t) == Trip.norm(tag) }) return@filter false
                    if (t.contains("★") || t.contains("•") || Trip.norm(t).contains("min")) return@filter false
                    val r = Rect(); n.getBoundsInScreen(r)
                    abs(r.centerY() - kmRect.centerY()) < 60 && r.left < kmRect.left - 80
                }.minByOrNull { val r = Rect(); it.getBoundsInScreen(r); abs(r.centerY() - kmRect.centerY()) } ?: return "?"
                val baseRect = Rect(); base.getBoundsInScreen(baseRect)
                val parts = mutableListOf(base.text.toString().trim())
                val extra = nodes.filter { n ->
                    val t = n.text?.toString()?.trim() ?: ""
                    if (t.length < 2 || kmRegex.matches(t) || priceRegex.matches(t) || minRegex.matches(t)) return@filter false
                    if (tagsIgnorar.any { tag -> Trip.norm(t) == Trip.norm(tag) }) return@filter false
                    if (t.contains("★") || Trip.norm(t).contains("min")) return@filter false
                    val r = Rect(); n.getBoundsInScreen(r)
                    r.top >= baseRect.bottom - 5 && r.bottom <= minOf(baseRect.bottom + 90, maxBottom)
                        && abs(r.left - baseRect.left) < 45
                }.sortedBy { val r = Rect(); it.getBoundsInScreen(r); r.top }.map { it.text.toString().trim() }
                parts.addAll(extra)
                return parts.distinct().joinToString(" ")
            }

            val pickup = extractAddr(km1Rect, cardBottom)
            val drop = km2Rect?.let { extractAddr(it, cardBottom) } ?: "?"

            val clientNode = nodes.firstOrNull {
                val t = it.text?.toString() ?: ""
                t.contains("★") && it.isVisibleToUser
            }
            val client = clientNode?.text?.toString()?.substringBefore("★")?.trim() ?: "?"

            trips.add(Trip(fare, pickup, pickupKm, drop, tripKm, client, pickupMin, pNode))
        }

        if (trips.isEmpty()) {
            lastLog = "Leyendo lista... (no se reconocieron tarjetas)"
            maybeScroll(nodes, prefs, now)
            return
        }

        statRead += trips.size

        val areas = (prefs.getString("areas", "") ?: "").split(",").map { Trip.norm(it.trim()) }.filter { it.isNotEmpty() }
        val skips = (prefs.getString("skip", "") ?: "").split(",").map { Trip.norm(it.trim()) }.filter { it.isNotEmpty() }
        val maxPickupKm = prefs.getString("maxPickupKm", "5")?.toDoubleOrNull() ?: 5.0
        val maxPickupMin = prefs.getString("maxPickupMin", "8")?.toDoubleOrNull() ?: 8.0
        val minFare = prefs.getString("minFare", "3")?.toDoubleOrNull() ?: 3.0
        val minPerKm = prefs.getString("minPerKm", "0")?.toDoubleOrNull() ?: 0.0
        val penKm = prefs.getString("penKm", "0.30")?.toDoubleOrNull() ?: 0.30
        val penMin = prefs.getString("penMin", "0.10")?.toDoubleOrNull() ?: 0.10
        val maxOffers = prefs.getString("maxOffers", "3")?.toIntOrNull() ?: 3
        val expireMs = (prefs.getString("expireMin", "20")?.toIntOrNull() ?: 20) * 60_000L
        val auto = prefs.getBoolean("auto", false)

        val offerMap = loadOffers(prefs)

        data class Ranked(val trip: Trip, val score: Double, val ok: Boolean, val reason: String, val exhausted: Boolean)

        val ranked = trips.map { t ->
            val pn = Trip.norm(t.pickupAddr)
            val dn = Trip.norm(t.dropAddr)
            var ok = true
            var reason = "OK"
            if (maxPickupKm > 0 && t.pickupKm > maxPickupKm) { ok = false; reason = "Recogida ${t.pickupKm}km" }
            else if (maxPickupMin > 0 && t.pickupMin > maxPickupMin) { ok = false; reason = "Tarda ${t.pickupMin}min" }
            else if (t.fare < minFare) { ok = false; reason = "Tarifa \$${t.fare}" }
            else if (minPerKm > 0 && t.tripKm > 0 && t.perKm < minPerKm) { ok = false; reason = "\$${formatMoney(t.perKm)}/km" }
            else if (skips.any { pn.contains(it) || dn.contains(it) }) { ok = false; reason = "Omitir" }
            else if (areas.isNotEmpty()) {
                val okP = areas.any { pn.contains(it) }
                val okD = areas.any { dn.contains(it) }
                if (!okP && !okD) { ok = false; reason = "Fuera de zona" }
            }
            val cnt = offerCount(offerMap, t.key, expireMs)
            val exhausted = cnt >= maxOffers
            val score = t.fare - t.pickupKm * penKm - t.pickupMin * penMin + t.perKm * 1.0
            Ranked(t, score, ok, reason, exhausted)
        }.sortedByDescending { it.score }

        val best = ranked.firstOrNull { it.ok && !it.exhausted }
        if (best != null) statMatches++

        val bestLine = best?.let {
            val cnt = offerCount(offerMap, it.trip.key, expireMs)
            "🏆 Mejor: ${it.trip.client} | ${it.trip.pickupAddr}→${it.trip.dropAddr}\n\$${it.trip.fare} | rec ${it.trip.pickupKm}km/${it.trip.pickupMin}min | viaje ${it.trip.tripKm}km | \$${formatMoney(it.trip.perKm)}/km\nScore ${String.format("%.2f", it.score)} | Ofertas $cnt/$maxOffers"
        } ?: "Sin viajes válidos (o todos agotados)"

        lastLog = bestLine + "\n" + ranked.take(3).joinToString("\n") {
            "  • ${it.trip.client}: \$${it.trip.fare}, rec ${it.trip.pickupKm}km — ${if (it.ok) (if (it.exhausted) "AGOTADO" else "OK") else it.reason}"
        }

        if (!auto) return

        if (best == null) {
            maybeScroll(nodes, prefs, now)
            return
        }

        pendingTrip = best.trip
        pendingOffer = null
        pendingSince = now
        pendingStage = STAGE_OPENING_CARD
        busyUntil = now + 1500

        var clickNode: AccessibilityNodeInfo? = best.trip.priceNode
        var p = best.trip.priceNode.parent
        while (p != null) { if (p.isClickable) { clickNode = p; break }; p = p.parent }
        tap(clickNode ?: best.trip.priceNode)
        lastLog = "👉 Abriendo mejor viaje: ${best.trip.client} (\$${best.trip.fare})"
    beep()
    }

    private fun maybeScroll(nodes: List<AccessibilityNodeInfo>, prefs: android.content.SharedPreferences, now: Long) {
        if (!prefs.getBoolean("deep", true)) return
        val scrollNode = nodes.firstOrNull { it.isScrollable && it.isVisibleToUser } ?: return
        if (scrollSteps < 4 && scrollDir == 1) {
            scrollNode.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            scrollSteps++
        } else {
            scrollDir = -1
            scrollNode.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
            scrollSteps--
            if (scrollSteps <= 0) { scrollDir = 1; scrollSteps = 0 }
        }
        busyUntil = now + 700
    }

    private fun roundUp05(v: Double): Double = ceil(v * 2.0) / 2.0

    private fun formatMoney(v: Double): String =
        if (v % 1.0 == 0.0) v.toInt().toString() else String.format("%.2f", v)
}
