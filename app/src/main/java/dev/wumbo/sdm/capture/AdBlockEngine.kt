package dev.wumbo.sdm.capture

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/**
 * Lightweight, high-speed AdBlock engine for SDM's Mini Sniffer Browser.
 * Blocks ad networks, pop-unders, trackers, and malvertising domains at request level.
 */
object AdBlockEngine {
    private val blockedHosts = hashSetOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
        "pagead2.googlesyndication.com", "tpc.googlesyndication.com", "google-analytics.com",
        "googletagmanager.com", "googletagservices.com", "adnxs.com", "adsrvr.org",
        "amazon-adsystem.com", "taboola.com", "outbrain.com", "mgid.com", "criteo.com",
        "pubmatic.com", "openx.net", "rubiconproject.com", "casalemedia.com", "indexexchange.com",
        "popads.net", "popcash.net", "propellerads.com", "propellerclick.com", "exoclick.com",
        "exosrv.com", "juicyads.com", "trafficjunky.com", "trafficstars.com", "adsterra.com",
        "highperformanceformat.com", "profitablecpmrate.com", "onclickalgo.com", "acscdn.com",
        "mc.yandex.ru", "an.yandex.ru", "scorecardresearch.com", "quantserve.com",
        "connect.facebook.net", "pixel.facebook.com", "ads.twitter.com", "analytics.tiktok.com",
        "adcolony.com", "applovin.com", "unityads.unity3d.com", "chartboost.com", "vungle.com",
        "inmobi.com", "smaato.net", "bidswitch.net", "sharethrough.com", "triplelift.com",
        "smartadserver.com", "media.net", "revcontent.com", "zergnet.com", "adform.net",
        "adroll.com", "advertising.com", "yieldmo.com", "spotxchange.com", "teads.tv",
        "histats.com", "statcounter.com", "hotjar.com", "sentry.io", "bugsnag.com"
    )

    private val blockedSubstrings = listOf(
        "/pagead/", "/adsid/", "popunder", "popup_ad", "ad_banner", "banner_ad",
        "vast.xml", "vpaid", "doubleclick", "googlesyndication", "exoclick", "adsterra",
        "propellerads", "popads", "juicyads", "mgid.com", "taboola", "outbrain"
    )

    fun shouldBlock(url: String): Boolean {
        val lower = url.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val host = runCatching { Uri.parse(lower).host }.getOrNull().orEmpty()
        if (host.isNotBlank()) {
            var cur = host
            while (cur.contains('.')) {
                if (blockedHosts.contains(cur)) return true
                cur = cur.substringAfter('.')
            }
            if (host.startsWith("ads.") || host.startsWith("ad.") || host.startsWith("track.") || host.startsWith("telemetry.")) {
                return true
            }
        }
        return blockedSubstrings.any { lower.contains(it) }
    }

    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    const val COSMETIC_JS: String = """
        (function(){
            try {
                if (document.getElementById('sdm-adblock-css')) return;
                var s = document.createElement('style');
                s.id = 'sdm-adblock-css';
                s.textContent = '.adsbygoogle, ins.adsbygoogle, [id^="div-gpt-ad"], [class*="ad-banner"], [class*="adBanner"], [id*="ad_banner"], .taboola-widget, .outbrain-widget, iframe[src*="doubleclick"], iframe[src*="googlesyndication"] { display:none !important; visibility:hidden !important; height:0 !important; }';
                (document.head || document.documentElement).appendChild(s);
            } catch(e){}
        })();
    """
}
