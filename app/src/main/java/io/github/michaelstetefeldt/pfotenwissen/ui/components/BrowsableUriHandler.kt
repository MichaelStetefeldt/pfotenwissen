package io.github.michaelstetefeldt.pfotenwissen.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.ui.platform.UriHandler
import androidx.core.net.toUri

/**
 * Opens web addresses the way Android wants links from content to be opened: as a VIEW intent with
 * [Intent.CATEGORY_BROWSABLE]. With it, only an app that declared it may be started from a link in a web page or a mail
 * can take the address, as a browser does. Compose's own handler sends the intent without the category, and up to
 * Android 11 any exported activity with a matching filter could then be offered. The addresses come from packs, and a
 * pack from elsewhere picks host and path freely (see LinkOpener, which checks them before).
 *
 * Without any app for the address it fails like Compose's handler, with an IllegalArgumentException: the callers show
 * "Kein Browser gefunden." then. MainActivity provides it for the whole app as LocalUriHandler.
 */
class BrowsableUriHandler(private val context: Context) : UriHandler {
    override fun openUri(uri: String) {
        val intent = Intent(Intent.ACTION_VIEW, uri.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            throw IllegalArgumentException("Can't open $uri.", e)
        }
    }
}
