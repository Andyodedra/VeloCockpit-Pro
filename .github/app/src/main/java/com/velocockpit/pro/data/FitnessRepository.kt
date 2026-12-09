package com.velocockpit.pro.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.temporal.ChronoUnit

class FitnessRepository(context: Context) {
    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    suspend fun getLatestHeartRate(): Long {
        return try {
            val end = Instant.now()
            val start = end.minus(15, ChronoUnit.MINUTES)
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = HeartRateRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end)
                )
            )
            response.records.lastOrNull()?.samples?.lastOrNull()?.beatsPerMinute ?: 0L
        } catch (e: Exception) {
            0L
        }
    }

    suspend fun getTodayCalories(): Int {
        return try {
            val end = Instant.now()
            val start = end.truncatedTo(ChronoUnit.DAYS)
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = ActiveCaloriesBurnedRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end)
                )
            )
            response.records.sumOf { it.energy.inKilocalories }.toInt()
        } catch (e: Exception) {
            0
        }
    }
}
