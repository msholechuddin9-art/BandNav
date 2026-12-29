package com.bandnav.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bandnav.app.core.BandDisplayMode
import com.bandnav.app.core.BandNotificationPayload

/**
 * Faithful rectangular 1.47" AMOLED preview mimicking how a notification card
 * renders on Huawei Band 8 & Huawei Band 9 (194 x 368 px aspect ratio).
 */
@Composable
fun BandPreviewCard(
    payload: BandNotificationPayload?,
    displayMode: BandDisplayMode,
    modifier: Modifier = Modifier
) {
    val arrow = payload?.arrow ?: "↱"
    val title = payload?.title ?: "↱ 200 m • Belok kanan"
    val body = payload?.body ?: if (displayMode == BandDisplayMode.COMPACT) {
        "Jl. M.H. Thamrin"
    } else {
        "Jl. M.H. Thamrin\nSisa 2,4 km • Tiba 14:35"
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top strap stub
        Box(
            modifier = Modifier
                .width(74.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .background(Color(0xFF1F2937))
                .border(1.dp, Color(0xFF334155), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
        )

        // Band body (approx 194:368 ratio scaled comfortably)
        Box(
            modifier = Modifier
                .width(156.dp)
                .height(280.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF030712))
                .border(4.dp, Color(0xFF334155), RoundedCornerShape(28.dp))
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "BandNav",
                        color = BandColors.Cyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Baru",
                        color = Color(0xFF64748B),
                        fontSize = 10.sp
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Notification pill header
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (payload?.isCall == true) Color(0xFF064E3B)
                            else if (payload?.isArrival == true) Color(0xFF065F46)
                            else Color(0xFF0C4A6E)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = arrow,
                        color = Color.White,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Notification title (matches Android notification contentTitle)
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Notification body (matches Android notification contentText)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF111827))
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = body,
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 16.sp
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Text(
                    text = "Huawei Band 8 / 9",
                    color = Color(0xFF475569),
                    fontSize = 9.sp,
                    letterSpacing = 0.4.sp
                )
            }
        }

        // Bottom strap stub
        Box(
            modifier = Modifier
                .width(74.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp))
                .background(Color(0xFF1F2937))
                .border(1.dp, Color(0xFF334155), RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp))
        )
    }
}
