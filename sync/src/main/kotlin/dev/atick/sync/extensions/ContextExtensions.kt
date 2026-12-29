/*
 * Copyright 2025 Atick Faisal
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.atick.sync.extensions

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.work.ForegroundInfo
import dev.atick.core.extensions.createNotificationChannel
import dev.atick.core.extensions.createProgressNotification
import dev.atick.sync.R

// Service.startForeground does not accept 0 as a notification ID.
private const val SYNC_NOTIFICATION_ID = 1
private const val SYNC_NOTIFICATION_CHANNEL_ID = "SyncNotificationChannel"
private const val MAIN_DEFAULT_INTENT_REQUEST_CODE = 0

/**
 * Foreground information for running sync as a `dataSync` foreground service.
 *
 * The type must match the one declared for WorkManager's `SystemForegroundService` in this
 * module's manifest; Android 14+ rejects a foreground service without a declared type.
 *
 * @param total The total number of items.
 * @param current The current number of items.
 * @return The foreground information for the sync work.
 */
// The constant is inlined at compile time, and WorkManager ignores the type below API 29.
@SuppressLint("InlinedApi")
fun Context.syncForegroundInfo(total: Int, current: Int) = ForegroundInfo(
    SYNC_NOTIFICATION_ID,
    syncWorkNotification(total, current),
    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
)

/**
 * Progress notification for sync work
 *
 * @param total The total number of items.
 * @param current The current number of items.
 * @return The notification for the sync work.
 */
private fun Context.syncWorkNotification(total: Int, current: Int): Notification {
    createNotificationChannel(
        channelId = SYNC_NOTIFICATION_CHANNEL_ID,
        channelName = R.string.sync_work_notification_channel_name,
        channelDescription = R.string.sync_work_notification_channel_description,
        importance = NotificationManager.IMPORTANCE_LOW,
    )

    return createProgressNotification(
        channelId = SYNC_NOTIFICATION_CHANNEL_ID,
        title = R.string.sync_work_notification_title,
        total = total,
        current = current,
        icon = R.drawable.sync_ic_sync,
        pendingIntent = getDefaultIntent(this),
    )
}

/**
 * Returns the default MainActivity intent for the notification
 *
 * @param context The application context.
 * @return The default pending intent for the notification.
 */
private fun getDefaultIntent(context: Context) = PendingIntent.getActivity(
    /* context = */
    context,
    /* requestCode = */
    MAIN_DEFAULT_INTENT_REQUEST_CODE,
    /* intent = */
    Intent().apply {
        setClassName(
            context.packageName,
            "${context.packageName}.MainActivity",
        )
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    },
    /* flags = */
    PendingIntent.FLAG_IMMUTABLE,
)
