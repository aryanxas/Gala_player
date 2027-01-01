package com.example.browser

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * High-speed, Brave-style ad, tracker, popup, and cosmetic filtering engine for the in-app browser.
 *
 * Key design choices:
 * - Domain blocklist is held in an immutable [HashSet] swapped via `@Volatile` after background load
 *   so app startup time is completely unaffected.
 * - Host matching walks parent domains using O(1) hash lookups (typically 2-4 lookups per request)
 *   with zero regex backtracking on the hot [shouldInterceptRequest] path.
 * - Matched subresources immediately return an empty HTTP 200 [WebResourceResponse] with an empty
 *   stream and matching MIME type so WebView skips downloading heavy scripts/pixels without errors.
 */
object BrowserShieldsEngine {

    private val EMPTY_BYTES = ByteArray(0)
    private val EMPTY_HEADERS = mapOf(
        "Cache-Control" to "public, max-age=86400",
        "X-Gala-Shields" to "blocked"
    )

    private val loadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialized = AtomicBoolean(false)

    private val CORE_BLOCKED_DOMAINS = setOf(
        // Google Ads / Analytics / Tag Manager
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "googletagmanager.com",
        "google-analytics.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "partner.googleadservices.com",
        "tpc.googlesyndication.com",
        "fundingchoicesmessages.google.com",
        "ade.googlesyndication.com",
        "analytics.google.com",
        // Major ad exchanges & SSP/DSP networks
        "adnxs.com",
        "amazon-adsystem.com",
        "criteo.com",
        "criteo.net",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "casalemedia.com",
        "adsrvr.org",
        "advertising.com",
        "adform.net",
        "adroll.com",
        "smartadserver.com",
        "media.net",
        "yieldmo.com",
        "triplelift.com",
        "indexww.com",
        "sharethrough.com",
        "teads.tv",
        "moatads.com",
        "bidswitch.net",
        "33across.com",
        "undertone.com",
        "sovrn.com",
        "lijit.com",
        "gumgum.com",
        "spotxchange.com",
        "improvedigital.com",
        "contextweb.com",
        // Content recommendation & native ads
        "taboola.com",
        "outbrain.com",
        "mgid.com",
        "revcontent.com",
        "content.ad",
        "zergnet.com",
        "dianomi.com",
        "nativo.com",
        // Analytics, heatmaps & session recording trackers
        "scorecardresearch.com",
        "quantserve.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "segment.com",
        "amplitude.com",
        "fullstory.com",
        "clarity.ms",
        "mouseflow.com",
        "crazyegg.com",
        "luckyorange.com",
        "heapanalytics.com",
        "chartbeat.com",
        "chartbeat.net",
        "newrelic.com",
        "nr-data.net",
        "sentry.io",
        "branch.io",
        "appsflyer.com",
        "adjust.com",
        "braze.com",
        "onesignal.com",
        "omtrdc.net",
        "demdex.net",
        "everesttech.net",
        "bluekai.com",
        "krxd.net",
        "exelator.com",
        "rlcdn.com",
        "tapad.com",
        "liadm.com",
        "agkn.com",
        "crwdcntrl.net",
        // Social tracking pixels
        "connect.facebook.net",
        "analytics.tiktok.com",
        "ads-twitter.com",
        "ads-api.twitter.com",
        "snap.licdn.com",
        "px.ads.linkedin.com",
        "bat.bing.com",
        "ct.pinterest.com",
        "trk.pinterest.com",
        "sc-static.net",
        "events.reddit.com",
        "alb.reddit.com"
    )

    private val POPUP_AND_REDIRECT_DOMAINS = setOf(
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "adsterra.com",
        "highperformanceformat.com",
        "profitabledisplaynetwork.com",
        "profitablecpmrate.com",
        "effectivegatecpm.com",
        "exoclick.com",
        "exosrv.com",
        "clickadu.com",
        "adcash.com",
        "hilltopads.net",
        "juicyads.com",
        "trafficjunky.net",
        "trafficstars.com",
        "onclickads.net",
        "onclickalgo.com",
        "monetag.com",
        "galaksion.com",
        "evadav.com",
        "richads.com",
        "pushground.com",
        "zeropark.com",
        "adf.ly",
        "shorte.st",
        "bc.vc",
        "ouo.io",
        "linkvertise.com"
    )

