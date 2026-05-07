package com.mik.eclicare2.Utils

import android.content.Context
import android.content.Intent

object NavigationUtils {
    fun navigateTo(context: Context, destination: Class<*>) {
        val intent = Intent(context, destination)
        context.startActivity(intent)
    }
}
