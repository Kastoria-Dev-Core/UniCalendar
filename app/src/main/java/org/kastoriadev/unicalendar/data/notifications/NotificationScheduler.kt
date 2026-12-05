package org.kastoriadev.unicalendar.data.notifications

import org.kastoriadev.unicalendar.domain.model.CalendarEvent
import org.kastoriadev.unicalendar.domain.model.NotificationSettings

interface NotificationScheduler {
    fun syncReminders(visibleEvents: List<CalendarEvent>, settings: NotificationSettings)
    fun cancelAll()
    fun sendTestNotification(settings: NotificationSettings): Boolean
}

object NoOpNotificationScheduler : NotificationScheduler {
    override fun syncReminders(visibleEvents: List<CalendarEvent>, settings: NotificationSettings) = Unit
    override fun cancelAll() = Unit
    override fun sendTestNotification(settings: NotificationSettings): Boolean = false
}
