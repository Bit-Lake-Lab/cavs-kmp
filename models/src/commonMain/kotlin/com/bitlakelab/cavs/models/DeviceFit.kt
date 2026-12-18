package com.bitlakelab.cavs.models

import kotlin.math.roundToLong

/** Whether a model fits a device, and why not when it does not. */
data class Fit(
    /** Whether the model fits. */
    val fits: Boolean,
    /** The RAM the entry asks for, in bytes (0 when it says nothing). */
    val requiredBytes: Long,
    /** The device's RAM, in bytes (0 when unknown). */
    val deviceBytes: Long,
    /** Why it does not fit, or a caveat when it fits; `null` when there is nothing to say. */
    val reason: String?,
)

/**
 * Whether a catalog entry fits a device's memory: its `minRamGb` when the catalog gives one,
 * else about 1.3 times its download size, with a 10 % allowance for the RAM a device reports
 * below what it is sold with.
 */
object DeviceFit {
    private const val GB = 1_000_000_000.0

    /**
     * Phones report a little less RAM than they are sold with (the kernel and the
     * firmware keep some): a 12 GB phone says about 11.2 GiB. A device within this
     * share of the requirement still fits.
     */
    private const val SLACK = 0.90

    /** RAM a model with no stated minimum needs, as a multiple of its download size. */
    private const val SIZE_FACTOR = 1.3

    /**
     * Whether [entry] fits a device with [deviceRamBytes] of RAM (its total memory:
     * `ActivityManager.MemoryInfo.totalMem` on Android, `NSProcessInfo.physicalMemory` on
     * iOS, the machine's on a desktop). An unknown RAM (0 or less) fits, with a caveat.
     */
    fun check(entry: CatalogEntry, deviceRamBytes: Long): Fit {
        val required = when {
            entry.minRamGb != null -> (entry.minRamGb * GB).roundToLong()
            entry.bytes > 0 -> (entry.bytes * SIZE_FACTOR).roundToLong()
            else -> 0L
        }
        if (deviceRamBytes <= 0) {
            return Fit(true, required, 0, "this device's RAM is unknown")
        }
        if (required <= 0) return Fit(true, 0, deviceRamBytes, null)
        if (deviceRamBytes >= required * SLACK) return Fit(true, required, deviceRamBytes, null)
        val why = if (entry.minRamGb != null) {
            "${entry.displayName} needs at least ${gb(required)} of RAM; this device has ${gb(deviceRamBytes)}"
        } else {
            "${entry.displayName} (${gb(entry.bytes)}) needs about ${gb(required)} of RAM; this device has ${gb(deviceRamBytes)}"
        }
        return Fit(false, required, deviceRamBytes, why)
    }

    private fun gb(bytes: Long): String {
        val tenths = (bytes / GB * 10).roundToLong()
        return if (tenths % 10 == 0L) "${tenths / 10} GB" else "${tenths / 10}.${tenths % 10} GB"
    }
}
