package com.frogweather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frogweather.analysis.LaundryAdvice
import com.frogweather.analysis.LaundryVerdict
import com.frogweather.ui.theme.FrogTheme
import kotlin.math.roundToInt

@Composable
fun LaundryCard(
    advice: LaundryAdvice,
    modifier: Modifier = Modifier
) {
    val palette = FrogTheme.palette
    val accentColor = when (advice.verdict) {
        LaundryVerdict.GOOD -> Color(0xFF4CAF50)
        LaundryVerdict.CAUTION -> Color(0xFFFFA726)
        LaundryVerdict.AVOID -> Color(0xFFEF5350)
    }
    val statusSymbol = when (advice.verdict) {
        LaundryVerdict.GOOD -> "✓"
        LaundryVerdict.CAUTION -> "!"
        LaundryVerdict.AVOID -> "✕"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.tileSurface, shape = RoundedCornerShape(16.dp))
            .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.18f))
                    .border(1.5.dp, accentColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = statusSymbol,
                    color = accentColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "WÄSCHE DRAUSSEN",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(accentColor.copy(alpha = 0.2f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = advice.verdict.badge,
                            color = accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = advice.headline,
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = advice.detail,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LaundryMetricChip(
                text = "🌡️ Ø ${advice.avgTempC.roundToInt()} °C",
                modifier = Modifier.weight(1f)
            )
            LaundryMetricChip(
                text = "💧 Ø ${advice.avgHumidityPct} %",
                modifier = Modifier.weight(1f)
            )
            LaundryMetricChip(
                text = if (advice.firstRainTimeLabel != null) {
                    "🌧️ ab ${advice.firstRainTimeLabel}"
                } else {
                    "🌧️ max ${advice.maxPrecipProb} %"
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun LaundryMetricChip(
    text: String,
    modifier: Modifier = Modifier
) {
    val palette = FrogTheme.palette
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = palette.textPrimary.copy(alpha = 0.9f),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
