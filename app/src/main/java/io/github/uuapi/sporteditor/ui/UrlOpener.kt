package io.github.uuapi.sporteditor.ui

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Opens an external https link; returns false when no activity can handle it. */
fun openExternalUrl(context: Context, url: String): Boolean = runCatching {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}.isSuccess
