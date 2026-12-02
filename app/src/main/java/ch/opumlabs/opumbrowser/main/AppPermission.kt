package ch.opumlabs.opumbrowser.main

/** Permissions the app checks with [AppIntents.lacksPermission]. */
enum class AppPermission {
    CAMERA,
    MICROPHONE,
    LOCATION,
    NOTIFICATIONS,
    PICTURE_IN_PICTURE,
    APP_INSTALLS;

    companion object {
        /** Intent extra that names the permission [MainPermission] opens the system screen for. */
        const val EXTRA = "EXTRA_PERMISSION"

        fun fromName(name: String?): AppPermission? = entries.firstOrNull { it.name == name }
    }
}
