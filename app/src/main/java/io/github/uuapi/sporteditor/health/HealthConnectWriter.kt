package io.github.uuapi.sporteditor.health

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import io.github.uuapi.sporteditor.core.HealthSessionPlanner
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepEngine
import io.github.uuapi.sporteditor.core.StepMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject

/**
 * T6: writes today's virtual step total into Android Health Connect so the system health
 * dashboard and other Health Connect readers see the same numbers as the hooked apps.
 *
 * Strategy (v1.2.0):
 *  - delete our previous records before inserting fresh ones so re-applying never double counts
 *    (identified both by persisted record ids and by deterministic `clientRecordId`s, so records
 *    survive even a cleared app data directory);
 *  - the total is split into several realistic daytime sessions by [HealthSessionPlanner]
 *    (plausible pace, rest gaps, never reaching into the future) instead of one huge
 *    `00:00 -> now` record; each record stays within Health Connect's 1,000,000 step limit;
 *  - after inserting, today's total is read back with `StepsRecord.COUNT_TOTAL` so the UI can
 *    confirm what other apps will actually see.
 */
class HealthConnectWriter private constructor() {

    /** Result of one apply/clear operation, including the read-back total when available. */
    data class WriteOutcome(
        val ok: Boolean,
        val written: Long = 0L,
        val readBack: Long? = null,
        val sessions: Int = 0,
    )

