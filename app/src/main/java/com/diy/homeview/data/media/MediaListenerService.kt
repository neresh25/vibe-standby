package com.diy.homeview.data.media

import android.service.notification.NotificationListenerService

/**
 * Does nothing itself. Android only lets an app read other apps' media sessions (what Spotify shows on the lock
 * screen) when it has an enabled notification listener, so this exists to be that component. The user turns it on
 * once in Settings > Notification access.
 */
class MediaListenerService : NotificationListenerService()
