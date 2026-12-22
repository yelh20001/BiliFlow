package app.biliflow

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleDesignSystemTest {
    @Test
    fun parseUiStyleDefaultsToOolongLiquid() {
        assertEquals(UiStyle.Liquid, parseUiStyle("liquid"))
        assertEquals(UiStyle.Liquid, parseUiStyle("unknown"))
        assertEquals(UiStyle.Refined, parseUiStyle("ios27"))
        assertEquals(UiStyle.Classic, parseUiStyle("classic"))
        assertTrue(UiStyle.Liquid.usesGlass)
        assertTrue(UiStyle.Refined.usesGlass)
    }

    @Test
    fun appleAccentParsesAndDifferentiatesLightDark() {
        assertEquals(AppleAccent.Blue, AppleAccent.parse("blue"))
        assertEquals(AppleAccent.Rose, AppleAccent.parse("rose"))
        assertEquals(AppleAccent.Teal, AppleAccent.parse("teal"))
        assertEquals(AppleAccent.Indigo, AppleAccent.parse("indigo"))
        assertEquals(AppleAccent.DynamicPrimary, AppleAccent.parse("dynamic_primary"))
        assertEquals(AppleAccent.DynamicVibrant, AppleAccent.parse("dynamic_vibrant"))
        assertEquals(AppleAccent.Blue, AppleAccent.parse("invalid"))
        assertTrue(AppleAccent.dynamicEntries.size >= 6)
        assertTrue(AppleAccent.curatedEntries.size >= 6)

        AppleAccent.entries.forEach { accent ->
            assertNotEquals(accent.light, accent.dark)
            assertNotEquals(accent.lightContainer, accent.darkContainer)
            val resolvedLight = resolveAccent(null, dark = false, accent = accent)
            val resolvedDark = resolveAccent(null, dark = true, accent = accent)
            assertNotEquals(resolvedLight.accent, resolvedDark.accent)
        }
    }

    @Test
    fun appleColorSchemeProvidesOledDarkAndCleanLight() {
        val light = appleColorScheme(dark = false, accent = AppleAccent.Blue)
        val dark = appleColorScheme(dark = true, accent = AppleAccent.Blue)
        assertNotEquals(light.background, dark.background)
        assertEquals(AppleAccent.Blue.light, light.primary)
        assertEquals(AppleAccent.Blue.dark, dark.primary)
    }

    @Test
    fun contextMenuControllerSupportsHoldAndDragSelection() {
        var invoked = 0
        val controller = AppleContextMenuController()
        controller.show(
            Offset(300f, 500f),
            listOf(
                AppleContextMenuItem("稍后再看", Icons.Rounded.WatchLater) { invoked = 1 },
                AppleContextMenuItem("不感兴趣", Icons.Rounded.WatchLater, destructive = true) { invoked = 2 }
            )
        )
        assertTrue(controller.visible)
        controller.registerMenuBounds(Rect(200f, 540f, 560f, 740f))

        assertTrue(controller.updateDragPointer(Offset(350f, 590f)))
        assertEquals(0, controller.hoveredIndex)
        assertTrue(controller.updateDragPointer(Offset(350f, 690f)))
        assertEquals(1, controller.hoveredIndex)
        assertTrue(controller.finishDrag(didDragSignificantly = true))
        assertEquals(2, invoked)
        assertFalse(controller.visible)
        assertNull(controller.hoveredIndex)
    }
}
