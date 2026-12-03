package app.readyin.ui

import android.content.Context
import app.readyin.R

fun formatDuration(context: Context, seconds: Int): String {
    val minutes = (seconds + 30) / 60
    return when {
        seconds < 60 -> context.getString(R.string.seconds, seconds.coerceAtLeast(0))
        minutes < 60 -> context.getString(R.string.minutes, minutes)
        else -> context.getString(R.string.hours_minutes, minutes / 60, minutes % 60)
    }
}
