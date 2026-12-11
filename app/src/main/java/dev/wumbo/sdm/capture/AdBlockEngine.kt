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
        "histats.com", "statcounter.com", "hotjar.com", "sentry.io", "bugsnag.com",
        "clickadu.com", "hilltopads.net", "monetag.com", "a-ads.com", "coinzilla.com",
        "galaksion.com", "richads.com", "evadav.com", "pushwoosh.com", "onesignal.com",
        "admaven.com", "ad-maven.com", "adtelligent.com", "bidvertiser.com", "chitika.com",
        "cpmstar.com", "ezoic.net", "mediavine.com", "raptive.com", "adthrive.com",
        "infolinks.com", "revive-adserver.com", "adcash.com", "onclickads.net", "realsrv.com",
        "tsyndicate.com", "betterbannerscloud.com", "alwingulla.com", "doodstream.com"
    )

    private val blockedSubstrings = listOf(
        "/pagead/", "/adsid/", "popunder", "popup_ad", "ad_banner", "banner_ad", "banner-ad",
        "vast.xml", "vpaid", "doubleclick", "googlesyndication", "exoclick", "adsterra",
        "propellerads", "popads", "juicyads", "mgid.com", "taboola", "outbrain",
        "/iklan/", "iklan-", "slotgacor", "gacor", "maxwin", "rollingan", "lgopro",
        "lgomax", "usahampo", "100pro", "togel", "sbobet", "judionline", "rtpslot",
        "clickadu", "hilltopads", "monetag", "admaven", "adcash", "onclick"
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
            if (host.startsWith("ads.") || host.startsWith("ad.") ||
                host.startsWith("adserver.") || host.startsWith("pop.") ||
                host.startsWith("track.") || host.startsWith("telemetry.")
            ) {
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
                // 1. Block ALL JS popups & popunders
                window.open = function() { return null; };
                var origAdd = EventTarget.prototype.addEventListener;
                EventTarget.prototype.addEventListener = function(type, fn, opts) {
                    if (type === 'click' || type === 'mousedown' || type === 'touchstart' || type === 'mouseup') {
                        if (this === window || this === document || this === document.documentElement || this === document.body) {
                            return;
                        }
                    }
                    return origAdd.call(this, type, fn, opts);
                };
                if (document.body) {
                    document.body.onclick = null;
                    document.onclick = null;
                    window.onclick = null;
                }

                // 2. Inject aggressive CSS to hide banners, popups, sticky/floating ad boxes, ad iframes
                if (!document.getElementById('sdm-adblock-css')) {
                    var s = document.createElement('style');
                    s.id = 'sdm-adblock-css';
                    s.textContent = [
                        '.adsbygoogle, ins.adsbygoogle, [id^="div-gpt-ad"],',
                        '[class*="ad-banner"], [class*="adBanner"], [id*="ad_banner"], [id*="ad-banner"],',
                        '[class*="iklan"], [id*="iklan"], [class*="adsbox"], [class*="ad-wrap"], [class*="ad_wrap"],',
                        '[class*="popup-ad"], [id*="popup-ad"], [class*="pop-ad"], [id*="pop-ad"],',
                        '[class*="floating-ad"], [id*="floating-ad"], [class*="float-ads"], [class*="sticky-ad"],',
                        '.taboola-widget, .outbrain-widget,',
                        'iframe[src*="doubleclick"], iframe[src*="googlesyndication"], iframe[src*="adsterra"],',
                        'iframe[src*="exoclick"], iframe[src*="popads"], iframe[src*="juicyads"],',
                        'iframe[width="300"][height="250"], iframe[width="728"][height="90"], iframe[width="320"][height="50"], iframe[width="160"][height="600"]',
                        '{ display:none !important; visibility:hidden !important; height:0 !important; width:0 !important; pointer-events:none !important; }'
                    ].join(' ');
                    (document.head || document.documentElement).appendChild(s);
                }

                // 3. Remove fixed/floating overlay banners & gambling/slot/popunder elements dynamically
                var adWordRe = /(slot|gacor|maxwin|rollingan|cashback|bonus new member|daftar sekarang|togel|judi|casino|sbobet|jackpot|lgopro|lgomax|usahampo|100pro|iklan)/i;
                function cleanAds() {
                    var all = document.querySelectorAll('div, section, aside, ins, iframe, a');
                    for (var i = 0; i < all.length; i++) {
                        var el = all[i];
                        if (!el || !el.parentNode) continue;
                        var st = window.getComputedStyle(el);
                        var pos = st.position;
                        var z = parseInt(st.zIndex, 10) || 0;
                        // Fixed/absolute high-z overlays that are ads or invisible click-shields
                        if ((pos === 'fixed' || pos === 'absolute') && z >= 99) {
                            var txt = (el.innerText || '') + ' ' + (el.innerHTML || '');
                            var rect = el.getBoundingClientRect();
                            var isHugeInvisible = (rect.width >= window.innerWidth * 0.85 && rect.height >= window.innerHeight * 0.85 && parseFloat(st.opacity) < 0.15);
                            if (isHugeInvisible || adWordRe.test(txt)) {
                                el.remove();
                                continue;
                            }
                            if (el.querySelector('img[src*=".gif"], img[src*="banner"], a[target="_blank"] > img')) {
                                var link = el.querySelector('a[href]');
                                if (link && link.hostname && link.hostname !== location.hostname) {
                                    el.remove();
                                    continue;
                                }
                            }
                        }
                        // Inline gambling/banner links
                        if (el.tagName === 'A' && el.hostname && el.hostname !== location.hostname) {
                            var img = el.querySelector('img');
                            if (img && (adWordRe.test(el.href) || adWordRe.test(img.src) || adWordRe.test(img.alt || ''))) {
                                el.style.display = 'none';
                            }
                        }
                    }
                }
                cleanAds();
                if (!window.__sdmAdObs && document.body) {
                    window.__sdmAdObs = new MutationObserver(function() { cleanAds(); });
                    window.__sdmAdObs.observe(document.body, { childList: true, subtree: true });
                }
            } catch(e){}
        })();
    """
}
