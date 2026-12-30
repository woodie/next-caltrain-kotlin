package com.netpress.nextcaltrain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

data class ServiceAlert(
    val trainIds: List<Int>,
    val stopIds: List<String>,
    val text: String,
    val periods: List<LongRange> = emptyList(), // epoch milliseconds
) {
    private fun isActive(nowMillis: Long): Boolean = periods.isEmpty() || periods.any { nowMillis in it }

    companion object {
        // The feed behind the Real-Time Alerts tab on caltrain.com.
        private val REMOTE_URL = URI("https://www.caltrain.com/gtfs/api/v1/servicealerts/Caltrain")

        // Fare and weather reminders are tagged with nearly every station.
        private val MOST_STATIONS = stationIds.size / 2

        // A station notice that names a train repeats that train's own alert.
        private val NAMES_TRAIN = Regex("""\btrains? \d""", RegexOption.IGNORE_CASE)

        // Fetches the alerts for a train or a station; throws on network/decode failure.
        suspend fun fetchFromNetwork(
            httpClient: ScheduleHttpClient = JdkHttpScheduleHttpClient(),
        ): List<ServiceAlert> = withContext(Dispatchers.IO) {
            val result = httpClient.get(REMOTE_URL)
            if (result.statusCode != 200) {
                throw ScheduleError("The server responded with status ${result.statusCode}.")
            }
            JSONArray(result.body).objects()
                .map { fromJson(it.getJSONObject("Alert")) }
                .filter { (it.trainIds.isNotEmpty() || it.stopIds.isNotEmpty()) && it.text.isNotEmpty() }
        }

        // What to show for the selected trip: every active alert for its trains or origin, or "" if there are none.
        fun text(
            alerts: List<ServiceAlert>,
            trip: Trip?,
            swapped: Boolean,
            nowMillis: Long = System.currentTimeMillis(),
        ): String {
            // Train numbers repeat every day, and alerts are only about today.
            if (trip == null || trip.isFuture || swapped) return ""
            val originIds = stationIds[trip.legs.first().station].orEmpty()
            return alerts
                .filter { it.isActive(nowMillis) }
                .filter { alert ->
                    trip.legs.any { it.trainId in alert.trainIds } || originIds.any { it in alert.stopIds }
                }
                .map { it.text }
                .distinct()
                .joinToString(" • ")
        }

        private fun fromJson(alert: JSONObject): ServiceAlert {
            val entities = alert.optJSONArray("InformedEntity").objects()
            // "CT:805" is train 805.
            val trainIds = entities.mapNotNull { entity ->
                entity.optJSONObject("Trip")?.optString("TripId")?.substringAfterLast(":")?.toIntOrNull()
            }
            val stopIds = entities.map { it.optString("StopId") }.filter { it.isNotEmpty() }
            val text = english(alert, "HeaderText").ifEmpty { english(alert, "DescriptionText") }
            val isForStation =
                trainIds.isEmpty() && stopIds.size <= MOST_STATIONS && !NAMES_TRAIN.containsMatchIn(text)
            return ServiceAlert(
                trainIds = trainIds,
                stopIds = if (isForStation) stopIds else emptyList(),
                text = text,
                periods = alert.optJSONArray("ActivePeriod").objects().map { period ->
                    val start = if (period.has("Start")) period.getLong("Start") * 1000 else Long.MIN_VALUE
                    val end = if (period.has("End")) period.getLong("End") * 1000 else Long.MAX_VALUE
                    start until end
                },
            )
        }

        private fun english(alert: JSONObject, key: String): String =
            alert.optJSONObject(key)?.optJSONArray("Translation").objects()
                .firstOrNull { it.optString("Language") == "en" }
                ?.optString("Text").orEmpty().trim()

        private fun JSONArray?.objects(): List<JSONObject> =
            if (this == null) emptyList() else List(length()) { getJSONObject(it) }
    }
}
