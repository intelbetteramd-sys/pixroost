package app.pixroost.desktop.firstrun.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.pixroost.designsystem.LampMark
import app.pixroost.designsystem.theme.PixroostSpacing.space12
import app.pixroost.designsystem.theme.PixroostSpacing.space16
import app.pixroost.designsystem.theme.PixroostSpacing.space32
import app.pixroost.designsystem.theme.PixroostTokens
import java.util.ResourceBundle

@Composable
internal fun SetupWelcome(strings: ResourceBundle) {
    val type = PixroostTokens.typography
    val colors = PixroostTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(space16)) {
        Box(
            Modifier.size(
                SetupUiConstants.Icon,
            ).background(SetupUiConstants.IconBackground, RoundedCornerShape(space16)),
            contentAlignment = Alignment.Center,
        ) { LampMark(colors.onLamp, Modifier.size(SetupUiConstants.Mark)) }
        Text(strings.getString("Welcome"), Modifier.semantics { heading() }, color = colors.text, style = type.title)
        Text(strings.getString("intro"), color = colors.textSecondary, style = type.body)
        val line = with(LocalDensity.current) { type.body.lineHeight.toDp() }
        val firstLine = maxOf(space32, line)
        Column(verticalArrangement = Arrangement.spacedBy(space12)) {
            for (key in listOf("archive", "folders", "local")) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(space12),
                    verticalAlignment = Alignment.Top,
                ) {
                    val local = key == "local"
                    Box(
                        Modifier.padding(top = (firstLine - space32) / 2).size(
                            space32,
                        ).background(if (local) colors.lampTint else colors.tonal, PixroostTokens.shapes.round),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (local) LampMark(colors.onLamp, Modifier.size(SetupUiConstants.Check)) else SetupGlyph(key)
                    }
                    Text(
                        strings.getString("point.$key"),
                        Modifier.padding(top = (firstLine - line) / 2),
                        color = colors.text,
                        style = type.body,
                    )
                }
            }
        }
        Text(strings.getString("privacy"), color = colors.textSecondary, style = type.caption)
    }
}
