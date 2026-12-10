package org.cuentatuhistoria

/** One common shift per part: keep A/V offset, continue AAC, never overlap video PTS. */
object Timeline {
    fun shift(audioFirst: Long, videoFirst: Long, audioStep: Long,
              previousAudioLast: Long?, previousVideoLast: Long?): Long {
        if(previousAudioLast == null || previousVideoLast == null) return -minOf(audioFirst, videoFirst)
        return maxOf(previousAudioLast + audioStep - audioFirst, previousVideoLast + 1 - videoFirst)
    }
}
