package app.hush

/** The settings apps look at. The order matters: settings come back in it, and are hidden in reverse. */
enum class Mode(val key: String, val title: String, val short: String) {
    Developer("development_settings_enabled", "Developer options", "Developer"),
    Usb("adb_enabled", "USB debugging", "USB"),
    Wireless("adb_wifi_enabled", "Wireless debugging", "Wireless"),
}
