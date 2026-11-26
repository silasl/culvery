package uk.co.siland.culvery.provider.door_reolink

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uk.co.siland.culvery.capability.door.BitmapSnapshot
import uk.co.siland.culvery.capability.door.DoorEventSink
import uk.co.siland.culvery.capability.door.DoorKind
import uk.co.siland.culvery.capability.door.DoorNotice
import uk.co.siland.culvery.core.plugin.WallClock

/** Debug builds (26 §8): with no Home Assistant link both connect steps read done, and [SampleDoorbellReceiver] raises events. */
object SampleDoorbell {
    const val ENABLED = true
    const val ACTION = "uk.co.siland.culvery.debug.DOORBELL"
    const val EXTRA_KIND = "kind"
    const val RING = "ring"
    const val MOTION = "motion"
    const val PICTURE_AFTER_MS = 2_000L
}

/**
 * Debug only: a ring or movement as the doorbell would raise it, the picture two seconds after the notice:
 * `adb shell "am broadcast -n uk.co.siland.culvery/uk.co.siland.culvery.provider.door_reolink.SampleDoorbellReceiver -a uk.co.siland.culvery.debug.DOORBELL --es kind ring"`
 * (`--es kind motion` for movement).
 */
class SampleDoorbellReceiver : BroadcastReceiver() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun doorbellSink(): DoorEventSink

        fun doorbellClock(): WallClock
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SampleDoorbell.ACTION) return
        val (key, kind) = when (intent.getStringExtra(SampleDoorbell.EXTRA_KIND)) {
            SampleDoorbell.RING -> "reolink.ring" to DoorKind.RING
            SampleDoorbell.MOTION -> "reolink.motion" to DoorKind.MOTION
            else -> return
        }
        val deps = EntryPointAccessors.fromApplication(context.applicationContext, Dependencies::class.java)
        val now = deps.doorbellClock().nowMillis()
        val notice = DoorNotice(key, now, kind, device = "", whenMillis = now)
        deps.doorbellSink().heard(now)
        deps.doorbellSink().post(notice)
        val pending = goAsync()
        val resources = context.applicationContext.resources
        CoroutineScope(Dispatchers.Default).launch {
            try {
                delay(SampleDoorbell.PICTURE_AFTER_MS)
                val picture = BitmapFactory.decodeResource(resources, R.drawable.sample_doorbell)
                deps.doorbellSink().post(notice.copy(snapshot = BitmapSnapshot(picture)))
            } finally {
                pending.finish()
            }
        }
    }
}
