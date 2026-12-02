package com.frogweather.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaundryAdvisorTest {

    private fun buildHours(
        count: Int,
        tempC: Double,
        humidityPct: Int,
        windKmh: Double = 10.0,
        precipProb: Int = 5,
        precipMm: Double = 0.0,
        rainAtHourIndex: Int? = null,
        rainProb: Int = 80,
        rainMm: Double = 1.5
    ): List<HourlyWeatherPoint> {
        val base = 1_700_000_000_000L
        return (0 until count).map { i ->
            val isRain = rainAtHourIndex != null && i >= rainAtHourIndex
            HourlyWeatherPoint(
                epochMillis = base + i * 3_600_000L,
                tempC = tempC,
                precipMm = if (isRain) rainMm else precipMm,
                precipProb = if (isRain) rainProb else precipProb,
                windKmh = windKmh,
                gustKmh = windKmh * 1.3,
                uvIndex = 2.0,
                capeJkg = 0.0,
                weatherCode = if (isRain) 61 else 1,
                humidityPct = humidityPct,
                cloudCoverPct = 30,
                pressureHpa = 1015.0
            )
        }
    }

    @Test
    fun warmDryDayRecommendsHangingLaundryOut() {
        val base = 1_700_000_000_000L
        val hours = buildHours(count = 36, tempC = 22.0, humidityPct = 45, windKmh = 12.0, precipProb = 5)
        val advice = LaundryAdvisor.evaluateFromNow(hours, nowMillis = base)

        assertEquals(LaundryVerdict.GOOD, advice.verdict)
        assertNotNull(advice.estimatedDryHours)
        assertTrue(advice.estimatedDryHours!! in 4..10)
    }

    @Test
    fun rainBeforeDryingCompletesRecommendsAvoiding() {
        val base = 1_700_000_000_000L
        // Cool & humid: needs > 10h to dry, but rain arrives at hour 4
        val hours = buildHours(
            count = 36,
            tempC = 12.0,
            humidityPct = 70,
            windKmh = 8.0,
            rainAtHourIndex = 4
        )
        val advice = LaundryAdvisor.evaluateFromNow(hours, nowMillis = base)

        assertEquals(LaundryVerdict.AVOID, advice.verdict)
        assertNotNull(advice.firstRainTimeLabel)
    }

    @Test
    fun veryHumidSlowDryingWarnsCaution() {
        val base = 1_700_000_000_000L
        // Cool and very humid (90%), no rain: takes > 26h
        val hours = buildHours(count = 36, tempC = 8.0, humidityPct = 90, windKmh = 5.0, precipProb = 10)
        val advice = LaundryAdvisor.evaluateFromNow(hours, nowMillis = base)

        assertEquals(LaundryVerdict.CAUTION, advice.verdict)
    }

    @Test
    fun freezingTemperatureRecommendsAvoiding() {
        val base = 1_700_000_000_000L
        val hours = buildHours(count = 36, tempC = -2.0, humidityPct = 70, windKmh = 8.0)
        val advice = LaundryAdvisor.evaluateFromNow(hours, nowMillis = base)

        assertEquals(LaundryVerdict.AVOID, advice.verdict)
    }
}
