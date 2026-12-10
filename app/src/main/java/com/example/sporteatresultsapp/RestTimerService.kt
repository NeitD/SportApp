package com.example.sporteatresultsapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RestTimerState(
    val totalSeconds: Int = 90,
    val remainingSeconds: Int = 90,
    val isRunning: Boolean = false,
    val isFinished: Boolean = false
)

class RestTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null
    private lateinit var notificationManager: NotificationManager
    private var isForegroundActive = false
    private var isNotificationDismissed = false

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val total = intent.getIntExtra(EXTRA_TOTAL_SECONDS, _state.value.totalSeconds)
                val remaining = intent.getIntExtra(EXTRA_REMAINING_SECONDS, total)
                isNotificationDismissed = false
                startTimer(total, remaining)
            }
            ACTION_PAUSE -> pauseTimer()
            ACTION_RESUME -> {
                isNotificationDismissed = false
                startTimer(_state.value.totalSeconds, _state.value.remainingSeconds)
            }
            ACTION_RESET -> {
                val total = intent.getIntExtra(EXTRA_TOTAL_SECONDS, _state.value.totalSeconds)
                resetTimer(total)
            }
            ACTION_DISMISS -> {
                isNotificationDismissed = true
            }
        }
        return START_NOT_STICKY
    }

    private fun startTimer(totalSeconds: Int, remainingSeconds: Int) {
        if (totalSeconds <= 0 || remainingSeconds <= 0) return

        timerJob?.cancel()
        notificationManager.cancel(DONE_NOTIFICATION_ID)

        val endElapsedMillis = SystemClock.elapsedRealtime() + remainingSeconds * 1000L
        val initialState = RestTimerState(
            totalSeconds = totalSeconds,
            remainingSeconds = remainingSeconds,
            isRunning = true,
            isFinished = false
        )
        _state.value = initialState

        val notification = buildLiveNotification(initialState)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        isForegroundActive = true

        timerJob = serviceScope.launch {
            while (_state.value.isRunning && _state.value.remainingSeconds > 0) {
                delay(1000L)
                val leftMillis = endElapsedMillis - SystemClock.elapsedRealtime()
                val nextSeconds = ((leftMillis + 500L) / 1000L).toInt().coerceAtLeast(0)

                val updated = _state.value.copy(
                    remainingSeconds = nextSeconds,
                    isRunning = nextSeconds > 0,
                    isFinished = nextSeconds == 0
                )
                _state.value = updated

                if (nextSeconds == 0) {
                    onTimerFinished()
                    break
                } else if (!isNotificationDismissed) {
                    notificationManager.notify(NOTIFICATION_ID, buildLiveNotification(updated))
                }
            }
        }
    }

    private fun pauseTimer() {
        timerJob?.cancel()
        val paused = _state.value.copy(isRunning = false)
        _state.value = paused
        if (isForegroundActive && !isNotificationDismissed) {
            notificationManager.notify(NOTIFICATION_ID, buildLiveNotification(paused))
        }
    }

    private fun resetTimer(totalSeconds: Int) {
        timerJob?.cancel()
        isNotificationDismissed = false
        notificationManager.cancel(DONE_NOTIFICATION_ID)
        _state.value = RestTimerState(
            totalSeconds = totalSeconds,
            remainingSeconds = totalSeconds,
            isRunning = false,
            isFinished = false
        )
        stopForegroundService()
    }

    private fun onTimerFinished() {
        stopForegroundService()

        val doneNotification = NotificationCompat.Builder(this, CHANNEL_DONE_ID)
            .setSmallIcon(R.drawable.gym)
            .setContentTitle("Отдых окончен!")
            .setContentText("Пора к следующему подходу")
            .setContentIntent(createOpenAppIntent())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        notificationManager.notify(DONE_NOTIFICATION_ID, doneNotification)
    }

    private fun stopForegroundService() {
        if (isForegroundActive) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isForegroundActive = false
        }
        notificationManager.cancel(NOTIFICATION_ID)
        stopSelf()
    }

    private fun buildLiveNotification(state: RestTimerState): Notification {
        val total = state.totalSeconds.coerceAtLeast(1)
        val elapsed = (total - state.remainingSeconds).coerceIn(0, total)
        val formattedTime = formatTime(state.remainingSeconds)

        val toggleAction = if (state.isRunning) {
            NotificationCompat.Action.Builder(
                0,
                "Пауза",
                servicePendingIntent(ACTION_PAUSE, REQUEST_CODE_PAUSE)
            ).build()
        } else {
            NotificationCompat.Action.Builder(
                0,
                "Продолжить",
                servicePendingIntent(ACTION_RESUME, REQUEST_CODE_RESUME)
            ).build()
        }

        val resetAction = NotificationCompat.Action.Builder(
            0,
            "Сброс",
            servicePendingIntent(ACTION_RESET, REQUEST_CODE_RESET)
        ).build()

        val progressStyle = NotificationCompat.ProgressStyle()
            .setProgress(elapsed)
            .setProgressSegments(
                listOf(
                    NotificationCompat.ProgressStyle.Segment(total)
                )
            )

        val builder = NotificationCompat.Builder(this, CHANNEL_LIVE_ID)
            .setSmallIcon(R.drawable.gym)
            .setContentTitle("Таймер отдыха")
            .setContentText(
                if (state.isRunning) "Осталось $formattedTime" else "Пауза • $formattedTime"
            )
            .setSubText("Тренировка")
            .setContentIntent(createOpenAppIntent())
            .setDeleteIntent(servicePendingIntent(ACTION_DISMISS, REQUEST_CODE_DISMISS))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(if (state.isRunning) formattedTime else "Пауза")
            .setStyle(progressStyle)
            .addAction(toggleAction)
            .addAction(resetAction)

        if (state.isRunning) {
            val endTimeMillis = System.currentTimeMillis() + state.remainingSeconds * 1000L
            builder
                .setWhen(endTimeMillis)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        } else {
            builder
                .setShowWhen(false)
                .setUsesChronometer(false)
        }

        return builder.build()
    }

    private fun createOpenAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            REQUEST_CODE_OPEN_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, RestTimerService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val liveChannel = NotificationChannel(
                CHANNEL_LIVE_ID,
                "Таймер отдыха (Live)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Текущий отсчёт времени отдыха между подходами"
                setShowBadge(false)
            }

            val doneChannel = NotificationChannel(
                CHANNEL_DONE_ID,
                "Окончание отдыха",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Сигнал о завершении таймера отдыха"
            }

            notificationManager.createNotificationChannel(liveChannel)
            notificationManager.createNotificationChannel(doneChannel)
        }
    }

    override fun onDestroy() {
        timerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_LIVE_ID = "rest_timer_live_channel"
        private const val CHANNEL_DONE_ID = "rest_timer_done_channel"
        private const val NOTIFICATION_ID = 1001
        private const val DONE_NOTIFICATION_ID = 1002

        private const val REQUEST_CODE_OPEN_APP = 100
        private const val REQUEST_CODE_PAUSE = 101
        private const val REQUEST_CODE_RESUME = 102
        private const val REQUEST_CODE_RESET = 103
        private const val REQUEST_CODE_DISMISS = 104

        const val ACTION_START = "com.example.sporteatresultsapp.TIMER_START"
        const val ACTION_PAUSE = "com.example.sporteatresultsapp.TIMER_PAUSE"
        const val ACTION_RESUME = "com.example.sporteatresultsapp.TIMER_RESUME"
        const val ACTION_RESET = "com.example.sporteatresultsapp.TIMER_RESET"
        const val ACTION_DISMISS = "com.example.sporteatresultsapp.TIMER_DISMISS"

        const val EXTRA_TOTAL_SECONDS = "extra_total_seconds"
        const val EXTRA_REMAINING_SECONDS = "extra_remaining_seconds"

        private val _state = MutableStateFlow(RestTimerState())
        val state: StateFlow<RestTimerState> = _state.asStateFlow()

        fun start(context: Context, totalSeconds: Int, remainingSeconds: Int = totalSeconds) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TOTAL_SECONDS, totalSeconds)
                putExtra(EXTRA_REMAINING_SECONDS, remainingSeconds)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) {
            if (_state.value.isRunning) {
                val intent = Intent(context, RestTimerService::class.java).apply {
                    action = ACTION_PAUSE
                }
                context.startService(intent)
            }
        }

        fun reset(context: Context, totalSeconds: Int) {
            val current = _state.value
            val hasActiveService = current.isRunning ||
                (current.remainingSeconds < current.totalSeconds && !current.isFinished)

            if (hasActiveService) {
                val intent = Intent(context, RestTimerService::class.java).apply {
                    action = ACTION_RESET
                    putExtra(EXTRA_TOTAL_SECONDS, totalSeconds)
                }
                context.startService(intent)
            } else {
                val nm = context.getSystemService(NotificationManager::class.java)
                nm.cancel(DONE_NOTIFICATION_ID)
                _state.value = RestTimerState(
                    totalSeconds = totalSeconds,
                    remainingSeconds = totalSeconds,
                    isRunning = false,
                    isFinished = false
                )
            }
        }

        fun updatePreset(totalSeconds: Int) {
            val current = _state.value
            if (!current.isRunning && current.remainingSeconds == current.totalSeconds && !current.isFinished) {
                _state.value = RestTimerState(
                    totalSeconds = totalSeconds,
                    remainingSeconds = totalSeconds,
                    isRunning = false,
                    isFinished = false
                )
            }
        }

        private fun formatTime(seconds: Int): String {
            val min = seconds / 60
            val sec = seconds % 60
            return String.format(Locale.getDefault(), "%02d:%02d", min, sec)
        }
    }
}