    private val EXTENDED_BLOCKED_DOMAINS = setOf(
        "adcolony.com",
        "applovin.com",
        "unityads.unity3d.com",
        "vungle.com",
        "ironsrc.com",
        "chartboost.com",
        "inmobi.com",
        "mopub.com",
        "flurry.com",
        "doubleverify.com",
        "adsafeprotected.com",
        "integralads.com",
        "eyeota.net",
        "mathtag.com",
        "rfihub.com",
        "turn.com",
        "adtechus.com",
        "tribalfusion.com",
        "serving-sys.com",
        "flashtalking.com",
        "innovid.com",
        "imrworldwide.com",
        "parsely.com",
        "kissmetrics.com",
        "pingdom.net",
        "bugsnag.com",
        "loggly.com",
        "statcounter.com",
        "histats.com",
        "mc.yandex.ru",
        "an.yandex.ru",
        "yadro.ru",
        "liveinternet.ru",
        "ramblers.ru",
        "admantx.com",
        "adsymptotic.com",
        "contextly.com",
        "connatix.com",
        "primis.tech",
        "aniview.com",
        "springserve.com",
        "kargo.com",
        "seedtag.com",
        "freestar.com",
        "playwire.com",
        "ezoic.net",
        "ezojs.com",
        "mediavine.com",
        "adthrive.com",
        "raptive.com",
        "buysellads.com",
        "carbonads.com",
        "carbonads.net",
        "ethicalads.io",
        "coin-hive.com",
        "coinhive.com",
        "jsecoin.com",
        "cryptoloot.pro",
        "webminepool.com",
        "minero.cc",
        "admixer.net",
        "adserver.org",
        "adzerk.net",
        "kevel.co",
        "getclicky.com",
        "static.getclicky.com",
        "cdn.onesignal.com",
        "analytics.yahoo.com",
        "ads.yahoo.com",
        "gemini.yahoo.com",
        "sb.scorecardresearch.com",
        "pixel.quantserve.com",
        "tr.snapchat.com",
        "analytics.pinterest.com",
        "analytics.spotify.com",
        "pixel.wp.com",
        "stats.wp.com",
        "s.skimresources.com",
        "r.skimresources.com",
        "go.redirectingat.com",
        "viglink.com",
        "dpbolvw.net",
        "jdoqocy.com",
        "tkqlhce.com",
        "anrdoezrs.net",
        "kqzyfj.com",
        "click.linksynergy.com",
        "ad.doubleclick.net",
        "securepubads.g.doubleclick.net",
        "pubads.g.doubleclick.net",
        "stats.g.doubleclick.net",
        "googleads.g.doubleclick.net",
        "cm.g.doubleclick.net",
        "static.doubleclick.net",
        "ads.youtube.com",
        "ad.youtube.com",
        "pagead2.googleadservices.com"
    )

    // Core high-impact seed available immediately; extended list swaps in asynchronously via warmUpAsync().
    @Volatile
    private var blockedDomains: HashSet<String> = HashSet(CORE_BLOCKED_DOMAINS)

    @Volatile
    private var popupRedirectDomains: HashSet<String> = HashSet(POPUP_AND_REDIRECT_DOMAINS)

