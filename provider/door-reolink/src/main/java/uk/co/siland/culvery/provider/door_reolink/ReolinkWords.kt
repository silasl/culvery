package uk.co.siland.culvery.provider.door_reolink

internal const val LINK_STEP = "Home Assistant linked"
internal const val LINK_STEP_LINE = "Link it in Settings › Home Assistant."
internal const val FOUND_STEP = "Doorbell found in Home Assistant"
internal const val FOUND_STEP_LINE = "Add the Reolink doorbell to Home Assistant with its Reolink integration."
internal const val CANT_FIND = "Culvery can’t find a Reolink doorbell in Home Assistant. Add it there, then check Settings › Door."
internal const val CANT_REACH = "Home Assistant can’t reach the doorbell. Check its battery and its Wi-Fi."
internal const val NO_PICTURE = "Rings show without a picture. Turn on the doorbell’s ‘Snapshots fluent’ camera in Home Assistant."

internal fun batteryLow(percent: Int) = "The doorbell’s battery is at $percent%. Charge it."
