package pl.kozaps.netwatcher.monitor.domain

/** Number of bytes in one megabyte. This app uses decimal megabytes (1 MB = 1,000,000 bytes). */
const val BYTES_PER_MB: Long = 1_000_000L

/** Converts megabytes to bytes. */
fun mbToBytes(mb: Int): Long = mb.toLong() * BYTES_PER_MB

/** Converts bytes to (fractional) megabytes. */
fun bytesToMb(bytes: Long): Double = bytes.toDouble() / BYTES_PER_MB

/** Converts minutes to milliseconds. */
fun minutesToMillis(minutes: Int): Long = minutes.toLong() * 60_000L