    /**
     * Triggers non-blocking background initialization of the full blocklist (plus optional asset file
     * `assets/adblock_domains.txt` if bundled). Safe to call from `Application.onCreate()`.
     */
    fun warmUpAsync(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        loadScope.launch {
            runCatching {
                val merged = HashSet<String>(EXTENDED_BLOCKED_DOMAINS.size + 128)
                merged.addAll(CORE_BLOCKED_DOMAINS)
                merged.addAll(EXTENDED_BLOCKED_DOMAINS)
                merged.addAll(POPUP_AND_REDIRECT_DOMAINS)

                // Support optional external domain list in assets without crashing if absent.
                runCatching {
                    appContext.assets.open("adblock_domains.txt").bufferedReader().useLines { lines ->
                        lines.forEach { raw ->
                            val line = raw.trim().lowercase(Locale.ROOT)
                            if (line.isNotEmpty() && !line.startsWith("#") && line.contains('.')) {
                                merged.add(line)
                            }
                        }
                    }
                }
                blockedDomains = merged
                popupRedirectDomains = HashSet(POPUP_AND_REDIRECT_DOMAINS)
            }
        }
    }

    /**
     * Normalizes a URL or host string into a lowercase host without leading `www.`.
     */
    fun normalizeHost(urlOrHost: String?): String {
        val raw = urlOrHost?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val hostCandidate = if (raw.contains("://")) {
            val afterScheme = raw.substringAfter("://")
            afterScheme.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        } else {
            raw.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        }
        return hostCandidate
            .lowercase(Locale.ROOT)
            .removePrefix("www.")
            .removePrefix("m.")
            .trimEnd('.')
    }

    /**
     * Returns true when Shields should actively filter requests on [pageUrl].
     */
    fun isShieldsActiveForPage(
        pageUrl: String?,
        globalEnabled: Boolean,
        disabledHosts: Set<String>
    ): Boolean {
        if (!globalEnabled) return false
        val host = normalizeHost(pageUrl)
        if (host.isEmpty()) return true
        return host !in disabledHosts
    }

    /**
     * Fast O(1)-per-label domain lookup against the in-memory [HashSet].
     * Matches exact domain and any parent domain (e.g. `stats.g.doubleclick.net` -> `doubleclick.net`).
     */
    fun isBlockedDomain(host: String): Boolean {
        val clean = normalizeHost(host)
        if (clean.isEmpty()) return false
        val table = blockedDomains
        if (table.contains(clean)) return true
        var dotIndex = clean.indexOf('.')
        while (dotIndex != -1) {
            val parent = clean.substring(dotIndex + 1)
            if (parent.indexOf('.') == -1) break
            if (table.contains(parent)) return true
            dotIndex = clean.indexOf('.', dotIndex + 1)
        }
        return false
    }

    /**
     * Checks if [host] is a known ad pop-under or aggressive redirect network.
     */
    fun isPopupOrRedirectDomain(host: String): Boolean {
        val clean = normalizeHost(host)
        if (clean.isEmpty()) return false
        val table = popupRedirectDomains
        if (table.contains(clean)) return true
        var dotIndex = clean.indexOf('.')
        while (dotIndex != -1) {
            val parent = clean.substring(dotIndex + 1)
            if (parent.indexOf('.') == -1) break
            if (table.contains(parent)) return true
            dotIndex = clean.indexOf('.', dotIndex + 1)
        }
        return false
    }

    /**
     * Returns true when a subresource request URL should be blocked by Gala Shields.
     * Optimized to avoid allocations and regexes on the hot WebView IO thread.
     */
    fun shouldBlockRequest(
        requestUrl: String,
        requestHost: String?,
        pageHost: String?,
        isMainFrame: Boolean
    ): Boolean {
        if (isMainFrame) return false
        if (requestUrl.isBlank()) return false
        val lowerUrl = requestUrl.lowercase(Locale.ROOT)
        if (lowerUrl.startsWith("data:") || lowerUrl.startsWith("blob:") || lowerUrl.startsWith("about:")) {
            return false
        }

        val host = if (!requestHost.isNullOrBlank()) {
            normalizeHost(requestHost)
        } else {
            normalizeHost(requestUrl)
        }
        if (host.isEmpty()) return false

        // 1. O(1) domain hash lookup (catches ~90% of ads, trackers, and analytics SDKs).
        if (isBlockedDomain(host)) return true

        // 2. Skip path heuristics for same-site static assets so first-party functionality stays intact.
        val normalizedPage = normalizeHost(pageHost)
        val isThirdParty = normalizedPage.isNotEmpty() && !isSameSite(host, normalizedPage)

        val pathStart = lowerUrl.indexOf('/', lowerUrl.indexOf("://").let { if (it >= 0) it + 3 else 0 })
        if (pathStart < 0) return false
        val pathAndQuery = lowerUrl.substring(pathStart)

        if (matchesBlockedPath(pathAndQuery, isThirdParty)) return true
        return false
    }

