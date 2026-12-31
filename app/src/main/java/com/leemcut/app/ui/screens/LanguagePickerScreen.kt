package com.leemcut.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leemcut.app.R
import com.leemcut.app.localization.AppLanguage
import com.leemcut.app.ui.theme.LeemColors

@Composable
fun LanguagePickerScreen(
    initialLanguage: AppLanguage,
    onLanguageConfirmed: (AppLanguage) -> Unit
) {
    var selected by remember { mutableStateOf(initialLanguage) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A1412), LeemColors.Background, LeemColors.Background)
                )
            )
            .padding(horizontal = 20.dp, vertical = 28.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(LeemColors.Mint, LeemColors.Sky))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.ContentCut,
                contentDescription = "LeemCut",
                tint = Color(0xFF042219),
                modifier = Modifier.size(34.dp)
            )
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = "LeemCut",
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            color = LeemColors.TextPrimary
        )
        Text(
            text = stringResource(R.string.tagline),
            style = MaterialTheme.typography.labelMedium,
            color = LeemColors.Mint,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(28.dp))
        Text(
            text = stringResource(R.string.choose_language),
            style = MaterialTheme.typography.titleLarge,
            color = LeemColors.TextPrimary
        )
        Text(
            text = stringResource(R.string.choose_language_sub),
            style = MaterialTheme.typography.bodyMedium,
            color = LeemColors.TextMuted,
            modifier = Modifier.padding(top = 4.dp)
        )

        Spacer(Modifier.height(20.dp))

        AppLanguage.entries.forEach { lang ->
            val isSelected = lang == selected
            val langFont = remember(lang) { lang.fontFamily() }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clickable { selected = lang },
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) LeemColors.MintDim.copy(alpha = 0.7f) else LeemColors.Surface,
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) LeemColors.Mint else LeemColors.Border
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = lang.nativeName,
                                fontFamily = langFont,
                                fontSize = if (lang == AppLanguage.URDU) 22.sp else 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = LeemColors.TextPrimary
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = lang.englishName,
                                fontSize = 12.sp,
                                color = LeemColors.TextMuted
                            )
                        }
                        Text(
                            text = lang.sampleGreeting,
                            fontFamily = langFont,
                            fontSize = if (lang == AppLanguage.URDU) 14.sp else 12.sp,
                            color = if (isSelected) LeemColors.Mint else LeemColors.TextMuted,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) LeemColors.Mint else LeemColors.SurfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color(0xFF042219),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { onLanguageConfirmed(selected) },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = LeemColors.Mint,
                contentColor = Color(0xFF042219)
            )
        ) {
            Text(
                text = stringResource(R.string.continue_btn),
                fontFamily = selected.fontFamily(),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}
