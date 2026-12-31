package com.example.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AppSurfaceStyle
import com.example.model.AppThemeMode
import com.example.model.GlassIntensity
import com.example.model.RepeatModeState
import com.example.ui.components.GlassCard
import com.example.ui.theme.DarkBgTop
import com.example.ui.theme.DarkPrimary
import com.example.ui.theme.LightBgBottom
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.LocalResonysTokens
import com.example.ui.theme.SpotifyBgBottom
import com.example.ui.theme.SpotifyPrimary

@Composable
fun SettingsScreen(
    themeMode: AppThemeMode,
    surfaceStyle: AppSurfaceStyle,
    glassIntensity: GlassIntensity,
    ambientGlowEnabled: Boolean,
    magneticTabEnabled: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: RepeatModeState,
    hasAudioPermission: Boolean,
    localTrackCount: Int,
    recentCount: Int,
    isLoadingTrending: Boolean,
    isScanningLocal: Boolean,
    bottomPadding: PaddingValues,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSelectSurfaceStyle: (AppSurfaceStyle) -> Unit,
    onSelectGlassIntensity: (GlassIntensity) -> Unit,
    onToggleAmbientGlow: (Boolean) -> Unit,
    onToggleMagneticTab: (Boolean) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onRefreshTrending: () -> Unit,
    onScanLocalMusic: () -> Unit,
    onClearHistory: () -> Unit
) {
    val tokens = LocalResonysTokens.current
    val isLiquidGlass = surfaceStyle == AppSurfaceStyle.LIQUID_GLASS
    var showClearHistoryDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 12.dp,
            bottom = bottomPadding.calculateBottomPadding() + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "settings_header", contentType = "header") {
            Column {
                Text(
                    text = "Pengaturan",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Atur tema, gaya Flat / Liquid Glass, tab bar & pemutaran",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Kartu Pengubah Tema Tampilan
        item(key = "settings_theme", contentType = "settings_card") {
            GlassCard(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Tema Tampilan",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Perubahan langsung diterapkan dan tersimpan otomatis",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    AppThemeMode.entries.forEach { mode ->
                        val isSelected = mode == themeMode
                        val (swatchBg, swatchAccent) = when (mode) {
                            AppThemeMode.LIGHT_CLEAN -> LightBgBottom to LightPrimary
                            AppThemeMode.DARK_GLASS -> DarkBgTop to DarkPrimary
                            AppThemeMode.SPOTIFY -> SpotifyBgBottom to SpotifyPrimary
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectTheme(mode) }
                                .testTag("theme_option_${mode.name.lowercase()}"),
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (tokens.isDark) 0.5f else 0.72f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else tokens.glassHairline
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(swatchBg)
                                        .border(1.dp, Color.Gray.copy(alpha = 0.35f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(swatchAccent)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = mode.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Tema aktif",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Kartu Gaya Tampilan (Flat vs Liquid Glass + Efek Visual)
        item(key = "settings_surface_style", contentType = "settings_card") {
            GlassCard(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectSurfaceStyle(
                                    if (isLiquidGlass) AppSurfaceStyle.FLAT else AppSurfaceStyle.LIQUID_GLASS
                                )
                            }
                            .testTag("settings_liquid_glass_toggle_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gaya Tampilan & Efek Kaca",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isLiquidGlass) "Mode Liquid Glass aktif" else "Mode Flat solid aktif (lebih ringan)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isLiquidGlass,
                            onCheckedChange = { enabled ->
                                onSelectSurfaceStyle(
                                    if (enabled) AppSurfaceStyle.LIQUID_GLASS else AppSurfaceStyle.FLAT
                                )
                            },
                            modifier = Modifier.testTag("settings_liquid_glass_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Pilihan eksplisit Flat vs Liquid Glass
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppSurfaceStyle.entries.forEach { style ->
                            val isSelected = style == surfaceStyle
                            val isGlassCard = style == AppSurfaceStyle.LIQUID_GLASS
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectSurfaceStyle(style) }
                                    .testTag("surface_style_${style.name.lowercase()}"),
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (tokens.isDark) 0.55f else 0.78f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else tokens.glassHairline
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Pratinjau kapsul mini Flat vs Liquid Glass
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (isGlassCard) {
                                                    Brush.linearGradient(
                                                        colors = listOf(
                                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
                                                        )
                                                    )
                                                } else {
                                                    Brush.linearGradient(
                                                        colors = listOf(
                                                            MaterialTheme.colorScheme.surfaceVariant,
                                                            MaterialTheme.colorScheme.surfaceVariant
                                                        )
                                                    )
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.78f)
                                                .height(22.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(
                                                    if (isGlassCard) {
                                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.58f)
                                                    } else {
                                                        MaterialTheme.colorScheme.surface
                                                    }
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = if (isGlassCard) {
                                                        Color.White.copy(alpha = if (tokens.isDark) 0.45f else 0.90f)
                                                    } else {
                                                        MaterialTheme.colorScheme.outline
                                                    },
                                                    shape = RoundedCornerShape(50)
                                                )
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isGlassCard) "Liquid Glass" else "Flat",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Gaya aktif",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = if (isGlassCard) "Kaca & kilau tepi" else "Solid tanpa blur",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = tokens.glassHairline)
                    Spacer(modifier = Modifier.height(12.dp))

                    // Intensitas Kaca (Liquid Glass) atau Kontras Garis (Flat)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isLiquidGlass) "Intensitas Transparansi Kaca" else "Kontras Garis Pembatas",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    GlassIntensity.entries.forEach { intensity ->
                        val isSelected = intensity == glassIntensity
                        val label = when {
                            isLiquidGlass -> intensity.displayName
                            intensity == GlassIntensity.SOFT_TRANSLUCENT -> "Garis Lembut"
                            else -> "Garis Tegas"
                        }
                        val desc = when {
                            isLiquidGlass -> intensity.subtitle
                            intensity == GlassIntensity.SOFT_TRANSLUCENT -> "Batas tipis minimalis pada kartu & bilah"
                            else -> "Batas lebih kontras agar tiap bagian tegas"
                        }
                        val previewAlpha = when {
                            !isLiquidGlass -> 1f
                            intensity == GlassIntensity.SOFT_TRANSLUCENT -> 0.42f
                            else -> 0.90f
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectGlassIntensity(intensity) }
                                .testTag("glass_option_${intensity.name.lowercase()}"),
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (tokens.isDark) 0.5f else 0.72f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else tokens.glassHairline
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(52.dp)
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (isLiquidGlass) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                            } else {
                                                Color.Transparent
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(46.dp)
                                            .height(22.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = previewAlpha))
                                            .border(
                                                width = if (!isLiquidGlass && intensity == GlassIntensity.FROSTED_SOLID) 1.5.dp else 1.dp,
                                                color = if (isLiquidGlass) {
                                                    Color.White.copy(alpha = if (tokens.isDark) 0.35f else 0.8f)
                                                } else if (intensity == GlassIntensity.FROSTED_SOLID) {
                                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                                                } else {
                                                    MaterialTheme.colorScheme.outline
                                                },
                                                shape = RoundedCornerShape(50)
                                            )
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Aktif",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = tokens.glassHairline)
                    Spacer(modifier = Modifier.height(6.dp))

                    // Switch Cahaya Latar (Ambient Glow)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = isLiquidGlass) {
                                onToggleAmbientGlow(!ambientGlowEnabled)
                            }
                            .padding(vertical = 8.dp)
                            .testTag("settings_ambient_glow_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val glowAlpha = if (isLiquidGlass) 1f else 0.45f
                        Icon(
                            imageVector = Icons.Rounded.LightMode,
                            contentDescription = null,
                            tint = if (isLiquidGlass && ambientGlowEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = glowAlpha)
                            }
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cahaya Latar (Ambient Glow)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = glowAlpha)
                            )
                            Text(
                                text = if (!isLiquidGlass) {
                                    "Aktifkan Liquid Glass untuk menggunakan efek ini"
                                } else if (ambientGlowEnabled) {
                                    "Gradien cahaya halus di belakang tampilan"
                                } else {
                                    "Latar warna solid polos"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = glowAlpha)
                            )
                        }
                        Switch(
                            checked = isLiquidGlass && ambientGlowEnabled,
                            enabled = isLiquidGlass,
                            onCheckedChange = { onToggleAmbientGlow(it) },
                            modifier = Modifier.testTag("settings_ambient_glow_switch")
                        )
                    }

                    HorizontalDivider(color = tokens.glassHairline)

                    // Switch Efek Magnetik Tab Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleMagneticTab(!magneticTabEnabled) }
                            .padding(top = 10.dp, bottom = 2.dp)
                            .testTag("settings_magnetic_tab_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TouchApp,
                            contentDescription = null,
                            tint = if (magneticTabEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Efek Magnetik Tab Bar",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (magneticTabEnabled) {
                                    "Tombol tab tertarik & membal mengikuti sentuhan jari"
                                } else {
                                    "Perpindahan tab standar tanpa efek magnetik"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = magneticTabEnabled,
                            onCheckedChange = { onToggleMagneticTab(it) },
                            modifier = Modifier.testTag("settings_magnetic_tab_switch")
                        )
                    }
                }
            }
        }

        // Kartu Preferensi Pemutaran
        item(key = "settings_playback", contentType = "settings_card") {
            GlassCard(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = "Preferensi Pemutaran",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onToggleShuffle)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("settings_shuffle_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = if (shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mode Acak",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (shuffleEnabled) "Antrean lagu diputar secara acak" else "Antrean lagu diputar berurutan",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = shuffleEnabled,
                            onCheckedChange = { onToggleShuffle() },
                            modifier = Modifier.testTag("settings_shuffle_switch")
                        )
                    }

                    HorizontalDivider(
                        color = tokens.glassHairline,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    val repeatLabel = when (repeatMode) {
                        RepeatModeState.OFF -> "Mati"
                        RepeatModeState.ALL -> "Ulangi semua"
                        RepeatModeState.ONE -> "Ulangi satu lagu"
                    }
                    SettingsActionRow(
                        icon = if (repeatMode == RepeatModeState.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        title = "Mode Ulang",
                        subtitle = "Ketuk untuk mengganti siklus ulang ($repeatLabel)",
                        trailingText = repeatLabel,
                        isLoading = false,
                        onClick = onCycleRepeat,
                        testTag = "settings_repeat_row"
                    )
                }
            }
        }

        // Kartu Manajemen Data
        item(key = "settings_data", contentType = "settings_card") {
            GlassCard(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = "Data & Koleksi",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )

                    SettingsActionRow(
                        icon = Icons.Rounded.LocalFireDepartment,
                        title = "Segarkan Trending Indonesia",
                        subtitle = "Muat ulang lagu populer YouTube Music di Beranda",
                        trailingText = "Segarkan",
                        isLoading = isLoadingTrending,
                        onClick = onRefreshTrending,
                        testTag = "settings_refresh_trending_row"
                    )

                    HorizontalDivider(
                        color = tokens.glassHairline,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    SettingsActionRow(
                        icon = Icons.Rounded.FolderOpen,
                        title = "Musik Lokal Perangkat",
                        subtitle = if (hasAudioPermission) {
                            "$localTrackCount file audio terdeteksi"
                        } else {
                            "Berikan izin untuk memindai audio di perangkat"
                        },
                        trailingText = if (hasAudioPermission) "Pindai" else "Izinkan",
                        isLoading = isScanningLocal,
                        onClick = onScanLocalMusic,
                        testTag = "settings_scan_local_row"
                    )

                    HorizontalDivider(
                        color = tokens.glassHairline,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    SettingsActionRow(
                        icon = Icons.Rounded.DeleteSweep,
                        title = "Bersihkan Riwayat Putar",
                        subtitle = if (recentCount > 0) "$recentCount lagu tersimpan di riwayat" else "Riwayat putar sudah kosong",
                        trailingText = "Hapus",
                        enabled = recentCount > 0,
                        isLoading = false,
                        isDestructive = recentCount > 0,
                        onClick = { showClearHistoryDialog = true },
                        testTag = "settings_clear_history_row"
                    )
                }
            }
        }

        // Kartu Informasi Aplikasi
        item(key = "settings_about", contentType = "settings_card") {
            GlassCard(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Resonys v1.0",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Streaming audio online hibrida via YouTube (InnerTubeX + NewPipeExtractor), lirik tersinkronisasi dari LRCLIB, dan penyimpanan favorit, unduhan offline, serta playlist lokal di perangkat.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = { Text("Bersihkan Riwayat Putar?") },
            text = {
                Text("Semua daftar lagu di bagian Baru Diputar akan dihapus. Favorit dan playlist Anda tetap aman.")
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text("Batal")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearHistoryDialog = false
                        onClearHistory()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Hapus")
                }
            }
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailingText: String,
    isLoading: Boolean,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true,
    isDestructive: Boolean = false
) {
    val contentAlpha = if (enabled) 1f else 0.5f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled && !isLoading, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isDestructive) {
                MaterialTheme.colorScheme.error.copy(alpha = contentAlpha)
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = contentAlpha)
            }
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp
            )
        } else {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelLarge,
                color = if (isDestructive) {
                    MaterialTheme.colorScheme.error.copy(alpha = contentAlpha)
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = contentAlpha)
                }
            )
        }
    }
}
