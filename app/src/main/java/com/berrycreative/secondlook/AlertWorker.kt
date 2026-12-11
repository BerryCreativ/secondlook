package com.berrycreative.secondlook

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.berrycreative.secondlook.data.AlertRules
import com.berrycreative.secondlook.data.CoinGecko
import com.berrycreative.secondlook.data.Watchlist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Every 15 minutes: price every watched token in one CoinGecko call and notify when a rule trips. */
class AlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val list = Watchlist(applicationContext)
        val items = list.all()
        if (items.isEmpty()) return@withContext Result.success()
        val quotes = runCatching { CoinGecko.quotes(items.map { it.address }) }.getOrElse { return@withContext Result.retry() }
        val now = System.currentTimeMillis()
        for (item in items) {
            val q = quotes[item.address] ?: continue
            val text = AlertRules.check(item, q.priceUsd, q.liquidityUsd) ?: continue
            if (now - item.lastNotifiedAtMs < TimeUnit.HOURS.toMillis(1)) continue // at most one alert per token per hour
            if (notify(applicationContext, item.address, text)) list.upsert(item.copy(lastNotifiedAtMs = now))
        }
        Result.success()
    }

    companion object {
        const val CHANNEL = "alerts"
        private const val PERIODIC = "watchlist-periodic"

        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<AlertWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun runNow(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork("watchlist-now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<AlertWorker>().build())
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(CHANNEL, "Watchlist alerts", NotificationManager.IMPORTANCE_HIGH)
                context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
            }
        }

        /** Returns true only when the notification was actually posted. */
        fun notify(context: Context, address: String, text: String): Boolean {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
            ensureChannel(context)
            val open = Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_ADDRESS, address)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(context, address.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_secondlook)
                .setContentTitle("Secondlook alert")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text + " Tap to re-check it."))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(address.hashCode(), n)
            return true
        }
    }
}