    fun clientOrNull(context: Context): HealthConnectClient? = runCatching {
        if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
            HealthConnectClient.getOrCreate(context)
        } else {
            null
        }
    }.getOrNull()

    suspend fun hasWritePermission(context: Context): Boolean {
        val client = clientOrNull(context) ?: return false
        return runCatching {
            client.permissionController.getGrantedPermissions()
                .contains(HealthPermission.getWritePermission(StepsRecord::class))
        }.getOrDefault(false)
    }

    /**
     * Replaces our Health Connect step records with one day's worth of sessions totalling
     * [totalSteps]. Returns a [WriteOutcome] with the read-back daily total.
     */
    suspend fun applySteps(context: Context, totalSteps: Long): WriteOutcome {
        val client = clientOrNull(context) ?: return WriteOutcome(ok = false)
        val prefs = prefs(context)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        return try {
            val previousPlan = loadPlan(prefs, today)
            deleteOwnRecords(client, prefs)
            if (totalSteps <= 0L) {
                clearPlan(prefs)
                WriteOutcome(ok = true, written = 0L, readBack = readTodayTotal(context), sessions = 0)
            } else {
                val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
                val now = Instant.now().toEpochMilli()
                val planned = HealthSessionPlanner.plan(totalSteps, dayStart, now)
                if (planned.isEmpty()) {
                    restorePlan(client, prefs, today, previousPlan)
                    WriteOutcome(ok = false)
                } else {
                    val records = planned.mapIndexed { index, session ->
                        StepsRecord(
                            startTime = Instant.ofEpochMilli(session.startMillis),
                            startZoneOffset = null,
                            endTime = Instant.ofEpochMilli(session.endMillis),
                            endZoneOffset = null,
                            count = session.count,
                            metadata = Metadata.manualEntry(clientRecordId = clientId(today, index)),
                        )
                    }
                    val response = try {
                        client.insertRecords(records)
                    } catch (e: Exception) {
                        // Old records were already removed: put the last known plan back so a
                        // transient insert failure does not wipe today's export.
                        Log.w(TAG, "insertRecords failed; restoring previous plan", e)
                        restorePlan(client, prefs, today, previousPlan)
                        throw e
                    }
                    prefs.edit {
                        putString(KEY_RECORD_IDS, response.recordIdsList.joinToString(","))
                        putString(KEY_LAST_PLAN, encodeHealthPlan(today, planned))
                    }
                    val readBack = readTodayTotal(context)
                    Log.i(
                        TAG,
                        "Wrote $totalSteps steps in ${records.size} session(s), readBack=$readBack",
                    )
                    WriteOutcome(ok = true, written = totalSteps, readBack = readBack, sessions = records.size)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "applySteps failed", e)
            WriteOutcome(ok = false)
        }
    }

    /** Reads today's total visible in Health Connect (all writers), or null when unavailable. */
    suspend fun readTodayTotal(context: Context): Long? {
        val client = clientOrNull(context) ?: return null
        return runCatching {
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val start = today.atStartOfDay(zone).toInstant()
            val end = today.plusDays(1).atStartOfDay(zone).toInstant()
            val response = client.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                ),
            )
            response[StepsRecord.COUNT_TOTAL]
        }.getOrNull()
    }

    /** Removes every StepsRecord this app has written. */
    suspend fun clearSteps(context: Context): Boolean {
        val client = clientOrNull(context) ?: return false
        val prefs = prefs(context)
        return try {
            deleteOwnRecords(client, prefs)
            clearPlan(prefs)
            true
        } catch (e: Exception) {
            Log.w(TAG, "clearSteps failed", e)
            false
        }
    }

    private suspend fun deleteOwnRecords(client: HealthConnectClient, prefs: SharedPreferences) {
        val stored = prefs.getString(KEY_RECORD_IDS, "")?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
        // Also sweep the deterministic client ids of today and yesterday in case app data was cleared.
        val today = LocalDate.now()
        val clientIds = buildList {
            for (day in listOf(today.minusDays(1), today)) {
                for (index in 0 until MAX_SESSIONS) add(clientId(day, index))
            }
        }
        // Let failures propagate: callers must abort before inserting instead of silently
        // leaving the old records in place (which would double-count) or dropping their ids.
        client.deleteRecords(
            StepsRecord::class,
            recordIdsList = stored,
            clientRecordIdsList = clientIds,
        )
        prefs.edit { remove(KEY_RECORD_IDS) }
    }

    private suspend fun restorePlan(
        client: HealthConnectClient,
        prefs: SharedPreferences,
        day: LocalDate,
        sessions: List<HealthSessionPlanner.Session>?,
    ) {
        if (sessions.isNullOrEmpty()) return
        runCatching {
            val records = sessions.mapIndexed { index, session ->
                StepsRecord(
                    startTime = Instant.ofEpochMilli(session.startMillis),
                    startZoneOffset = null,
                    endTime = Instant.ofEpochMilli(session.endMillis),
                    endZoneOffset = null,
                    count = session.count,
                    metadata = Metadata.manualEntry(clientRecordId = clientId(day, index)),
                )
            }
            val response = client.insertRecords(records)
            prefs.edit { putString(KEY_RECORD_IDS, response.recordIdsList.joinToString(",")) }
        }.onFailure { Log.w(TAG, "restore previous plan failed", it) }
    }

    private fun loadPlan(prefs: SharedPreferences, day: LocalDate): List<HealthSessionPlanner.Session>? =
        decodeHealthPlan(prefs.getString(KEY_LAST_PLAN, null), day)

    private fun clearPlan(prefs: SharedPreferences) {
        prefs.edit { remove(KEY_LAST_PLAN) }
    }

    private fun clientId(day: LocalDate, index: Int): String = "sporteditor-${day.toEpochDay()}-$index"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val TAG = "SportEditorHealth"
        private const val PREFS_NAME = "sporteditor_health_connect"
        private const val KEY_RECORD_IDS = "hc_step_record_ids"
        private const val KEY_LAST_PLAN = "hc_step_last_plan"
        private const val MAX_SESSIONS = 32

        val instance: HealthConnectWriter by lazy { HealthConnectWriter() }

        /**
         * Today's export target derived from the default step config: fixed mode uses `m`,
         * otherwise the daily budget plus the deterministic daily jitter (so the total is not a
         * suspicious round number and matches what the simulated step engine would report).
         */
        fun targetSteps(config: StepConfig, epochDay: Long = LocalDate.now().toEpochDay()): Long {
            val c = config.normalized()
            return if (c.mode == StepMode.REPLACE) {
                c.m.toLong()
            } else {
                (c.dailyLimit + StepEngine.dailyJitter(c.jitter, epochDay, "health")).toLong()
            }
        }
    }
}

/** Serialises the last successfully written plan so a failed re-apply can restore it. */
internal fun encodeHealthPlan(day: LocalDate, sessions: List<HealthSessionPlanner.Session>): String {
    val array = JSONArray()
    for (session in sessions) {
        array.put(
            JSONObject()
                .put("s", session.startMillis)
                .put("e", session.endMillis)
                .put("c", session.count),
        )
    }
    return JSONObject().put("day", day.toEpochDay()).put("sessions", array).toString()
}

/** Parses a stored plan only when it belongs to [day]; malformed or stale data returns null. */
internal fun decodeHealthPlan(raw: String?, day: LocalDate): List<HealthSessionPlanner.Session>? {
    if (raw.isNullOrBlank()) return null
    return try {
        val root = JSONObject(raw)
        if (root.optLong("day") != day.toEpochDay()) return null
        val array = root.optJSONArray("sessions") ?: return null
        val sessions = ArrayList<HealthSessionPlanner.Session>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            sessions += HealthSessionPlanner.Session(
                startMillis = item.optLong("s"),
                endMillis = item.optLong("e"),
                count = item.optLong("c"),
            )
        }
        sessions.takeIf { it.isNotEmpty() }
    } catch (e: Exception) {
        null
    }
}
