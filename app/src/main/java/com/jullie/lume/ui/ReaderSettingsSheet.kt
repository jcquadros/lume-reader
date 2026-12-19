package com.jullie.lume.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FormatAlignJustify
import androidx.compose.material.icons.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jullie.lume.data.PdfColorMode
import com.jullie.lume.data.ReaderFont
import com.jullie.lume.data.ReaderSettings
import com.jullie.lume.data.ReaderTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(
    s: ReaderSettings,
    isPdf: Boolean,
    onChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, scrimColor = Color.Black.copy(alpha = 0.2f)) {
        Column(
            Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text("Aparência", style = MaterialTheme.typography.titleLarge)

            if (isPdf) {
                Section("Cor da página") {
                    Seg(PdfColorMode.entries.map { it.label }, PdfColorMode.entries.indexOf(s.pdfColor)) { i ->
                        onChange { it.copy(pdfColor = PdfColorMode.entries[i]) }
                    }
                }
                Section("Modo de leitura") {
                    Seg(listOf("Rolagem contínua", "Página por página"), if (s.pdfPaged) 1 else 0) { i ->
                        onChange { it.copy(pdfPaged = i == 1) }
                    }
                }
            } else {
                Section("Tema") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(ReaderTheme.entries) { t ->
                            val sel = t == s.theme
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onChange { it.copy(theme = t) } }) {
                                Box(
                                    Modifier.size(52.dp).clip(CircleShape).background(Color(t.bg))
                                        .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) { Text("Aa", color = Color(t.fg), fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp) }
                                Spacer(Modifier.height(4.dp))
                                Text(t.label, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Section("Fonte") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ReaderFont.entries) { f ->
                            val sel = f == s.font
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = if (sel) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { onChange { it.copy(font = f) } }
                            ) {
                                Text(f.label, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                Stepper("Tamanho do texto", "${s.fontSize}%",
                    onMinus = { onChange { it.copy(fontSize = (it.fontSize - 5).coerceAtLeast(60)) } },
                    onPlus = { onChange { it.copy(fontSize = (it.fontSize + 5).coerceAtMost(250)) } })
                Stepper("Espaço entre linhas", String.format("%.1f", s.lineHeight),
                    onMinus = { onChange { it.copy(lineHeight = ((it.lineHeight - 0.1f) * 10).toInt().div(10f).coerceAtLeast(1.0f)) } },
                    onPlus = { onChange { it.copy(lineHeight = ((it.lineHeight + 0.1f) * 10 + 0.5f).toInt().div(10f).coerceAtMost(2.6f)) } })
                Stepper("Margens", "${s.margin}",
                    onMinus = { onChange { it.copy(margin = (it.margin - 4).coerceAtLeast(4)) } },
                    onPlus = { onChange { it.copy(margin = (it.margin + 4).coerceAtMost(64)) } })
                Section("Alinhamento") {
                    Seg(listOf("Esquerda", "Justificado"), if (s.justify) 1 else 0) { i -> onChange { it.copy(justify = i == 1) } }
                }
                Section("Modo de leitura") {
                    Seg(listOf("Páginas", "Rolagem"), if (s.paged) 0 else 1) { i -> onChange { it.copy(paged = i == 0) } }
                }
            }

            Section("Brilho") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.BrightnessLow, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Slider(
                        value = if (s.brightness < 0) 0.5f else s.brightness,
                        onValueChange = { v -> onChange { it.copy(brightness = v.coerceIn(0.02f, 1f)) } },
                        enabled = s.brightness >= 0,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    )
                    Icon(Icons.Rounded.BrightnessHigh, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ToggleRow("Usar brilho do sistema", s.brightness < 0) { on -> onChange { it.copy(brightness = if (on) -1f else 0.5f) } }
            }
            ToggleRow("Manter a tela ligada", s.keepScreenOn) { on -> onChange { it.copy(keepScreenOn = on) } }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Seg(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, label ->
            SegmentedButton(
                selected = i == selected,
                onClick = { onSelect(i) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                label = { Text(label, maxLines = 1) },
            )
        }
    }
}

@Composable
private fun Stepper(title: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = onMinus) { Icon(Icons.Rounded.Remove, "Diminuir") }
        Text(value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(56.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        FilledTonalIconButton(onClick = onPlus) { Icon(Icons.Rounded.Add, "Aumentar") }
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
