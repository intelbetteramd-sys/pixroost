package app.pixroost.designsystem.ui.component

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal fun Modifier.textActionButtonSize(desktop: Boolean, link: Boolean): Modifier {
    val horizontalPadding = when {
        desktop && link -> ButtonConstants.DesktopLinkPadding
        desktop -> ButtonConstants.DesktopHorizontalPadding
        link -> ButtonConstants.MobileLinkPadding
        else -> ButtonConstants.MobileHorizontalPadding
    }
    val verticalPadding =
        if (desktop) ButtonConstants.DesktopVerticalPadding else ButtonConstants.MobileVerticalPadding
    return widthIn(min = if (desktop && !link) ButtonConstants.DesktopWidth else 0.dp)
        .heightIn(min = if (desktop) ButtonConstants.DesktopHeight else ButtonConstants.MobileHeight)
        .padding(horizontal = horizontalPadding, vertical = verticalPadding)
}