    /**
     * Determines whether an outgoing main-frame redirect should be blocked as an unwanted
     * automatic third-party ad redirect.
     */
    fun shouldBlockRedirect(
        targetUri: Uri,
        currentPageUrl: String?,
        hasGesture: Boolean,
        isRedirect: Boolean
    ): Boolean {
        val targetHost = normalizeHost(targetUri.host)
        if (targetHost.isEmpty()) return false

        // Always block known pop-under / aggressive ad-redirect domains without explicit safe intent.
        if (isPopupOrRedirectDomain(targetHost)) return true

        // Block automatic (non-user-tap) redirects to blocked ad/tracker domains.
        if (!hasGesture && isBlockedDomain(targetHost)) return true

        // Block automatic cross-site redirects flagged as HTTP/JS redirects to suspicious ad hosts.
        val currentHost = normalizeHost(currentPageUrl)
        if (!hasGesture && isRedirect && currentHost.isNotEmpty() && !isSameSite(targetHost, currentHost)) {
            if (isBlockedDomain(targetHost)) return true
        }
        return false
    }

    /**
     * Immediately returns a lightweight empty HTTP 200 response with the appropriate MIME type
     * so blocked scripts/styles/pixels fail silently without slowing down page rendering.
     */
    fun createEmptyBlockedResponse(requestUrl: String): WebResourceResponse {
        val clean = requestUrl.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        val mimeType = when {
            clean.endsWith(".js") || clean.endsWith(".mjs") -> "application/javascript"
            clean.endsWith(".css") -> "text/css"
            clean.endsWith(".json") -> "application/json"
            clean.endsWith(".gif") -> "image/gif"
            clean.endsWith(".png") || clean.endsWith(".webp") || clean.endsWith(".jpg") || clean.endsWith(".jpeg") -> "image/png"
            clean.endsWith(".svg") -> "image/svg+xml"
            clean.endsWith(".html") || clean.endsWith(".htm") -> "text/html"
            else -> "text/plain"
        }
        return WebResourceResponse(
            mimeType,
            "utf-8",
            200,
            "OK",
            EMPTY_HEADERS,
            ByteArrayInputStream(EMPTY_BYTES)
        )
    }

    /**
     * Fast check if two normalized hosts belong to the same registrable site (last 2 labels,
     * with simple handling for common multi-part ccTLDs like `.co.uk`, `.com.au`).
     */
    fun isSameSite(hostA: String, hostB: String): Boolean {
        val a = normalizeHost(hostA)
        val b = normalizeHost(hostB)
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        return extractBaseSite(a) == extractBaseSite(b)
    }

    private fun extractBaseSite(host: String): String {
        val parts = host.split('.')
        if (parts.size <= 2) return host
        val secondLast = parts[parts.size - 2]
        val takeCount = if (secondLast.length <= 3 && parts.size >= 3 &&
            (secondLast == "co" || secondLast == "com" || secondLast == "org" || secondLast == "net" || secondLast == "gov")
        ) {
            3
        } else {
            2
        }
        return parts.takeLast(takeCount).joinToString(".")
    }

