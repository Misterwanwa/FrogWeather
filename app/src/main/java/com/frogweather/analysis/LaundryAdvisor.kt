package com.frogweather.analysis

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

enum class LaundryVerdict(val badge: String) {
    GOOD("Ja, aufhängen"),
    CAUTION("Bedingt"),
    AVOID("Lieber drinnen")
}

data class LaundryAdvice(
    val verdict: LaundryVerdict,
    val estimatedDryHours: Int?,
    val headline: String,
    val detail: String,
    val avgTempC: Double,
    val avgHumidityPct: Int,
    val maxPrecipProb: Int,
    val firstRainTimeLabel: String?
)

object LaundryAdvisor {

    private const val MAX_WINDOW_HOURS = 36

    fun evaluateFromNow(
        hourlyPoints: List<HourlyWeatherPoint>,
        nowMillis: Long = System.currentTimeMillis(),
        utcOffsetSeconds: Int = 0,
        fallbackTempC: Double? = null,
        fallbackHumidityPct: Int? = null,
        fallbackWindMs: Double? = null,
        fallbackRainMm: Double? = null
    ): LaundryAdvice {
        val futureHours = hourlyPoints
            .filter { it.epochMillis >= nowMillis - 1_800_000L }
            .sortedBy { it.epochMillis }
            .distinctBy { it.epochMillis }
            .take(MAX_WINDOW_HOURS)

        if (futureHours.isEmpty()) {
            return evaluateFallback(
                tempC = fallbackTempC ?: 15.0,
                humidityPct = fallbackHumidityPct ?: 65,
                windKmh = (fallbackWindMs ?: 2.0) * 3.6,
                rainMm = fallbackRainMm ?: 0.0
            )
        }

        val zoneOffset = runCatching { ZoneOffset.ofTotalSeconds(utcOffsetSeconds) }.getOrDefault(ZoneOffset.UTC)
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMAN)

        var driedPct = 0.0
        var dryHoursNeeded: Int? = null
        var firstRainIndex: Int? = null
        var firstRainTimeLabel: String? = null
        var firstRainProb = 0

        for ((index, pt) in futureHours.withIndex()) {
            val isRaining = pt.precipMm >= 0.2 || pt.precipProb >= 55
            if (isRaining && firstRainIndex == null) {
                firstRainIndex = index
                firstRainProb = pt.precipProb
                firstRainTimeLabel = Instant.ofEpochMilli(pt.epochMillis)
                    .atOffset(zoneOffset)
                    .format(timeFmt)
            }

            // Simulate drying progress while it hasn't rained yet
            if (firstRainIndex == null && dryHoursNeeded == null) {
                val hourlyRate = computeHourlyDryRatePct(
                    tempC = pt.tempC,
                    humidityPct = pt.humidityPct,
                    windKmh = pt.windKmh,
                    cloudCoverPct = pt.cloudCoverPct
                )
                driedPct += hourlyRate
                if (driedPct >= 100.0) {
                    dryHoursNeeded = (index + 1).coerceAtLeast(1)
                }
            }
        }

        // If rain interrupted before drying finished, estimate total theoretical dry hours for context
        val theoreticalDryHours = dryHoursNeeded ?: estimateTheoreticalHours(futureHours)
        val relevantCount = (dryHoursNeeded ?: futureHours.size).coerceAtMost(futureHours.size)
        val windowSlice = futureHours.take(relevantCount)

        val avgTemp = windowSlice.map { it.tempC }.average()
        val avgHumidity = windowSlice.map { it.humidityPct }.average().roundToInt()
        val maxProbInWindow = windowSlice.maxOf { it.precipProb }
        val maxProbOverall = futureHours.take(dryHoursNeeded ?: MAX_WINDOW_HOURS).maxOf { it.precipProb }

        val rainHitsBeforeDry = firstRainIndex != null && (dryHoursNeeded == null || firstRainIndex < dryHoursNeeded)

