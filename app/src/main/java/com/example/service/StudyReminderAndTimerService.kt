package com.example.service

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.model.StudentProfile
import com.example.data.model.TimetableTask
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val NOTIF_TAG = "StudyReminderEngine"
const val CHANNEL_REMINDERS = "study_os_reminders"
const val CHANNEL_TIMER = "study_os_active_timer"
const val CHANNEL_SUMMARY = "study_os_summaries"

const val EXTRA_REMINDER_ID = "extra_reminder_id"
const val EXTRA_REMINDER_TITLE = "extra_reminder_title"
const val EXTRA_REMINDER_BODY = "extra_reminder_body"
const val EXTRA_REMINDER_SOUND = "extra_reminder_sound"
const val EXTRA_REMINDER_VIBE = "extra_reminder_vibe"
const val EXTRA_QUIET_START_H = "extra_quiet_start_h"
const val EXTRA_QUIET_END_H = "extra_quiet_end_h"
const val EXTRA_QUIET_ENABLED = "extra_quiet_enabled"

data class ReminderScheduleStatus(
    val notificationPermissionGranted: Boolean,
    val exactAlarmPermitted: Boolean,
    val scheduledCount: Int,
    val lastSyncedMillis: Long
)

object StudyNotificationHelper {

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val reminderChannel = NotificationChannel(
                CHANNEL_REMINDERS,
                "Study Session & Test Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Advance alerts, session start reminders, revisions, and exam notices."
                enableVibration(true)
            }
            val timerChannel = NotificationChannel(
                CHANNEL_TIMER,
                "Active Study Timer",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing countdown timer and stopwatch progress."
                setSound(null, null)
            }
            val summaryChannel = NotificationChannel(
                CHANNEL_SUMMARY,
                "Daily Summary & Weekly Reports",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily progress recap and weekly planning reminders."
            }
            nm.createNotificationChannel(reminderChannel)
            nm.createNotificationChannel(timerChannel)
            nm.createNotificationChannel(summaryChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun isInsideQuietHours(bedtimeHour: Int, wakeHour: Int): Boolean {
        val nowHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (bedtimeHour > wakeHour) {
            nowHour >= bedtimeHour || nowHour < wakeHour
        } else {
            nowHour in bedtimeHour until wakeHour
        }
    }

    fun triggerTimerCompletionAlert(context: Context, title: String, body: String, sound: Boolean, vibrate: Boolean) {
        ensureChannels(context)
        if (sound) {
            try {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                RingtoneManager.getRingtone(context, uri)?.play()
            } catch (e: Exception) {
                Log.w(NOTIF_TAG, "Unable to play ringtone", e)
            }
        }
        if (vibrate) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                    vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(450L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator.vibrate(VibrationEffect.createOneShot(450L, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(450L)
                    }
                }
            } catch (e: Exception) {
                Log.w(NOTIF_TAG, "Unable to vibrate", e)
            }
        }
        postNotification(context, id = 9901, channelId = CHANNEL_REMINDERS, title = title, body = body)
    }

    fun postNotification(context: Context, id: Int, channelId: String, title: String, body: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            id,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notif)
        } catch (e: SecurityException) {
            Log.w(NOTIF_TAG, "Notification post denied by permission", e)
        }
    }
}

object StudyReminderScheduler {
    private const val PREFS_REMINDERS = "study_os_scheduled_reminders"
    private const val KEY_PAYLOADS = "cached_reminders_json"
    private const val KEY_COUNT = "scheduled_count"
    private const val KEY_LAST_SYNC = "last_synced_ms"

    fun getStatus(context: Context): ReminderScheduleStatus {
        val prefs = context.getSharedPreferences(PREFS_REMINDERS, Context.MODE_PRIVATE)
        return ReminderScheduleStatus(
            notificationPermissionGranted = StudyNotificationHelper.hasNotificationPermission(context),
            exactAlarmPermitted = StudyNotificationHelper.canScheduleExactAlarms(context),
            scheduledCount = prefs.getInt(KEY_COUNT, 0),
            lastSyncedMillis = prefs.getLong(KEY_LAST_SYNC, 0L)
        )
    }

