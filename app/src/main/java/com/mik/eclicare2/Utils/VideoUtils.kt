package com.mik.eclicare2.Utils

import com.mik.eclicare2.Utils.Constants

class VideoUtils {
    fun buildVideoUrl(videoPath: String): String {
        if (videoPath.isBlank() || videoPath == "unknown") return ""
        return if (videoPath.startsWith("http")) {
            videoPath
        } else {
            "${Constants.VIDEO_BASE_URL}${videoPath.trimStart('/')}"
        }
    }
}