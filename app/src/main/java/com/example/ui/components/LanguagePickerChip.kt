package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.ui.theme.LocalStoreBrandColors

@Composable
fun AppLanguageSelectorRow(
  selectedLanguage: AppLanguage,
  onSelectLanguage: (AppLanguage) -> Unit,
  modifier: Modifier = Modifier,
  darkBackground: Boolean = false,
) {
  val brand = LocalStoreBrandColors.current
  val containerBg = if (darkBackground) Color.Black.copy(alpha = 0.45f) else Color(0xFFF1F5F9)
  val borderColor = if (darkBackground) Color.White.copy(alpha = 0.25f) else Color(0xFFE2E8F0)
  val labelColor = if (darkBackground) Color.White else Color(0xFF334155)

  Surface(
    color = containerBg,
    shape = RoundedCornerShape(999.dp),
    border = BorderStroke(1.dp, borderColor),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        Icons.Rounded.Translate,
        contentDescription = "Language",
        tint = labelColor,
        modifier = Modifier.size(15.dp),
      )
      AppLanguage.entries.forEach { lang ->
        val active = selectedLanguage == lang
        Surface(
          color =
            when {
              active -> brand.primary
              else -> Color.Transparent
            },
          shape = RoundedCornerShape(999.dp),
          modifier =
            Modifier.clip(RoundedCornerShape(999.dp))
              .clickable { onSelectLanguage(lang) }
              .testTag("lang_chip_${lang.code}"),
        ) {
          Text(
            text = lang.displayLabel,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) Color.White else labelColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }
    }
  }
}
