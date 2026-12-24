package com.frostcoregames.shiftpay.analytics

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.frostcoregames.shiftpay.BuildConfig
import com.frostcoregames.shiftpay.domain.*
import com.frostcoregames.shiftpay.trucker.*
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import java.util.UUID

/**
 * Anonymous, opt-in usage stats.
 *
 * Collected ONLY after the user explicitly agrees on the consent screen:
 *  - random anonymous ID (generated on device, not linked to any account)
 *  - region, country (chosen by the user), language, age range
 *  - pay mode, distance unit, driving-time rule set, currency
 *  - weekly aggregates: km bucket, driving-hours bucket, earnings bucket, trip count bucket
 *
 * Never collected: name, email, phone, GPS/exact location, route or place names,
 * load numbers, notes, exact earnings, advertising ID.
 *
 * If Firebase is not configured (no google-services.json at build time), events are
 * queued locally (max 60) and uploaded later once Firebase is available and consent is on.
 */
object AnonymousStats {
    private const val TAG = "AnonymousStats"
    private const val QUEUE_FILE = "shiftpay_stats_queue.json"
    private const val MAX_QUEUE = 60

    fun firebaseAvailable(context: Context): Boolean {
        if (!BuildConfig.FIREBASE_CONFIGURED) return false
        return try {
            FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null
        } catch (e: Exception) {
            false
        }
    }

    fun newAnonymousId(): String = UUID.randomUUID().toString()

    /** Bucket helpers keep values coarse so individuals can't be singled out. */
    fun kmBucket(km: Double): String = when {
        km <= 0.0 -> "0"
        km < 500 -> "1-499"
        km < 1000 -> "500-999"
        km < 2000 -> "1000-1999"
        km < 3000 -> "2000-2999"
        km < 5000 -> "3000-4999"
        else -> "5000+"
    }

    fun hoursBucket(minutes: Int): String {
        val h = minutes / 60.0
        return when {
            h <= 0.0 -> "0"
            h < 10 -> "1-9"
            h < 20 -> "10-19"
            h < 30 -> "20-29"
            h < 40 -> "30-39"
            h < 56 -> "40-55"
            else -> "56+"
        }
    }

    fun earningsBucket(cents: Long): String {
        val v = cents / 100.0
        return when {
            v <= 0.0 -> "0"
            v < 250 -> "1-249"
            v < 500 -> "250-499"
            v < 1000 -> "500-999"
            v < 1500 -> "1000-1499"
            v < 2500 -> "1500-2499"
            v < 5000 -> "2500-4999"
            else -> "5000+"
        }
    }

    fun countBucket(n: Int): String = when {
        n <= 0 -> "0"
        n <= 2 -> "1-2"
        n <= 5 -> "3-5"
        n <= 10 -> "6-10"
        else -> "11+"
    }

    fun profilePayload(state: AppStateData, language: String): JSONObject {
        val t = state.trucker
        return JSONObject().apply {
            put("type", "profile")
            put("anonId", state.profile.anonymousId)
            put("appVersion", BuildConfig.VERSION_NAME)
            put("mode", t.mode.name)
            put("region", t.settings.region.name)
            put("country", state.profile.countryCode)
            put("language", language)
            put("ageRange", state.profile.ageRange?.name ?: "UNKNOWN")
            put("payMode", t.settings.payMode.name)
            put("distanceUnit", t.settings.distanceUnit.name)
            put("ruleSet", t.settings.ruleSet.name)
            put("currency", state.currencyCode)
            put("truckType", t.settings.activeTruckType()?.name ?: "NOT_SET")
            put("vehicleCount", t.settings.vehicles.size)
            put("updatedAt", System.currentTimeMillis())
        }
    }

