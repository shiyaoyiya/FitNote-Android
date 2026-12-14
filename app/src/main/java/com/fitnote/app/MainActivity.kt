package com.fitnote.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.ui.components.GlassSurface
import com.fitnote.app.ui.theme.DarkAmbientBlue
import com.fitnote.app.ui.theme.DarkAmbientCyan
import com.fitnote.app.ui.theme.FitNoteTheme
import com.fitnote.app.ui.theme.LightAmbientBlue
import com.fitnote.app.ui.theme.LightAmbientCyan
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val darkTheme = isSystemInDarkTheme()
            FitNoteTheme(darkTheme = darkTheme) {
                FitNoteRoot(darkTheme = darkTheme)
            }
        }
    }
}

@Composable
private fun FitNoteRoot(darkTheme: Boolean) {
    val backdrop = rememberLayerBackdrop()
    val colors = MaterialTheme.colorScheme

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientBackground(
            darkTheme = darkTheme,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Text(
                text = "FitNote",
                color = colors.onBackground,
                style = MaterialTheme.typography.displaySmall
            )
            Text(
                text = "原生 Android · 训练记录",
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge
            )

            Spacer(modifier = Modifier.height(28.dp))

            GlassSurface(
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                tint = colors.surface.copy(alpha = if (darkTheme) 0.34f else 0.48f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "M0 · 工程骨架",
                        color = colors.primary,
                        style = MaterialTheme.typography.labelMedium
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "原生工程已就绪",
                            color = colors.onSurface,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "下一步将接入旧版备份、Room 数据层与 400 天训练日历。",
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            GlassSurface(
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp),
                shape = RoundedCornerShape(34.dp),
                tint = colors.surface.copy(alpha = if (darkTheme) 0.30f else 0.52f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockItem(label = "日历", selected = true)
                    DockItem(label = "训练")
                    DockItem(label = "动作")
                    DockItem(label = "统计")
                    DockItem(label = "我的")
                }
            }
        }
    }
}

@Composable
private fun DockItem(label: String, selected: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .background(
                color = if (selected) colors.primary.copy(alpha = 0.16f) else Color.Transparent,
                shape = RoundedCornerShape(22.dp)
            )
            .padding(horizontal = 13.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun AmbientBackground(
    darkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val background = MaterialTheme.colorScheme.background
    val primaryGlow = if (darkTheme) DarkAmbientBlue else LightAmbientBlue
    val secondaryGlow = if (darkTheme) DarkAmbientCyan else LightAmbientCyan

    Canvas(modifier = modifier.background(background)) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(background, background.copy(alpha = 0.88f), background)
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primaryGlow.copy(alpha = if (darkTheme) 0.68f else 0.72f), Color.Transparent),
                center = Offset(size.width * 0.14f, size.height * 0.18f),
                radius = size.width * 0.72f
            ),
            radius = size.width * 0.72f,
            center = Offset(size.width * 0.14f, size.height * 0.18f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(secondaryGlow.copy(alpha = if (darkTheme) 0.55f else 0.62f), Color.Transparent),
                center = Offset(size.width * 0.94f, size.height * 0.72f),
                radius = size.width * 0.78f
            ),
            radius = size.width * 0.78f,
            center = Offset(size.width * 0.94f, size.height * 0.72f)
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun FitNotePreview() {
    FitNoteTheme(darkTheme = false) {
        FitNoteRoot(darkTheme = false)
    }
}
