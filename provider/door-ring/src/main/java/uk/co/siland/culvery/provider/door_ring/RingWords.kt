package uk.co.siland.culvery.provider.door_ring

internal const val ACCESS_STEP = "Allow notification access"
internal const val ACCESS_STEP_LINE = "Opens Android’s notification access, where you allow Culvery."
internal const val OPEN_NOTIFICATION_ACCESS = "open notification access"
internal const val CAPTURE_LINE = "Writes each notification’s details to the tablet’s log for 30 minutes, so Culvery can learn to read them."
internal const val NOTIFICATION_ACCESS_MISSING =
    "Culvery can’t open notification access. Choose Settings › App settings › Tablet lock › Use other apps, then allow Culvery in the tablet’s Settings › Notifications."

internal fun appStep(service: String) = "$service app installed and signed in"
internal fun checkNotifications(service: String) = "Check $service’s notifications"

/** 5 §6's first two messages; the third, for notices Culvery can't read, is the Door feature's. */
internal fun accessOff(service: String) = "Culvery can’t see $service’s notifications. Allow notification access in Settings › Door."
internal fun appMissing(service: String) = "The $service app isn’t on this tablet. Install it and sign in, then check Settings › Door."
