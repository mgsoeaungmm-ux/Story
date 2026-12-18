package com.example.data.media

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.StatFs

enum class ExportResolutionPreset(
    val id: String,
    val width: Int,
    val height: Int,
    val label: String,
    val bitrateBps: Int
) {
    HD_720P(
        id = "720x1280",
        width = 720,
        height = 1280,
        label = "720 × 1280 (Default • 9:16)",
        bitrateBps = 4_000_000
    ),
    FHD_1080P(
        id = "1080x1920",
        width = 1080,
        height = 1920,
        label = "1080 × 1920 (Full HD • 9:16)",
        bitrateBps = 8_000_000
    );

    companion object {
        fun fromId(id: String): ExportResolutionPreset =
            entries.firstOrNull { it.id == id } ?: HD_720P
    }
}

data class DeviceCapabilityReport(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val freeStorageMb: Long,
    val supports1080pHardwareAvc: Boolean,
    val is1080pAllowed: Boolean,
    val reason1080p: String,
    val ffmpegCompatibilityNote: String,
    val ffmpegLicenseNote: String
)

object DeviceCapabilityInspector {

    fun inspect(context: Context): DeviceCapabilityReport {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(0L)
        val availableRamMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)

        val freeStorageMb = runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)
        }.getOrDefault(0L)

        val supports1080pAvc = check1080pAvcSupport()
        val ramSufficient = totalRamMb >= 3200L || availableRamMb >= 900L
        val storageSufficient = freeStorageMb >= 250L
        val allow1080p = supports1080pAvc && ramSufficient && storageSufficient

        val reason = when {
            !supports1080pAvc -> "1080×1920 H.264 encoder is not supported by this device's MediaCodec."
            !ramSufficient -> "Insufficient RAM (${totalRamMb} MB total / ${availableRamMb} MB free) for safe 1080p rendering. Using 720×1280."
            !storageSufficient -> "Low storage (${freeStorageMb} MB free). Free at least 250 MB for 1080p export."
            else -> "Device qualified for 1080×1920 hardware export (${totalRamMb} MB RAM, ${freeStorageMb} MB free)."
        }

        return DeviceCapabilityReport(
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            freeStorageMb = freeStorageMb,
            supports1080pHardwareAvc = supports1080pAvc,
            is1080pAllowed = allow1080p,
            reason1080p = reason,
            ffmpegCompatibilityNote = "FFmpegKit Maintained 8.1.9 (Android API 26+, 16 KB page-size aligned, MediaCodec H.264 + AAC)",
            ffmpegLicenseNote = "LGPL-3.0 (Non-GPL variant; safe for Android APK distribution without GPL-3.0 copyleft)"
        )
    }

    fun hasEnoughStorageForRender(context: Context, durationMs: Long, preset: ExportResolutionPreset): Boolean {
        val freeMb = runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)
        }.getOrDefault(0L)
        val estimatedMb = ((durationMs / 1000.0) * (preset.bitrateBps / 8_000_000.0) * 2.5).toLong() + 40L
        return freeMb >= estimatedMb
    }

    private fun check1080pAvcSupport(): Boolean {
        return runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            list.codecInfos.any { info ->
                if (!info.isEncoder) return@any false
                info.supportedTypes.any { type ->
                    if (!type.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true)) return@any false
                    val caps = runCatching { info.getCapabilitiesForType(type) }.getOrNull()
                    val vCaps = caps?.videoCapabilities ?: return@any false
                    vCaps.isSizeSupported(1080, 1920)
                }
            }
        }.getOrDefault(false)
    }
}
