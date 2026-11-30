package app.pixroost.designsystem.ui.component

internal fun mobileSwitchStateLayerAlpha(enabled: Boolean, pressed: Boolean, hovered: Boolean): Float = when {
    !enabled -> 0f
    pressed -> SwitchConstants.MOBILE_PRESSED_ALPHA
    hovered -> SwitchConstants.MOBILE_HOVER_ALPHA
    else -> 0f
}
