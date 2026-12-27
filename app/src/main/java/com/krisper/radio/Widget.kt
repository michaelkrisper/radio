package com.krisper.radio

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.SizeF
import android.view.KeyEvent
import android.view.View
import android.widget.RemoteViews

/** Start and stop on the home screen; station and song as well when widened. */
class Widget : AppWidgetProvider() {
    data class Now(val on: Boolean, val station: String, val title: String)

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context)

    companion object {
        private var now: Now? = null

        fun show(context: Context, new: Now) {
            if (new == now) return
            now = new
            draw(context)
        }

        private fun draw(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val me = ComponentName(context, Widget::class.java)
            if (manager.getAppWidgetIds(me).isEmpty()) return
            val small = SizeF(40f, 40f) to views(context, R.layout.widget_small)
            val wide = SizeF(130f, 40f) to views(context, R.layout.widget_wide).apply {
                val shown = now ?: Now(false, lastStation(), "")
                setTextViewText(R.id.widget_station, shown.station)
                setTextViewText(R.id.widget_title, shown.title)
                setViewVisibility(R.id.widget_title, if (shown.title.isEmpty()) View.GONE else View.VISIBLE)
            }
            manager.updateAppWidget(me, RemoteViews(mapOf(small, wide)))
        }

        private fun lastStation(): String = RadioApp.instance.run {
            songs.find(last)?.from ?: (stations.find(last) ?: stations.favorites.value.firstOrNull())?.name
        }.orEmpty()

        private fun views(context: Context, layout: Int) = RemoteViews(context.packageName, layout).apply {
            val on = now?.on == true
            setImageViewResource(R.id.widget_play, if (on) R.drawable.ic_widget_stop else R.drawable.ic_widget_play)
            setContentDescription(R.id.widget_play, context.getString(if (on) R.string.stop else R.string.start))
            setOnClickPendingIntent(R.id.widget_play, playOrStop(context))
            setOnClickPendingIntent(
                R.id.widget_open,
                PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
        }

        /** Like the button on headphones: starts the service even if the app is not running. */
        private fun playOrStop(context: Context): PendingIntent {
            val key = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            val intent = Intent(Intent.ACTION_MEDIA_BUTTON).setClass(context, RadioService::class.java).putExtra(Intent.EXTRA_KEY_EVENT, key)
            return PendingIntent.getForegroundService(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
