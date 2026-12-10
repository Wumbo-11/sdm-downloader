package dev.wumbo.sdm.capture

import android.net.Uri
import dev.wumbo.sdm.data.RadarItem
import dev.wumbo.sdm.data.RadarStore
import dev.wumbo.sdm.data.SdmPrefs
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Lightweight media link resolver for Reddit, Imgur, Telegram, generic HTML pages,
 * and Cobalt API (YouTube, Instagram, TikTok, X, SoundCloud).
 * Populates RadarStore with 1-click downloadable media URLs.
 */
object MediaExtractor {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun isSocialOrPageHost(url: String): Boolean {
        val host = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull().orEmpty()
        return host.contains("youtube.com") ||
            host.contains("youtu.be") ||
            host.contains("instagram.com") ||
            host.contains("tiktok.com") ||
            host.contains("reddit.com") ||
            host.contains("redd.it") ||
            host.contains("imgur.com") ||
            host.contains("t.me") ||
            host.contains("telegram.me") ||
            host.contains("twitter.com") ||
            host.contains("x.com") ||
            host.contains("soundcloud.com")
    }

    /**
     * Resolves media URLs from a webpage or platform link and adds them to RadarStore.
     * Returns the primary direct URL if cleanly resolved, or null if user should use Mini Sniffer Browser.
     */
    fun resolveToRadar(url: String): List<RadarItem> {
        val host = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull().orEmpty()
        val found = mutableListOf<RadarItem>()

        when {
            host.contains("reddit.com") || host.contains("redd.it") -> {
                resolveReddit(url, found)
            }
            host.contains("t.me") || host.contains("telegram.me") -> {
                resolveTelegram(url, found)
            }
            host.contains("imgur.com") -> {
                resolveOpenGraph(url, "Imgur", found)
            }
            host.contains("youtube.com") || host.contains("youtu.be") ||
                host.contains("instagram.com") || host.contains("tiktok.com") ||
                host.contains("twitter.com") || host.contains("x.com") ||
                host.contains("soundcloud.com") -> {
                resolveCobalt(url, found)
            }
            else -> {
                resolveOpenGraph(url, host.ifBlank { "Web" }, found)
            }
        }

        for (item in found) {
            RadarStore.add(item)
        }
        return found
    }

    private fun resolveReddit(url: String, out: MutableList<RadarItem>) {
        runCatching {
            val clean = url.substringBefore('?').trimEnd('/') + ".json"
            val req = Request.Builder().url(clean).header("User-Agent", "SDM-Downloader/1.0").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return
                val body = resp.body?.string().orEmpty()
                val regex = Regex("https://v\\.redd\\.it/[^\"\\\\]+/DASH_[0-9]+\\.mp4[^\"\\\\]*")
                val fallbackRegex = Regex("https://v\\.redd\\.it/[^\"\\\\]+/CMAF_[0-9]+\\.mp4[^\"\\\\]*")
                val matches = (regex.findAll(body) + fallbackRegex.findAll(body)).map { it.value.replace("\\u0026", "&") }.distinct().toList()
                if (matches.isNotEmpty()) {
                    for ((idx, m) in matches.take(4).withIndex()) {
                        out += RadarItem(m, "Reddit Video #${idx + 1}.mp4", "Reddit", referer = url, userAgent = UA)
                    }
                } else {
                    val imgRe = Regex("https://i\\.redd\\.it/[^\"\\\\]+\\.(jpg|jpeg|png|gif|mp4)")
                    imgRe.find(body)?.value?.let { img ->
                        out += RadarItem(img, Uri.parse(img).lastPathSegment ?: "reddit_media", "Reddit", referer = url, userAgent = UA)
                    }
                }
            }
        }
    }

    private fun resolveTelegram(url: String, out: MutableList<RadarItem>) {
        runCatching {
            val embedUrl = if (url.contains("?")) "$url&embed=1" else "$url?embed=1"
            val req = Request.Builder().url(embedUrl).header("User-Agent", UA).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return
                val html = resp.body?.string().orEmpty()
                val videoRe = Regex("<video[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                val sourceRe = Regex("<source[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                val urls = (videoRe.findAll(html) + sourceRe.findAll(html))
                    .map { it.groupValues[1].replace("&amp;", "&") }
                    .filter { it.startsWith("http") }
                    .distinct()
                    .toList()
                for ((idx, u) in urls.take(5).withIndex()) {
                    val name = Uri.parse(u).lastPathSegment?.takeIf { it.isNotBlank() } ?: "telegram_video_${idx + 1}.mp4"
                    out += RadarItem(u, name, "Telegram", referer = url, userAgent = UA)
                }
            }
        }
    }

    private fun resolveOpenGraph(url: String, label: String, out: MutableList<RadarItem>) {
        runCatching {
            val req = Request.Builder().url(url).header("User-Agent", UA).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return
                val ct = resp.header("Content-Type").orEmpty()
                if (!ct.contains("text/html", true)) return
                val html = resp.body?.string().orEmpty().take(250_000)
                val ogVideo = Regex("property=[\"']og:video(?::secure_url)?[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.get(1)
                val videoTag = Regex("<(?:video|source)[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.get(1)
                val ogImage = Regex("property=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.get(1)

                listOfNotNull(ogVideo, videoTag, ogImage)
                    .map { it.replace("&amp;", "&") }
                    .filter { it.startsWith("http") }
                    .distinct()
                    .take(4)
                    .forEachIndexed { idx, mediaUrl ->
                        val name = Uri.parse(mediaUrl).lastPathSegment?.takeIf { it.contains('.') } ?: "${label.lowercase()}_${idx + 1}.mp4"
                        out += RadarItem(mediaUrl, name, label, referer = url, userAgent = UA)
                    }
            }
        }
    }

    private fun resolveCobalt(url: String, out: MutableList<RadarItem>) {
        val instances = listOfNotNull(
            SdmPrefs.settings.value.cobaltEndpoint.takeIf { it.isNotBlank() },
            "https://api.cobalt.tools/"
        ).distinct()

        for (endpoint in instances) {
            val ok = runCatching {
                val json = JSONObject().put("url", url).put("videoQuality", "1080")
                val req = Request.Builder()
                    .url(endpoint)
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .post(json.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use false
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val status = obj.optString("status")
                    if (status == "tunnel" || status == "redirect") {
                        val dlUrl = obj.optString("url")
                        val fname = obj.optString("filename").ifBlank { "media_${System.currentTimeMillis()}.mp4" }
                        if (dlUrl.startsWith("http")) {
                            out += RadarItem(dlUrl, fname, "Cobalt", referer = url, userAgent = UA)
                            return@use true
                        }
                    } else if (status == "picker") {
                        val arr = obj.optJSONArray("picker")
                        if (arr != null) {
                            for (i in 0 until arr.length().coerceAtMost(8)) {
                                val p = arr.getJSONObject(i)
                                val dlUrl = p.optString("url")
                                if (dlUrl.startsWith("http")) {
                                    out += RadarItem(dlUrl, "media_${i + 1}.mp4", "Cobalt", referer = url, userAgent = UA)
                                }
                            }
                            return@use out.isNotEmpty()
                        }
                    }
                    false
                }
            }.getOrDefault(false)
            if (ok) break
        }
    }
}
