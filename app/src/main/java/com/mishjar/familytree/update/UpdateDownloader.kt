package com.mishjar.familytree.update

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Hands the update to the browser: the direct APK link is opened so the browser
 * downloads the file, and Android's own package installer takes over from there.
 * The app deliberately never downloads or installs APKs itself: that pattern is
 * what makes Google Play Protect flag sideloaded apps as harmful.
 */
object UpdateOpener {

    fun openReleasePage(context: Context, release: ReleaseInfo): Result<Unit> = runCatching {
        // Prefer the direct APK asset; fall back to the release page if the asset is missing.
        val url = release.apkUrl?.takeIf { it.isNotBlank() } ?: release.pageUrl
        require(url.isNotBlank()) { "missing url" }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
