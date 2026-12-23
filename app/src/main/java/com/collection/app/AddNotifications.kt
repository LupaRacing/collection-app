package com.collection.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.collection.app.data.Activity
import com.collection.app.data.Repository
import java.util.concurrent.TimeUnit

/**
 * Notifie les ajouts (pièce, livre, collection) faits par les autres membres.
 * Sans serveur : en direct tant que l'appli tourne, sinon par une vérification
 * d'Android toutes les ~15 minutes ([CheckWorker]).
 */
object AddNotifications {
    private const val CHANNEL = "ajouts"

    /** Pas de notification quand on regarde déjà l'appli. */
    @Volatile var appVisible = false

    fun schedule(context: Context) {
        val work = PeriodicWorkRequestBuilder<CheckWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("ajouts", ExistingPeriodicWorkPolicy.KEEP, work)
    }

    fun isAddition(a: Activity) = a.text.startsWith("a ajouté") && !a.text.startsWith("a ajouté une photo")

    /** Notifie une seule fois chaque ajout plus récent que le dernier déjà vu. */
    @Synchronized
    fun check(context: Context, code: String, me: String, activity: List<Activity>) {
        val prefs = context.getSharedPreferences("collection", Context.MODE_PRIVATE)
        val key = "notified_$code"
        val latest = activity.mapNotNull { it.at?.time }.maxOrNull() ?: return
        val last = prefs.getLong(key, -1L)
        prefs.edit().putLong(key, maxOf(latest, last)).apply()
        if (last < 0 || appVisible) return // 1re fois sur ce téléphone : pas tout l'historique
        val fresh = activity.filter { it.who != me && isAddition(it) && (it.at?.time ?: 0L) > last }.reversed()
        if (fresh.isEmpty() || !allowed(context)) return

        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Ajouts du groupe", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val lines = fresh.map { "${it.who} ${it.text}" }
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (fresh.size == 1) "Nouvel ajout" else "${fresh.size} nouveaux ajouts")
            .setContentText(lines.last())
            .setStyle(NotificationCompat.InboxStyle().also { s -> lines.takeLast(6).forEach { s.addLine(it) } })
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // Une seule notification, remplacée à chaque nouvel ajout : pas de pile de 20 notifications.
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(1, n)
    }

    private fun allowed(context: Context) =
        android.os.Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val prefs = applicationContext.getSharedPreferences("collection", Context.MODE_PRIVATE)
            val code = prefs.getString("code", null) ?: return Result.success()
            val me = prefs.getString("name", "") ?: ""
            return runCatching {
                val repo = Repository()
                repo.ensureSignedIn()
                check(applicationContext, code, me, repo.recentActivity(code))
            }.fold({ Result.success() }, { Result.retry() })
        }
    }
}
