package com.rovian.capture.account

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rovian.capture.R
import java.util.concurrent.TimeUnit

/**
 * Automatic backup to Vale. Three ways in, one worker:
 *  - a watch on the photo library, which wakes it shortly after you take a photo or save a video;
 *  - a check every six hours, in case a watch was missed;
 *  - "Back up now" from the Vale screen.
 * It runs on Wi-Fi only unless you allow mobile data, and only while you're signed in with your Rovian ID.
 */
object AutoBackup {
    private const val NOW = "capture-backup-now"
    private const val WATCH = "capture-backup-watch"
    private const val PERIODIC = "capture-backup-periodic"
    const val TAG_WATCH = "watch"

    private fun network(ctx: Context): Constraints.Builder {
        val cloud = CaptureCloud.get(ctx)
        return Constraints.Builder().setRequiredNetworkType(if (cloud.mobileData.value) NetworkType.CONNECTED else NetworkType.UNMETERED)
    }

    /** Puts the schedule in line with the settings: on when signed in with automatic backup on, off otherwise. */
    fun sync(ctx: Context) {
        val cloud = CaptureCloud.get(ctx)
        if (cloud.id.user.value == null || !cloud.auto.value) { cancel(ctx); return }
        val wm = WorkManager.getInstance(ctx)
        wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<BackupWorker>(6, TimeUnit.HOURS).setConstraints(network(ctx).setRequiresBatteryNotLow(true).build()).build())
        watch(ctx)
    }

    /** Wakes the worker after new photos or videos land in the library (re-armed after every run). */
    fun watch(ctx: Context) {
        val c = network(ctx)
            .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
            .addContentUriTrigger(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
            .setTriggerContentUpdateDelay(20, TimeUnit.SECONDS)
            .setTriggerContentMaxDelay(2, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(WATCH, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<BackupWorker>().setConstraints(c).addTag(TAG_WATCH).build())
    }

    fun now(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<BackupWorker>().setConstraints(network(ctx).build()).build())
    }

    fun stopNow(ctx: Context) { WorkManager.getInstance(ctx).cancelUniqueWork(NOW) }

    fun cancel(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        wm.cancelUniqueWork(NOW); wm.cancelUniqueWork(WATCH); wm.cancelUniqueWork(PERIODIC)
    }
}

class BackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    private val nm = ctx.getSystemService(NotificationManager::class.java)

    override suspend fun doWork(): Result {
        val cloud = CaptureCloud.get(applicationContext)
        if (TAG_WATCH_IN(tags)) AutoBackup.watch(applicationContext)   // keep watching for the next photo
        if (cloud.id.user.value == null) return Result.success()
        // A long backup runs as a foreground job with a progress notification, so Android lets it finish.
        runCatching { setForeground(info(0, 0)) }
        var last = 0L
        val end = cloud.runBackup { done, total ->
            val now = System.currentTimeMillis()
            if (now - last > 1500 || done == total) { last = now; runCatching { setForeground(info(done, total)) } }
        }
        return when (end) {
            is Backup.Stopped -> Result.retry()
            else -> Result.success()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = info(0, 0)

    private fun info(done: Int, total: Int): ForegroundInfo {
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Backup to Vale", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shows while Capture backs up your photos to Vale"
        })
        val n = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_capture_aperture)
            .setContentTitle(if (total == 0) "Backing up to Vale" else "Backing up to Vale: $done of $total")
            .setContentText("Your photos, kept safe with your Rovian ID")
            .setProgress(total.coerceAtLeast(0), done, total == 0)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(ID, n)
    }

    private companion object {
        const val CHANNEL = "backup"
        const val ID = 41
        fun TAG_WATCH_IN(tags: Set<String>) = AutoBackup.TAG_WATCH in tags
    }
}
