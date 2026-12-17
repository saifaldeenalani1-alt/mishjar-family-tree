package com.mishjar.familytree.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/** A published release as seen by the app. */
data class ReleaseInfo(
    val version: String,
    val name: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String?,
)

/**
 * Checks the latest GitHub release of the project repository and compares it
 * with the installed version. Pure parsing/comparison is separated so it can be
 * unit-tested without network access.
 */
object UpdateChecker {

    private const val API_BASE = "https://api.github.com/repos/"

    private val json = Json { ignoreUnknownKeys = true }
    private val versionRegex = Regex("""(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:\.(\d+))?""")

    @Serializable
    private data class GithubRelease(
        @SerialName("tag_name") val tagName: String = "",
        val name: String = "",
        val body: String = "",
        @SerialName("html_url") val htmlUrl: String = "",
        val assets: List<GithubAsset> = emptyList(),
    )

    @Serializable
    private data class GithubAsset(
        val name: String = "",
        @SerialName("browser_download_url") val downloadUrl: String = "",
    )

    fun fetchLatestRelease(repo: String, timeoutMs: Int = 8000): Result<ReleaseInfo?> = runCatching {
        val connection = (URL("$API_BASE$repo/releases/latest").openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Mishjar-FamilyTree-Update")
        }
        try {
            when (connection.responseCode) {
                404 -> return@runCatching null
                in 200..299 -> {
                    val text = connection.inputStream.bufferedReader().use { it.readText() }
                    parseRelease(text, repo)
                }
                else -> error("HTTP ${connection.responseCode}")
            }
        } finally {
            connection.disconnect()
        }
    }

    fun parseRelease(text: String, repo: String = ""): ReleaseInfo? {
        val release = runCatching { json.decodeFromString<GithubRelease>(text) }.getOrNull() ?: return null
        val version = normalize(release.tagName.ifBlank { release.name })
        if (version.isEmpty()) return null
        val apk = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }?.downloadUrl
        return ReleaseInfo(
            version = version,
            name = release.name.ifBlank { "v$version" },
            notes = release.body.trim(),
            pageUrl = release.htmlUrl.ifBlank {
                if (repo.isNotBlank()) "https://github.com/$repo/releases" else ""
            },
            apkUrl = apk,
        )
    }

    /** Strips a leading `v` and whitespace: `v3.7` -> `3.7`. */
    fun normalize(tag: String): String = tag.trim().removePrefix("v").removePrefix("V").trim()

    /** True when [latest] is strictly newer than [current]. */
    fun isNewer(latest: String, current: String): Boolean = compareVersions(latest, current) > 0

    fun compareVersions(a: String, b: String): Int {
        val pa = parse(a)
        val pb = parse(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    private fun parse(version: String): List<Int> {
        val match = versionRegex.find(normalize(version)) ?: return emptyList()
        return match.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
    }
}
