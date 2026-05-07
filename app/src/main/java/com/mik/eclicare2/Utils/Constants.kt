package com.mik.eclicare2.Utils

object Constants {

    // BASE DEL SERVIDOR
    const val BASE_URL = "https://mediumseagreen-cattle-654238.hostingersite.com/"

    // ==== FOTOS ====
    const val UPLOAD_IMAGE_URL = "${BASE_URL}ws/uploadImage.php"
    const val UPLOAD_TIMELAPSE_IMAGE_URL = "$BASE_URL/ws/uploadTimelapseImage.php"
    const val INSERT_IMAGE_RESULTS_URL = "${BASE_URL}ws/insertResults.php"
    const val GET_RESULTS_URL = "${BASE_URL}ws/getResults.php"


    // ==== VIDEO ====
    const val UPLOAD_VIDEO_URL = "${BASE_URL}ws/uploadVideo.php"
    const val INSERT_VIDEO_RESULTS_URL = "${BASE_URL}ws/insertVideoResults.php"
    const val INSERT_TIMELAPSE_RESULTS_URL = "${BASE_URL}ws/insertTimelapseResults.php"

    // Recuperación de resultados video y timelapse
    const val GET_VIDEO_RESULTS_URL = "${BASE_URL}ws/getVideoResults.php"
    const val GET_TIMELAPSE_RESULTS_URL = "${BASE_URL}ws/getTimelapseResults.php"

    // Ruta de descarga / streaming de videos
    const val VIDEO_BASE_URL = "${BASE_URL}ws/uploads/videos/"


    // ==== IMÁGENES (mostrar thumbnails) ====
    // Ajusta según tu estructura:
    const val IMAGE_BASE_URL = "${BASE_URL}img/"
}
