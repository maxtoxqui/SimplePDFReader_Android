package com.simpleopen.reader.ui.navigation

import android.net.Uri
import android.util.Base64

/** Navigation route / argument names shared by the nav host and the reader view-model. */
object Routes {
    const val HOME = "home"
    const val READER_URI_ARG = "encodedUri"
    const val READER = "reader/{$READER_URI_ARG}"

    fun reader(uriString: String): String = "reader/${encodeUriRouteArg(uriString)}"
}

/**
 * URL-safe Base64 so SAF `content://` URIs survive Navigation's own URL decoding untouched
 * (using Uri.encode here caused double-decoding and "Unable to open PDF file descriptor").
 */
fun encodeUriRouteArg(uriString: String): String {
    return Base64.encodeToString(
        uriString.toByteArray(Charsets.UTF_8),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    )
}

fun decodeUriRouteArg(encoded: String): String {
    if (encoded.isEmpty()) return ""
    return runCatching {
        String(
            Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
            Charsets.UTF_8
        )
    }.getOrElse { Uri.decode(encoded) }
}
