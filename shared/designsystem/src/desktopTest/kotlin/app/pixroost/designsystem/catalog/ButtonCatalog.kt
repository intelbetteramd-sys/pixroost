package app.pixroost.designsystem.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.pixroost.designsystem.theme.PixroostSpacing

@Composable
internal fun ButtonCatalog(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(PixroostSpacing.space16),
        verticalArrangement = Arrangement.spacedBy(PixroostSpacing.space24),
    ) {
        ButtonCatalogSamples(english = false, enabled = true)
        ButtonCatalogSamples(english = false, enabled = false)
        ButtonCatalogSamples(english = true, enabled = true)
        ButtonCatalogSamples(english = true, enabled = false)
    }
}