    fun syncReminders(
        context: Context,
        profile: StudentProfile,
        tasks: List<TimetableTask>
    ): ReminderScheduleStatus {
        StudyNotificationHelper.ensureChannels(context)
        val appCtx = context.applicationContext
        val am = appCtx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = appCtx.getSharedPreferences(PREFS_REMINDERS, Context.MODE_PRIVATE)

        // Cancel previously scheduled alarms to prevent duplicate notifications
        val prevJson = prefs.getString(KEY_PAYLOADS, "[]").orEmpty()
        try {
            val prevArr = JSONArray(prevJson)
            for (i in 0 until prevArr.length()) {
                val obj = prevArr.getJSONObject(i)
                val reqCode = obj.optInt("id", -1)
                if (reqCode >= 0) {
                    val cancelIntent = Intent(appCtx, StudyAlarmReceiver::class.java)
                    val pi = PendingIntent.getBroadcast(
                        appCtx,
                        reqCode,
                        cancelIntent,
                        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                    )
                    if (pi != null) {
                        am.cancel(pi)
                        pi.cancel()
                    }
                }
            }
        } catch (_: Exception) {
        }

        if (!StudyNotificationHelper.hasNotificationPermission(appCtx)) {
            prefs.edit().putInt(KEY_COUNT, 0).putString(KEY_PAYLOADS, "[]").apply()
            return getStatus(appCtx)
        }

        val now = System.currentTimeMillis()
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val newArray = JSONArray()
        var scheduledCount = 0

        val pendingTasks = tasks.filter { it.status == "PENDING" && it.activityType != "BREAK" }.take(30)
        pendingTasks.forEachIndexed { idx, task ->
            val startMillis = try {
                sdf.parse("${task.dateKey} ${task.startTime}")?.time
            } catch (_: Exception) {
                null
            } ?: return@forEachIndexed

            // 1. Advance reminder
            if (profile.notifAdvanceEnabled) {
                val advTime = startMillis - profile.reminderAdvanceMinutes * 60_000L
                if (advTime > now + 5_000L) {
                    val reqId = 2000 + idx * 3
                    val title = "Upcoming: ${task.subjectName}"
                    val body = "${task.topicName} (${task.activityEnum().label}) starts in ${profile.reminderAdvanceMinutes} minutes."
                    if (scheduleSingleAlarm(appCtx, am, reqId, advTime, title, body, profile)) {
                        scheduledCount++
                        newArray.put(makeJsonEntry(reqId, advTime, title, body, profile))
                    }
                }
            }

            // 2. Session start reminder
            if (profile.notifSessionStartEnabled && startMillis > now + 5_000L) {
                val reqId = 2000 + idx * 3 + 1
                val title = "Time to start ${task.subjectName}"
                val body = "Begin ${task.topicName} (${task.activityEnum().label}) – ${task.estimatedMinutes} min."
                if (scheduleSingleAlarm(appCtx, am, reqId, startMillis, title, body, profile)) {
                    scheduledCount++
                    newArray.put(makeJsonEntry(reqId, startMillis, title, body, profile))
                }
            }

            // 3. Missed session gentle check-in
            if (profile.notifMissedEnabled) {
                val missedTime = startMillis + (task.estimatedMinutes + 15L) * 60_000L
                if (missedTime > now + 60_000L && missedTime < now + 24 * 3_600_000L) {
                    val reqId = 2000 + idx * 3 + 2
                    val title = "Check-in: ${task.subjectName}"
                    val body = "Did you finish ${task.topicName}? Tap to mark complete or reschedule cleanly."
                    if (scheduleSingleAlarm(appCtx, am, reqId, missedTime, title, body, profile)) {
                        scheduledCount++
                        newArray.put(makeJsonEntry(reqId, missedTime, title, body, profile))
                    }
                }
            }
        }

        prefs.edit()
            .putString(KEY_PAYLOADS, newArray.toString())
            .putInt(KEY_COUNT, scheduledCount)
            .putLong(KEY_LAST_SYNC, now)
            .apply()

        // Periodic WorkManager job for daily summary / weekly planning / revision checks
        val workReq = PeriodicWorkRequestBuilder<StudyDailySummaryWorker>(12, TimeUnit.HOURS).build()
        WorkManager.getInstance(appCtx).enqueueUniquePeriodicWork(
            "study_os_daily_summary_worker",
            ExistingPeriodicWorkPolicy.KEEP,
            workReq
        )

        return getStatus(appCtx)
    }

