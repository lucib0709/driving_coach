package ro.drivingcoach.platform.recording

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import ro.drivingcoach.core.domain.RecordingStatus

// Glanceable and non-interactive while driving: elapsed time and source count only. No speed, place or event detail.
internal object RecordingNotification {
    const val ID = 4101
    private const val CHANNEL = "recording"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel =
            NotificationChannel(CHANNEL, context.getString(R.string.recording_channel_name), NotificationManager.IMPORTANCE_LOW)
        channel.description = context.getString(R.string.recording_channel_description)
        channel.setShowBadge(false)
        manager.createNotificationChannel(channel)
    }

    // startedWallMillis anchors the system chronometer, so the shade shows live elapsed time without further updates.
    fun build(
        context: Context,
        status: RecordingStatus,
        startedWallMillis: Long,
    ): Notification {
        ensureChannel(context)
        val text =
            when (status) {
                is RecordingStatus.Recording -> {
                    val total = status.sources.size.coerceAtLeast(status.liveSources.size)
                    val id = if (status.degraded) R.string.recording_degraded else R.string.recording_sources
                    context.getString(id, status.liveSources.size, total)
                }
                else -> context.getString(R.string.recording_starting)
            }
        val builder =
            Notification
                .Builder(context, CHANNEL)
                .setSmallIcon(Icon.createWithResource(context, context.applicationInfo.icon))
                .setContentTitle(context.getString(R.string.recording_title))
                .setContentText(text)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(true)
                .setWhen(startedWallMillis)
                .setUsesChronometer(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            builder.setContentIntent(PendingIntent.getActivity(context, 2, launch, FLAGS))
        }
        builder.addAction(
            Notification.Action
                .Builder(
                    null,
                    context.getString(R.string.action_stop),
                    PendingIntent.getService(context, 1, intent(context, RecordingForegroundService.ACTION_STOP), FLAGS),
                ).build(),
        )
        return builder.build()
    }

    // Explicit and immutable, so no other app can redirect or edit it. The service re-checks that a live owner exists.
    private fun intent(
        context: Context,
        action: String,
    ) = Intent(context, RecordingForegroundService::class.java).setAction(action)

    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
}
