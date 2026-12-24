package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import com.example.ui.theme.DarkCard
import com.example.ui.theme.SubtleOutline
import com.example.ui.theme.TextPrimary

/** The launcher's standard secondary button: the same tile fill (and opacity setting) as every card. */
@Composable
fun TileButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  shape: Shape = RoundedCornerShape(12.dp),
  colors: ButtonColors = ButtonDefaults.outlinedButtonColors(containerColor = DarkCard, contentColor = TextPrimary),
  border: BorderStroke? = BorderStroke(1.dp, SubtleOutline),
  content: @Composable RowScope.() -> Unit,
) {
  OutlinedButton(onClick = onClick, modifier = modifier, enabled = enabled, shape = shape, colors = colors, border = border, content = content)
}
