package io.github.uuapi.sporteditor.health

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * T6: writes today's virtual step total into Android Health Connect so the system health
 * dashboard and other Health Connect readers see the same numbers as the hooked apps.
 *
 * Strategy (mirrors StepShift):
 *  - delete our previous records before inserting fresh ones so re-applying never double counts;
 *  - one StepsRecord is capped at 1,000,000 steps by Health Connect, larger totals are chunked
 *    across today's time span;
 *  - record ids we created are persisted in app-private SharedPreferences.
 */
class HealthConnectWriter private constructor() {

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
     * Replaces our Health Connect step records with a single day's [totalSteps] (today 00:00 → now).
     * Returns true on success, including when the client is unavailable? No: false when unavailable.
     */
    suspend fun applySteps(context: Context, totalSteps: Long): Boolean {
        val client = clientOrNull(context) ?: return false
        val prefs = prefs(context)
        return try {
            deleteOwnRecords(client, prefs)
            if (totalSteps <= 0L) {
                true
            } else {
                val zone = ZoneId.systemDefault()
                val now = Instant.now()
                val startOfToday = LocalDate.now(zone).atStartOfDay(zone).toInstant()
                val chunks = mutableListOf<Long>()
                var remaining = totalSteps
                while (remaining > MAX_STEPS_PER_RECORD) {
                    chunks += MAX_STEPS_PER_RECORD
                    remaining -= MAX_STEPS_PER_RECORD
                }
                if (remaining > 0L) chunks += remaining

                val spanMillis = (now.toEpochMilli() - startOfToday.toEpochMilli()).coerceAtLeast(1L)
                val records = chunks.mapIndexed { index, count ->
                    val chunkStart = startOfToday.toEpochMilli() + spanMillis * index / chunks.size
                    val chunkEnd = startOfToday.toEpochMilli() + spanMillis * (index + 1) / chunks.size
                    StepsRecord(
                        startTime = Instant.ofEpochMilli(chunkStart),
                        startZoneOffset = null,
                        endTime = Instant.ofEpochMilli(chunkEnd),
                        endZoneOffset = null,
                        count = count,
                        metadata = Metadata.manualEntry(),
                    )
                }
                val response = client.insertRecords(records)
                prefs.edit()
                    .putString(KEY_RECORD_IDS, response.recordIdsList.joinToString(","))
                    .apply()
                Log.i(TAG, "Wrote $totalSteps steps in ${records.size} record(s)")
                true
            }
        } catch (e: Exception) {
            Log.w(TAG, "applySteps failed", e)
            false
        }
    }

    /** Removes every StepsRecord this app has written. */
    suspend fun clearSteps(context: Context): Boolean {
        val client = clientOrNull(context) ?: return false
        return try {
            deleteOwnRecords(client, prefs(context))
            true
        } catch (e: Exception) {
            Log.w(TAG, "clearSteps failed", e)
            false
        }
    }

    private suspend fun deleteOwnRecords(client: HealthConnectClient, prefs: SharedPreferences) {
        val ids = prefs.getString(KEY_RECORD_IDS, "")?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
        if (ids.isNotEmpty()) {
            client.deleteRecords(StepsRecord::class, recordIdsList = ids, clientRecordIdsList = emptyList())
        }
        prefs.edit().remove(KEY_RECORD_IDS).apply()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val TAG = "SportEditorHealth"
        private const val PREFS_NAME = "sporteditor_health_connect"
        private const val KEY_RECORD_IDS = "hc_step_record_ids"
        private const val MAX_STEPS_PER_RECORD = 1_000_000L

        val instance: HealthConnectWriter by lazy { HealthConnectWriter() }
    }
}