    /** Aggregated stats for the previous ISO week. */
    fun weeklyPayload(state: AppStateData, language: String, nowMs: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Pair<String, JSONObject>? {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val prevMonday = thisMonday.minusWeeks(1)
        val startMs = prevMonday.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMs = thisMonday.atStartOfDay(zone).toInstant().toEpochMilli() - 1
        val wf = WeekFields.ISO
        val weekKey = String.format(Locale.US, "%d-W%02d", prevMonday.get(wf.weekBasedYear()), prevMonday.get(wf.weekOfWeekBasedYear()))
        if (state.profile.lastWeeklyStatsSentWeek.isNotBlank() && state.profile.lastWeeklyStatsSentWeek >= weekKey) return null

        val t = state.trucker
        val trips = t.trips.filter { it.startEpochMillis in startMs..endMs }
        val shifts = state.shifts.filter { it.startEpochMillis in startMs..endMs }
        if (trips.isEmpty() && shifts.isEmpty()) return weekKey to JSONObject()

        val summary = TruckerPayCalculator.summarizePeriod(t.trips, t.expenses, t.driveSegments, t.settings, startMs, endMs, nowMs)
        val shiftBreakdowns = PayCalculator.calculateAllShifts(state.shifts, { id -> state.jobFor(id) }, zone)
        val shiftPay = shifts.sumOf { shiftBreakdowns[it.id]?.totalPayCents ?: 0L }
        val shiftMinutes = shifts.sumOf { shiftBreakdowns[it.id]?.totalWorkedMinutes ?: 0 }

        val payload = JSONObject().apply {
            put("type", "weekly")
            put("anonId", state.profile.anonymousId)
            put("week", weekKey)
            put("appVersion", BuildConfig.VERSION_NAME)
            put("mode", t.mode.name)
            put("region", t.settings.region.name)
            put("country", state.profile.countryCode)
            put("language", language)
            put("ageRange", state.profile.ageRange?.name ?: "UNKNOWN")
            put("payMode", t.settings.payMode.name)
            put("distanceUnit", t.settings.distanceUnit.name)
            put("ruleSet", t.settings.ruleSet.name)
            put("currency", state.currencyCode)
            put("truckType", t.settings.activeTruckType()?.name ?: "NOT_SET")
            put("kmBucket", kmBucket(summary.distanceKm))
            put("drivingHoursBucket", hoursBucket(summary.drivingMinutes + shiftMinutes))
            put("earningsBucket", earningsBucket(summary.grossCents + shiftPay))
            put("tripCountBucket", countBucket(trips.size + shifts.size))
        }
        return weekKey to payload
    }

    fun enqueue(context: Context, payload: JSONObject) {
        try {
            val f = File(context.filesDir, QUEUE_FILE)
            val arr = if (f.exists()) org.json.JSONArray(f.readText()) else org.json.JSONArray()
            arr.put(payload)
            val trimmed = org.json.JSONArray()
            val start = (arr.length() - MAX_QUEUE).coerceAtLeast(0)
            for (i in start until arr.length()) trimmed.put(arr.get(i))
            f.writeText(trimmed.toString())
        } catch (e: Exception) {
            Log.w(TAG, "queue write failed")
        }
    }

    fun clearQueue(context: Context) {
        File(context.filesDir, QUEUE_FILE).delete()
    }

    /** Sends one payload to Firestore + Analytics if possible; otherwise queues it. */
    fun sendOrQueue(context: Context, payload: JSONObject) {
        if (payload.length() == 0) return
        if (!firebaseAvailable(context)) {
            enqueue(context, payload)
            return
        }
        upload(context, payload) { ok -> if (!ok) enqueue(context, payload) }
    }

    fun flushQueue(context: Context) {
        if (!firebaseAvailable(context)) return
        val f = File(context.filesDir, QUEUE_FILE)
        if (!f.exists()) return
        try {
            val arr = org.json.JSONArray(f.readText())
            f.delete()
            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i)
                upload(context, p) { ok -> if (!ok) enqueue(context, p) }
            }
        } catch (_: Exception) {
        }
    }

    private fun upload(context: Context, payload: JSONObject, done: (Boolean) -> Unit) {
        try {
            val type = payload.optString("type", "event")
            val anon = payload.optString("anonId", "")
            if (anon.isEmpty()) { done(false); return }
            val map = HashMap<String, Any>()
            payload.keys().forEach { k -> map[k] = payload.get(k) }
            val db = FirebaseFirestore.getInstance()
            val docId = if (type == "weekly") anon + "_" + payload.optString("week") else anon
            val collection = if (type == "weekly") "weekly_stats" else "driver_profiles"
            db.collection(collection).document(docId).set(map, SetOptions.merge())
                .addOnSuccessListener { done(true) }
                .addOnFailureListener { done(false) }

            val bundle = Bundle()
            payload.keys().forEach { k ->
                if (k != "anonId" && k != "updatedAt") bundle.putString(k, payload.get(k).toString().take(36))
            }
            FirebaseAnalytics.getInstance(context).logEvent("shiftpay_" + type, bundle)
        } catch (e: Exception) {
            done(false)
        }
    }

    /** Turns Analytics collection on/off with the consent choice. */
    fun applyAnalyticsConsent(context: Context, granted: Boolean) {
        if (!firebaseAvailable(context)) return
        try {
            FirebaseAnalytics.getInstance(context).setAnalyticsCollectionEnabled(granted)
        } catch (_: Exception) {
        }
    }

    /** Best-effort deletion of this anonymous ID's documents when the user withdraws consent. */
    fun deleteRemote(context: Context, anonymousId: String, done: () -> Unit = {}) {
        if (anonymousId.isEmpty() || !firebaseAvailable(context)) { done(); return }
        try {
            val db = FirebaseFirestore.getInstance()
            db.collection("driver_profiles").document(anonymousId).delete()
            // Weekly docs are keyed by anonId_week; delete the recent ones we could have written
            val zone = ZoneId.systemDefault()
            var monday = java.time.LocalDate.now(zone).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val wf = WeekFields.ISO
            repeat(60) {
                val key = String.format(Locale.US, "%d-W%02d", monday.get(wf.weekBasedYear()), monday.get(wf.weekOfWeekBasedYear()))
                db.collection("weekly_stats").document(anonymousId + "_" + key).delete()
                monday = monday.minusWeeks(1)
            }
        } catch (_: Exception) {
        }
        done()
    }
}
