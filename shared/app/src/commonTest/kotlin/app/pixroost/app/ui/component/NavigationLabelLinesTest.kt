package app.pixroost.app.ui.component

import kotlin.test.Test
import kotlin.test.assertEquals

class NavigationLabelLinesTest {
    @Test
    fun `a fitting label has no visible or discretionary hyphen`() {
        assertEquals("Storages", NavigationLabelLines.wrap("Stor\u00ADages") { it.length <= 8 })
    }

    @Test
    fun `a wrapped label displays its hyphen and preserves every letter`() {
        assertEquals("Stor-\nages", NavigationLabelLines.wrap("Stor\u00ADages") { it.length <= 5 })
    }

    @Test
    fun `the hyphen itself is included in the available width`() {
        assertEquals("Хра-\nни-\nлища", NavigationLabelLines.wrap("Хра\u00ADни\u00ADли\u00ADща") { it.length <= 4 })
    }
}