        return when {
            rainHitsBeforeDry -> {
                val rainText = if (firstRainIndex == 0) {
                    "Aktuell Niederschlag"
                } else {
                    "Regen ab $firstRainTimeLabel Uhr ($firstRainProb %)"
                }
                LaundryAdvice(
                    verdict = LaundryVerdict.AVOID,
                    estimatedDryHours = theoreticalDryHours,
                    headline = "Lieber drinnen trocknen",
                    detail = "$rainText • reicht nicht (~$theoreticalDryHours Std. nötig)",
                    avgTempC = avgTemp,
                    avgHumidityPct = avgHumidity,
                    maxPrecipProb = firstRainProb.coerceAtLeast(maxProbInWindow),
                    firstRainTimeLabel = firstRainTimeLabel
                )
            }
            avgTemp < 1.0 -> {
                LaundryAdvice(
                    verdict = LaundryVerdict.AVOID,
                    estimatedDryHours = theoreticalDryHours,
                    headline = "Zu kalt zum Trocknen",
                    detail = "Frostgefahr (${String.format(Locale.GERMAN, "%.0f", avgTemp)} °C) • Wäsche friert steif",
                    avgTempC = avgTemp,
                    avgHumidityPct = avgHumidity,
                    maxPrecipProb = maxProbInWindow,
                    firstRainTimeLabel = firstRainTimeLabel
                )
            }
            dryHoursNeeded == null || dryHoursNeeded > 26 || maxProbInWindow >= 40 -> {
                val reason = when {
                    maxProbInWindow >= 40 -> "Schauerrisiko $maxProbInWindow % im Zeitfenster"
                    dryHoursNeeded == null -> "Trocknet sehr langsam (> $MAX_WINDOW_HOURS Std.)"
                    else -> "Lange Trockenzeit (~$dryHoursNeeded Std.)"
                }
                LaundryAdvice(
                    verdict = LaundryVerdict.CAUTION,
                    estimatedDryHours = theoreticalDryHours,
                    headline = "Nur bedingt geeignet",
                    detail = reason,
                    avgTempC = avgTemp,
                    avgHumidityPct = avgHumidity,
                    maxPrecipProb = maxProbInWindow,
                    firstRainTimeLabel = firstRainTimeLabel
                )
            }
            else -> {
                val dryWindowText = if (firstRainTimeLabel != null) {
                    "Trocknet in ~$dryHoursNeeded Std. • Regen erst ab $firstRainTimeLabel"
                } else {
                    "Trocknet in ca. $dryHoursNeeded Std. • trocken & geeignet"
                }
                LaundryAdvice(
                    verdict = LaundryVerdict.GOOD,
                    estimatedDryHours = dryHoursNeeded,
                    headline = "Wäsche kann raus",
                    detail = dryWindowText,
                    avgTempC = avgTemp,
                    avgHumidityPct = avgHumidity,
                    maxPrecipProb = maxProbOverall,
                    firstRainTimeLabel = firstRainTimeLabel
                )
            }
        }
    }

    internal fun computeHourlyDryRatePct(
        tempC: Double,
        humidityPct: Int,
        windKmh: Double,
        cloudCoverPct: Int
    ): Double {
        if (tempC <= 0.0) return 1.2
        val humidityFactor = (100 - humidityPct.coerceIn(10, 99)) / 100.0
        val tempFactor = 0.45 + (tempC / 25.0).coerceIn(0.05, 1.4)
        val windBonus = 1.0 + (windKmh.coerceAtLeast(0.0) / 25.0).coerceIn(0.0, 0.7)
        val sunFactor = if (cloudCoverPct < 50) 1.15 else 0.95
        return (14.0 * humidityFactor * tempFactor * windBonus * sunFactor).coerceIn(0.8, 35.0)
    }

    private fun estimateTheoreticalHours(hours: List<HourlyWeatherPoint>): Int {
        val avgRate = hours.map {
            computeHourlyDryRatePct(it.tempC, it.humidityPct, it.windKmh, it.cloudCoverPct)
        }.average().coerceAtLeast(1.0)
        return (100.0 / avgRate).roundToInt().coerceIn(2, 48)
    }

    private fun evaluateFallback(
        tempC: Double,
        humidityPct: Int,
        windKmh: Double,
        rainMm: Double
    ): LaundryAdvice {
        val rate = computeHourlyDryRatePct(tempC, humidityPct, windKmh, 50)
        val estHours = (100.0 / rate).roundToInt().coerceIn(2, 48)
        val verdict = when {
            rainMm >= 0.2 || tempC < 1.0 -> LaundryVerdict.AVOID
            humidityPct >= 82 || estHours > 26 -> LaundryVerdict.CAUTION
            else -> LaundryVerdict.GOOD
        }
        val headline = when (verdict) {
            LaundryVerdict.GOOD -> "Wäsche kann raus"
            LaundryVerdict.CAUTION -> "Nur bedingt geeignet"
            LaundryVerdict.AVOID -> "Lieber drinnen trocknen"
        }
        val detail = when {
            rainMm >= 0.2 -> "Aktuell Niederschlag • nicht aufhängen"
            tempC < 1.0 -> "Zu kalt (${tempC.roundToInt()} °C)"
            else -> "Geschätzte Trockenzeit ca. $estHours Std."
        }
        return LaundryAdvice(
            verdict = verdict,
            estimatedDryHours = estHours,
            headline = headline,
            detail = detail,
            avgTempC = tempC,
            avgHumidityPct = humidityPct,
            maxPrecipProb = if (rainMm >= 0.2) 85 else 15,
            firstRainTimeLabel = null
        )
    }
}