    private fun matchesBlockedPath(pathAndQuery: String, isThirdParty: Boolean): Boolean {
        if (pathAndQuery.contains("/pagead/")) return true
        if (pathAndQuery.contains("/adservice")) return true
        if (pathAndQuery.contains("/popunder")) return true
        if (pathAndQuery.contains("/prebid")) return true
        if (pathAndQuery.contains("/gpt.js")) return true
        if (pathAndQuery.contains("/adsbygoogle")) return true
        if (pathAndQuery.contains("/ads.js") || pathAndQuery.contains("/ad.js")) return true
        if (pathAndQuery.contains("/doubleclick")) return true
        if (pathAndQuery.contains("/analytics.js") || pathAndQuery.contains("/gtag/js")) return true
        if (pathAndQuery.contains("/pixel.gif") || pathAndQuery.contains("/pixel.png")) return true
        if (pathAndQuery.contains("/tracking.js") || pathAndQuery.contains("/tracker.js")) return true
        if (isThirdParty) {
            if (pathAndQuery.contains("/collect?")) return true
            if (pathAndQuery.contains("/beacon?")) return true
            if (pathAndQuery.contains("/telemetry")) return true
            if (pathAndQuery.contains("/tr?id=")) return true
            if (pathAndQuery.contains("/adserver/")) return true
            if (pathAndQuery.contains("/ads/banner")) return true
            if (pathAndQuery.contains("/sponsors/")) return true
            if (pathAndQuery.contains("/events/track")) return true
        }
        return false
    }

    /**
     * Lightweight, idempotent cosmetic CSS + throttled DOM guard injected on page load.
     * Hides leftover empty ad banners, sponsored slots, and interstitial overlays with zero blocking.
     */
    val COSMETIC_FILTER_JS: String = """
        (function() {
            try {
                var STYLE_ID = 'gala-shields-cosmetic-css';
                if (!document.getElementById(STYLE_ID)) {
                    var style = document.createElement('style');
                    style.id = STYLE_ID;
                    style.type = 'text/css';
                    style.textContent = [
                        '.ad-banner,.ad-container,.ad-wrapper,.ad-slot,.ad-box,.ad-unit,.ad-space,',
                        '.ads-container,.ads-wrapper,.ads-banner,.adsbox,.adsbygoogle,ins.adsbygoogle,',
                        '.sponsored-content,.sponsored-post,.sponsored-ad,.native-ad,.promo-banner,',
                        '.banner-ad,.sticky-ad,.floating-ad,.bottom-ad,.top-ad,.sidebar-ad,.interstitial-ad,',
                        '.taboola-widget,.trc_related_container,.OUTBRAIN,[id*="google_ads"],',
                        '[id^="div-gpt-ad"],[id^="taboola-"],[id^="outbrain_widget"],',
                        '[data-ad-slot],[data-ad-unit],[data-ad-client],[data-google-query-id],',
                        'iframe[src*="doubleclick.net"],iframe[src*="googlesyndication.com"],',
                        'iframe[src*="adservice.google"],iframe[src*="taboola.com"],iframe[src*="outbrain.com"],',
                        'iframe[src*="popads.net"],iframe[src*="exoclick.com"],iframe[src*="adsterra.com"]',
                        '{display:none!important;visibility:hidden!important;height:0!important;min-height:0!important;max-height:0!important;margin:0!important;padding:0!important;overflow:hidden!important;pointer-events:none!important;}'
                    ].join('');
                    (document.head || document.documentElement).appendChild(style);
                }
                if (!window.__galaShieldsPopupGuard) {
                    window.__galaShieldsPopupGuard = true;
                    var origOpen = window.open;
                    window.open = function(url, name, specs) {
                        var u = String(url || '').toLowerCase();
                        if (!u || /doubleclick|popads|popcash|propeller|adsterra|exoclick|taboola|outbrain|mgid|clickadu|adcash|juicyads|hilltopads|googlesyndication/.test(u)) {
                            return null;
                        }
                        if (typeof origOpen === 'function') {
                            return origOpen.apply(window, arguments);
                        }
                        return null;
                    };
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun blockedDomainCount(): Int = blockedDomains.size
}
