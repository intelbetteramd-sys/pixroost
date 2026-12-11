package app.pixroost.app.ui

import androidx.compose.runtime.Composable
import app.pixroost.app.navigation.AppDestination
import app.pixroost.app.resources.Res
import app.pixroost.app.resources.nav_cleanup_label
import app.pixroost.app.resources.nav_devices_label
import app.pixroost.app.resources.nav_settings_label
import app.pixroost.app.resources.nav_storages_label
import org.jetbrains.compose.resources.stringResource

/** Localized discretionary breaks for narrow navigation labels; accessibility uses the plain section title. */
@Composable
internal fun sectionNavigationLabel(destination: AppDestination): String = when (destination) {
    AppDestination.Storages -> stringResource(Res.string.nav_storages_label)
    AppDestination.Cleanup -> stringResource(Res.string.nav_cleanup_label)
    AppDestination.Devices -> stringResource(Res.string.nav_devices_label)
    AppDestination.Settings -> stringResource(Res.string.nav_settings_label)
    else -> sectionTitle(destination)
}