    fun restoreAlarmsAfterRebootOrTimezone(context: Context) {
        val appCtx = context.applicationContext
        val am = appCtx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = appCtx.getSharedPreferences(PREFS_REMINDERS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PAYLOADS, "[]").orEmpty()
        val now = System.currentTimeMillis()
        var restored = 0
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val triggerAt = obj.optLong("triggerAt", 0L)
                if (triggerAt > now + 5_000L) {
                    val intent = Intent(appCtx, StudyAlarmReceiver::class.java).apply {
                        putExtra(EXTRA_REMINDER_ID, obj.optInt("id"))
                        putExtra(EXTRA_REMINDER_TITLE, obj.optString("title"))
                        putExtra(EXTRA_REMINDER_BODY, obj.optString("body"))
                        putExtra(EXTRA_REMINDER_SOUND, obj.optBoolean("sound", true))
                        putExtra(EXTRA_REMINDER_VIBE, obj.optBoolean("vibe", true))
                        putExtra(EXTRA_QUIET_ENABLED, obj.optBoolean("quietEnabled", true))
                        putExtra(EXTRA_QUIET_START_H, obj.optInt("quietStartH", 23))
                        putExtra(EXTRA_QUIET_END_H, obj.optInt("quietEndH", 6))
                    }
                    val pi = PendingIntent.getBroadcast(
                        appCtx,
                        obj.optInt("id"),
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    scheduleAlarmCompat(appCtx, am, triggerAt, pi)
                    restored++
                }
            }
            prefs.edit().putInt(KEY_COUNT, restored).apply()
        } catch (e: Exception) {
            Log.e(NOTIF_TAG, "Failed restoring alarms", e)
        }
    }

    private fun scheduleSingleAlarm(
        context: Context,
        am: AlarmManager,
        reqId: Int,
        triggerAtMillis: Long,
        title: String,
        body: String,
        profile: StudentProfile
    ): Boolean {
        return try {
            val intent = Intent(context, StudyAlarmReceiver::class.java).apply {
                putExtra(EXTRA_REMINDER_ID, reqId)
                putExtra(EXTRA_REMINDER_TITLE, title)
                putExtra(EXTRA_REMINDER_BODY, body)
                putExtra(EXTRA_REMINDER_SOUND, profile.reminderSoundEnabled)
                putExtra(EXTRA_REMINDER_VIBE, profile.reminderVibrationEnabled)
                putExtra(EXTRA_QUIET_ENABLED, profile.quietHoursEnabled)
                putExtra(EXTRA_QUIET_START_H, profile.sleepBedtimeHour.toInt())
                putExtra(EXTRA_QUIET_END_H, profile.sleepWakeHour.toInt())
            }
            val pi = PendingIntent.getBroadcast(
                context,
                reqId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            scheduleAlarmCompat(context, am, triggerAtMillis, pi)
            true
        } catch (e: Exception) {
            Log.e(NOTIF_TAG, "Unable to schedule alarm $reqId", e)
            false
        }
    }

    private fun scheduleAlarmCompat(context: Context, am: AlarmManager, triggerAtMillis: Long, pi: PendingIntent) {
        if (StudyNotificationHelper.canScheduleExactAlarms(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun makeJsonEntry(
        id: Int,
        triggerAt: Long,
        title: String,
        body: String,
        profile: StudentProfile
    ): JSONObject = JSONObject().apply {
        put("id", id)
        put("triggerAt", triggerAt)
        put("title", title)
        put("body", body)
        put("sound", profile.reminderSoundEnabled)
        put("vibe", profile.reminderVibrationEnabled)
        put("quietEnabled", profile.quietHoursEnabled)
        put("quietStartH", profile.sleepBedtimeHour.toInt())
        put("quietEndH", profile.sleepWakeHour.toInt())
    }
}

class StudyAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED
        ) {
            StudyReminderScheduler.restoreAlarmsAfterRebootOrTimezone(context)
            return
        }
        val quietEnabled = intent.getBooleanExtra(EXTRA_QUIET_ENABLED, true)
        val quietStart = intent.getIntExtra(EXTRA_QUIET_START_H, 23)
        val quietEnd = intent.getIntExtra(EXTRA_QUIET_END_H, 6)
        if (quietEnabled && StudyNotificationHelper.isInsideQuietHours(quietStart, quietEnd)) {
            return
        }
        val id = intent.getIntExtra(EXTRA_REMINDER_ID, 3000)
        val title = intent.getStringExtra(EXTRA_REMINDER_TITLE) ?: "Study OS Reminder"
        val body = intent.getStringExtra(EXTRA_REMINDER_BODY) ?: "Your scheduled study session is ready."
        StudyNotificationHelper.postNotification(context, id, CHANNEL_REMINDERS, title, body)
    }
}

class StudyDailySummaryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        if (!StudyNotificationHelper.hasNotificationPermission(applicationContext)) {
            return Result.success()
        }
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        if (hour in 19..21) {
            StudyNotificationHelper.postNotification(
                context = applicationContext,
                id = 8801,
                channelId = CHANNEL_SUMMARY,
                title = "Daily Study Summary",
                body = "Review today's completed hours, log your sleep schedule, and check tomorrow's revisions."
            )
        } else if (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY && hour in 9..11) {
            StudyNotificationHelper.postNotification(
                context = applicationContext,
                id = 8802,
                channelId = CHANNEL_SUMMARY,
                title = "Weekly Planning & Performance Report",
                body = "How much time can you study this week? Review last week's Planned vs Actual report and generate your new 7-day plan."
            )
        }
        return Result.success()
    }
}

/**
 * Foreground service (specialUse type on API 34+) keeping active study timer accurate in the background
 * with an ongoing status notification.
 */
class StudyTimerService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_START -> {
                StudyNotificationHelper.ensureChannels(this)
                val label = intent.getStringExtra(EXTRA_LABEL) ?: "Focus Session Active"
                val launchIntent = Intent(this, MainActivity::class.java)
                val pi = PendingIntent.getActivity(
                    this,
                    4001,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notification = NotificationCompat.Builder(this, CHANNEL_TIMER)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("Study OS – Active Session")
                    .setContentText(label)
                    .setOngoing(true)
                    .setContentIntent(pi)
                    .build()
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                } catch (e: Exception) {
                    Log.w(NOTIF_TAG, "Foreground service start fallback", e)
                }
            }
        }
        return START_NOT_STICKY
    }

    companion object {
        const val ACTION_START = "com.example.studyos.TIMER_START"
        const val ACTION_STOP = "com.example.studyos.TIMER_STOP"
        const val EXTRA_LABEL = "extra_timer_label"
        private const val NOTIFICATION_ID = 4099

        fun start(context: Context, label: String) {
            val intent = Intent(context, StudyTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_LABEL, label)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.w(NOTIF_TAG, "Unable to start StudyTimerService", e)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, StudyTimerService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }
}
