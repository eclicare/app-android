package com.mik.eclicare2.Utils

import androidx.camera.core.ImageCapture

enum class MyFlashMode(val cameraXValue: Int) {
    OFF(ImageCapture.FLASH_MODE_OFF),
    ON(ImageCapture.FLASH_MODE_ON),
    AUTO(ImageCapture.FLASH_MODE_AUTO)
}
