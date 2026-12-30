package app.hush

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private val DEVELOPER_OPTIONS = Mode.Developer.key
private val USB_DEBUGGING = Mode.Usb.key
private val WIRELESS_DEBUGGING = Mode.Wireless.key

class DevOptionsTest {
    private class FakeSettings(vararg on: String) : SettingsStore {
        val on = on.toMutableSet()
        var failOn: String? = null
        override fun isOn(key: String) = key in on
        override fun set(key: String, on: Boolean) {
            if (key == failOn && !on) throw SecurityException(key)
            if (on) this.on += key else this.on -= key
        }
    }

    private class FakeSnapshots : SnapshotStore {
        var keys: Set<String>? = null
        override fun load() = keys
        override fun save(keys: Set<String>) { this.keys = keys }
        override fun clear() { keys = null }
    }

    private val snapshots = FakeSnapshots()

    @Test fun `restores only what was on`() {
        val settings = FakeSettings(DEVELOPER_OPTIONS, USB_DEBUGGING)
        val options = DevOptions(settings, snapshots)
        options.hide()
        assertTrue(options.isHidden)
        assertEquals(emptySet<String>(), settings.on)
        options.restore()
        assertFalse(options.isHidden)
        assertEquals(setOf(DEVELOPER_OPTIONS, USB_DEBUGGING), settings.on)
    }

    @Test fun `hiding twice keeps the original record`() {
        val settings = FakeSettings(DEVELOPER_OPTIONS, USB_DEBUGGING)
        val options = DevOptions(settings, snapshots)
        options.hide()
        options.hide()
        settings.on += WIRELESS_DEBUGGING
        options.hide()
        assertEquals(emptySet<String>(), settings.on)
        options.restore()
        assertEquals(DevOptions.KEYS.toSet(), settings.on)
    }

    @Test fun `does nothing when everything is off`() {
        val settings = FakeSettings()
        val options = DevOptions(settings, snapshots)
        options.hide()
        assertFalse(options.isHidden)
        options.restore()
        assertEquals(emptySet<String>(), settings.on)
    }

    @Test fun `a failure halfway puts everything back`() {
        val settings = FakeSettings(DEVELOPER_OPTIONS, USB_DEBUGGING).apply { failOn = DEVELOPER_OPTIONS }
        val options = DevOptions(settings, snapshots)
        assertThrows(SecurityException::class.java) { options.hide() }
        assertEquals(setOf(DEVELOPER_OPTIONS, USB_DEBUGGING), settings.on)
        assertFalse(options.isHidden)
    }

    @Test fun `restores after the process is killed`() {
        val settings = FakeSettings(DEVELOPER_OPTIONS)
        DevOptions(settings, snapshots).hide()
        DevOptions(settings, snapshots).restore()
        assertEquals(setOf(DEVELOPER_OPTIONS), settings.on)
    }

    @Test fun `can leave debugging running`() {
        val settings = FakeSettings(DEVELOPER_OPTIONS, USB_DEBUGGING, WIRELESS_DEBUGGING)
        val options = DevOptions(settings, snapshots)
        options.hide(listOf(DEVELOPER_OPTIONS))
        assertTrue(options.isHidden)
        assertEquals(setOf(USB_DEBUGGING, WIRELESS_DEBUGGING), settings.on)
        options.restore()
        assertEquals(DevOptions.KEYS.toSet(), settings.on)
    }

    @Test fun `debugging alone is nothing to hide when it is kept`() {
        val settings = FakeSettings(USB_DEBUGGING)
        val options = DevOptions(settings, snapshots)
        options.hide(listOf(DEVELOPER_OPTIONS))
        assertFalse(options.isHidden)
        assertEquals(setOf(USB_DEBUGGING), settings.on)
    }

    @Test fun `is not hidden once something was turned on elsewhere`() {
        val settings = FakeSettings(DEVELOPER_OPTIONS, USB_DEBUGGING)
        val options = DevOptions(settings, snapshots)
        options.hide()
        settings.on += DEVELOPER_OPTIONS
        assertFalse(options.isHidden)
        options.hide()
        assertTrue(options.isHidden)
        options.restore()
        assertEquals(setOf(DEVELOPER_OPTIONS, USB_DEBUGGING), settings.on)
    }

    @Test fun `an old record doesn't block hiding while debugging is kept`() {
        val settings = FakeSettings(DEVELOPER_OPTIONS, USB_DEBUGGING)
        val options = DevOptions(settings, snapshots)
        options.hide()
        settings.on += listOf(DEVELOPER_OPTIONS, USB_DEBUGGING)
        options.hide(listOf(DEVELOPER_OPTIONS))
        assertTrue(options.isHidden)
        assertEquals(setOf(USB_DEBUGGING), settings.on)
    }

    @Test fun `one setting can be shown and hidden again while the others stay hidden`() {
        val settings = FakeSettings(DEVELOPER_OPTIONS, USB_DEBUGGING)
        val options = DevOptions(settings, snapshots)
        options.hide()
        options.reveal(USB_DEBUGGING)
        assertEquals(setOf(USB_DEBUGGING), settings.on)
        assertTrue(options.isHidden)
        options.hide(listOf(USB_DEBUGGING))
        assertEquals(emptySet<String>(), settings.on)
        options.restore()
        assertEquals(setOf(DEVELOPER_OPTIONS, USB_DEBUGGING), settings.on)
    }

    @Test fun `showing the last setting ends hiding`() {
        val settings = FakeSettings(USB_DEBUGGING)
        val options = DevOptions(settings, snapshots)
        options.hide()
        options.reveal(USB_DEBUGGING)
        assertFalse(options.isHidden)
        assertEquals(null, snapshots.keys)
    }

    @Test fun `a setting that was off is not turned on by showing it`() {
        val settings = FakeSettings(DEVELOPER_OPTIONS)
        val options = DevOptions(settings, snapshots)
        options.hide()
        options.reveal(WIRELESS_DEBUGGING)
        assertEquals(emptySet<String>(), settings.on)
        assertTrue(options.isHidden)
    }
}
