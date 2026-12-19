package pl.kozaps.netwatcher.ui.common

import pl.kozaps.netwatcher.monitor.domain.bytesToMb
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Formats bytes as decimal megabytes with one decimal place. */
fun formatMb(bytes: Long): String = String.format(Locale.getDefault(), "%.1f", bytesToMb(bytes))

/** Formats an epoch-millis timestamp as a short local date and time. */
fun formatDateTime(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(millis))
