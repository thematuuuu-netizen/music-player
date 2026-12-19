package com.spike.glass.design.permission

/** Platform-independent decision for the app's single audio-permission button. */
enum class AudioPermissionAction {
    ALREADY_GRANTED,
    REQUEST_SYSTEM_DIALOG,
    OPEN_APP_SETTINGS,
}

object AudioPermissionFlow {
    fun action(
        permissionGranted: Boolean,
        hasRequestedBefore: Boolean,
        shouldShowSystemRationale: Boolean,
    ): AudioPermissionAction = when {
        permissionGranted -> AudioPermissionAction.ALREADY_GRANTED
        !hasRequestedBefore || shouldShowSystemRationale -> AudioPermissionAction.REQUEST_SYSTEM_DIALOG
        else -> AudioPermissionAction.OPEN_APP_SETTINGS
    }
}
