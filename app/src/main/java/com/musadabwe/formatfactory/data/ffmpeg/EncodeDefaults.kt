package com.musadabwe.formatfactory.data.ffmpeg

/**
 * Encode defaults chosen by the app instead of the user. Pure: no Android
 * dependencies, so the policy is unit-testable.
 *
 * CRF is used only for encoders that honour it. Software encoders such as
 * libopenh264/libkvazaar silently ignore `-crf` and fall back to their own
 * (very low) default bitrate, so they get an explicit resolution-derived
 * target bitrate instead.
 */
object EncodeDefaults {

    const val CRF = 23

    /** Encoders whose FFmpeg wrapper implements `-crf`. */
    private val CRF_CAPABLE_ENCODERS = setOf(
        "libx264",
        "libx265",
        "libvpx-vp9",
        "libaom-av1",
        "libsvtav1",
        "librav1e"
    )

    /**
     * True when [encoderName] honours `-crf`. Hardware encoders
     * (`*_mediacodec`, `*_v4l2m2m`) are not in the list and therefore false.
     */
    fun encoderSupportsCrf(encoderName: String?): Boolean {
        if (encoderName == null) return false
        return CRF_CAPABLE_ENCODERS.contains(encoderName.trim().lowercase())
    }

    /**
     * Target video bitrate for encoders that ignore CRF, derived from the
     * SHORT side of the output so anamorphic/long-frame output is sized by its
     * smaller dimension.
     */
    fun bitrateKbps(outputShortSide: Int): Int = when {
        outputShortSide >= 1080 -> 12_000
        outputShortSide >= 720 -> 6_000
        outputShortSide >= 480 -> 3_000
        else -> 1_500
    }
}
