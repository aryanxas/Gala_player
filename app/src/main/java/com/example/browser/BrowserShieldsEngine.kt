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
        "alb.reddit.com",
        // Top rich-media, playable & in-image overlay ad networks (active at startup)
        "2mdn.net",
        "googletagservices.com",
        "imasdk.googleapis.com",
        "celtra.com",
        "mcanvas.com",
        "bonzai.co",
        "andbeyond.media",
        "vdo.ai",
        "clmbtech.com",
        "adgebra.co.in",
        "adpushup.com"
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
        "linkvertise.com",
        "adskeeper.com",
        "adskeeper.co.uk",
        "clickaine.com",
        "twinred.com",
        "popmyads.com",
        "popunder.net",
        "ero-advertising.com",
        "plugrush.com",
        "exdynsrv.com",
        "oclasrv.com",
        "deloton.com",
        "in-page-push.com",
        "pushub.net",
        "pushnami.com",
        "bidgear.com",
        "revrtb.com",
        "monetizer101.com",
        "redirect.li",
        "smartlink.ad"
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
        "pagead2.googleadservices.com",
        // Rich-media, playable, in-image & interactive overlay ad networks
        "2mdn.net",
        "googletagservices.com",
        "imasdk.googleapis.com",
        "admob.com",
        "adsensecustomsearchads.com",
        "googleadsserving.cn",
        "googlesyndication-cn.com",
        "doubleclick.cn",
        "celtra.com",
        "mcanvas.com",
        "bonzai.co",
        "adcanvas.com",
        "hockeycurve.com",
        "andbeyond.media",
        "vdo.ai",
        "clmbtech.com",
        "adgebra.co.in",
        "adpushup.com",
        "izooto.com",
        "eskimi.com",
        "rtbhouse.com",
        "rtbhouse.net",
        "affinity.com",
        "pokkt.com",
        "vserv.com",
        "sizmek.com",
        "mediamath.com",
        "zemanta.com",
        "kueezrtb.com",
        "smilewanted.com",
        "richaudience.com",
        "setupad.com",
        "refinery89.com",
        "snigelweb.com",
        "yieldlove.com",
        "optad360.com",
        "adapex.io",
        "nitropay.com",
        "monetizemore.com",
        "browsi.com",
        "adlightning.com",
        "geoedge.com",
        "vidazoo.com",
        "minutemedia.com",
        "ex.co",
        "playbuzz.com",
        "insticator.com",
        "trinitymedia.ai",
        "adform.com",
        "appnexus.com",
        "360yield.com",
        "adtelligent.com",
        "adyoulike.com",
        "admanmedia.com",
        "admedia.com",
        "infolinks.com",
        "bidvertiser.com",
        "adblade.com",
        "chitika.com",
        "adversal.com",
        "adbility-media.com",
        "adsco.re",
        "adtrue.com",
        "aduptech.com",
        "a-ads.com",
        "coinzilla.com",
        "bitmedia.io",
        "acscdn.com",
        "dtscout.com",
        "onclasrv.com",
        "propu.sh",
        "notix.io",
        "pushengage.com",
        "cleverpush.com",
        "webpushs.com",
        "subscribers.com",
        "ad-maven.com",
        "admaven.com",
        "propellerclick.com",
        "pemsrv.com",
        "magsrv.com",
        "realsrv.com",
        "xlviirdr.com",
        "dolohen.com",
        "alwingulla.com",
        "tzegilo.com",
        "whoursie.com",
        "glizauvo.net",
        "vemtout.com",
        "luglawhaulsano.net",
        "pub.network",
        "pubgalaxy.com",
        "vlitag.com",
        "valueimpression.com",
        "playstream.media",
        "vidcrunch.com",
        "target-video.com",
        "vi.ai",
        "nativo.net",
        "sortable.com",
        "nextmillennium.io",
        "rhythmone.com",
        "unruly.co",
        "teads.com",
        "equativ.com",
        "fyber.com",
        "digitalturbine.com",
        "smaato.net",
        "pubnative.net",
        "sonobi.com",
        "pulsepoint.com",
        "loopme.com",
        "blis.com",
        "ogury.com",
        "ogury.io",
        "venatusmedia.com",
        "getadmiral.com",
        "blockthrough.com",
        "adrecover.com",
        "fundingchoices.google.com",
        "adtech.de",
        "adtechjp.com",
        "ads.linkedin.com",
        "ads.pinterest.com",
        "ads.tiktok.com",
        "ads.yahoo.co.jp",
        "adserver.yahoo.com",
        "analytics.twitter.com"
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
        isMainFrame: Boolean,
        level: ShieldsLevel = ShieldsLevel.MAX,
        hostAllowlist: Set<String> = emptySet(),
        isSubFrame: Boolean = false
    ): Boolean = classifyBlockedRequest(
        requestUrl = requestUrl,
        requestHost = requestHost,
        pageHost = pageHost,
        isMainFrame = isMainFrame,
        level = level,
        hostAllowlist = hostAllowlist,
        isSubFrame = isSubFrame
    ) != null

    /**
     * Classifies a subresource request under the active [ShieldsLevel] and returns
     * its [BlockedReason] if blocked, or `null` if allowed.
     */
    fun classifyBlockedRequest(
        requestUrl: String,
        requestHost: String?,
        pageHost: String?,
        isMainFrame: Boolean,
        level: ShieldsLevel = ShieldsLevel.MAX,
        hostAllowlist: Set<String> = emptySet(),
        isSubFrame: Boolean = false
    ): BlockedReason? {
        if (isMainFrame) return null
        if (requestUrl.isBlank()) return null
        val lowerUrl = requestUrl.lowercase(Locale.ROOT)
        if (lowerUrl.startsWith("data:") || lowerUrl.startsWith("blob:") || lowerUrl.startsWith("about:")) {
            return null
        }

        val host = if (!requestHost.isNullOrBlank()) {
            normalizeHost(requestHost)
        } else {
            normalizeHost(requestUrl)
        }
        if (host.isEmpty()) return null
        if (hostAllowlist.isNotEmpty() && host in hostAllowlist) return null

        // 1. O(1) domain hash lookup (catches ~90% of ads, trackers, and analytics SDKs across all modes).
        if (isBlockedDomain(host)) return BlockedReason.AD_TRACKER
        if (isPopupOrRedirectDomain(host)) return BlockedReason.POPUP

        val normalizedPage = normalizeHost(pageHost)
        val isThirdParty = normalizedPage.isNotEmpty() && !isSameSite(host, normalizedPage)

        // ULTRA: block unknown third-party sub-frames unless explicitly allowlisted
        if (level == ShieldsLevel.ULTRA && isSubFrame && isThirdParty) {
            return BlockedReason.THIRD_PARTY_FRAME
        }

        // LOW stops after the core blocklist so finicky sites stay intact
        if (level == ShieldsLevel.LOW) return null

        // 2. Strict ad-serving subdomain prefix check (never blocks when host == pageHost).
        if (host != normalizedPage && isAdSubdomainPrefix(host, isThirdParty)) {
            return BlockedReason.AD_TRACKER
        }

        val pathStart = lowerUrl.indexOf('/', lowerUrl.indexOf("://").let { if (it >= 0) it + 3 else 0 })
        if (pathStart < 0) return null
        val pathAndQuery = lowerUrl.substring(pathStart)

        if (level == ShieldsLevel.MEDIUM) {
            // Medium checks core ad paths without aggressive third-party overlay path heuristics
            if (pathAndQuery.contains("/pagead/") || pathAndQuery.contains("/adservice") || pathAndQuery.contains("/adsbygoogle")) {
                return BlockedReason.AD_TRACKER
            }
            return null
        }

        if (matchesBlockedPath(pathAndQuery, isThirdParty)) {
            return if (pathAndQuery.contains("popunder") || pathAndQuery.contains("popup")) {
                BlockedReason.POPUP
            } else if (pathAndQuery.contains("overlay") || pathAndQuery.contains("inimage")) {
                BlockedReason.OVERLAY
            } else {
                BlockedReason.AD_TRACKER
            }
        }
        return null
    }

    private val ALWAYS_BLOCKED_SUBDOMAIN_PREFIXES = arrayOf(
        "ads.", "ad.", "adserver.", "adservice.", "pagead.", "pagead2.",
        "pubads.", "securepubads.", "adx.", "adtag.", "adclick.",
        "popunder.", "banners.", "syndication.", "servedby."
    )

    private val THIRD_PARTY_AD_SUBDOMAIN_PREFIXES = arrayOf(
        "trk.", "track.", "tracker.", "analytics.", "metrics.",
        "pixel.", "ssp.", "dsp.", "rtb."
    )

    private fun isAdSubdomainPrefix(host: String, isThirdParty: Boolean): Boolean {
        for (prefix in ALWAYS_BLOCKED_SUBDOMAIN_PREFIXES) {
            if (host.startsWith(prefix)) return true
        }
        if (isThirdParty) {
            for (prefix in THIRD_PARTY_AD_SUBDOMAIN_PREFIXES) {
                if (host.startsWith(prefix)) return true
            }
        }
        return false
    }

    private val SUSPICIOUS_REDIRECT_HINTS = arrayOf(
        "/afu.php", "/redirect.php", "/popunder", "clicktag=", "adclick",
        "zoneid=", "campaignid=", "aff_id=", "subid=", "pop_under", "popunder="
    )

    /**
     * Checks whether a URL carries common ad pop-under or forced redirect parameters.
     */
    fun hasSuspiciousRedirectUrl(rawUrl: String): Boolean {
        val lower = rawUrl.lowercase(Locale.ROOT)
        for (hint in SUSPICIOUS_REDIRECT_HINTS) {
            if (lower.contains(hint)) return true
        }
        return false
    }

    /**
     * Determines whether an outgoing main-frame redirect should be blocked as an unwanted
     * automatic third-party ad redirect or pop-under trap under the active [ShieldsLevel].
     */
    fun shouldBlockRedirect(
        targetUri: Uri,
        currentPageUrl: String?,
        hasGesture: Boolean,
        isRedirect: Boolean,
        level: ShieldsLevel = ShieldsLevel.MAX,
        hostAllowlist: Set<String> = emptySet()
    ): Boolean {
        val targetHost = normalizeHost(targetUri.host)
        if (targetHost.isEmpty()) return false
        if (hostAllowlist.isNotEmpty() && targetHost in hostAllowlist) return false
        val targetUrl = targetUri.toString()

        // Always block known pop-under / aggressive ad-redirect domains without explicit safe intent.
        if (isPopupOrRedirectDomain(targetHost)) return true

        val currentHost = normalizeHost(currentPageUrl)
        val isCrossSite = currentHost.isNotEmpty() && !isSameSite(targetHost, currentHost)

        // LOW allows most navigation except known pop-under networks & obvious auto ad redirects
        if (level == ShieldsLevel.LOW) {
            return !hasGesture && isRedirect && isCrossSite && isBlockedDomain(targetHost)
        }

        // Block suspicious pop-under/redirect traps across sites even when triggered by a click-jacked tap.
        if (isCrossSite && hasSuspiciousRedirectUrl(targetUrl)) return true

        // Block automatic (non-user-tap) redirects to blocked ad/tracker domains or ad subdomains.
        if (!hasGesture && (isBlockedDomain(targetHost) || isAdSubdomainPrefix(targetHost, isCrossSite))) return true

        // ULTRA locks down automatic unprompted cross-site redirects entirely unless host is allowlisted
        if (level == ShieldsLevel.ULTRA && !hasGesture && isRedirect && isCrossSite) {
            return true
        }

        // Block automatic cross-site HTTP/JS redirects to blocked or suspicious hosts.
        if (!hasGesture && isRedirect && isCrossSite) {
            if (isBlockedDomain(targetHost) || isAdSubdomainPrefix(targetHost, true)) return true
        }
        return false
    }

    /**
     * Returns the appropriate cosmetic/overlay JS injector for the active [ShieldsLevel].
     */
    fun cosmeticFilterJsForLevel(level: ShieldsLevel): String = when (level) {
        ShieldsLevel.LOW -> ""
        ShieldsLevel.MEDIUM -> """
            (function(){
              if(window.__galaCosmeticMed)return; window.__galaCosmeticMed=true;
              var st=document.createElement('style');
              st.textContent='ins.adsbygoogle,[id^="google_ads_"],[id^="div-gpt-ad"],.adsbygoogle,.ad-banner,.ad-slot{display:none!important;height:0!important;visibility:hidden!important;}';
              (document.head||document.documentElement).appendChild(st);
            })();
        """.trimIndent()
        ShieldsLevel.MAX -> COSMETIC_FILTER_JS
        ShieldsLevel.ULTRA -> COSMETIC_FILTER_JS + "\n" + """
            (function(){
              try{
                window.open=function(){return null;};
                document.querySelectorAll('iframe[src*="ads"],iframe[sandbox],div[style*="z-index: 2147483647"],div[style*="z-index:2147483647"]').forEach(function(el){
                  if(!el.querySelector('video')){el.remove();}
                });
              }catch(e){}
            })();
        """.trimIndent()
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
        if (pathAndQuery.contains("/ima3.js")) return true
        if (pathAndQuery.contains("/amp-ad")) return true
        if (pathAndQuery.contains("/google_ads")) return true
        if (pathAndQuery.contains("/div-gpt-ad")) return true
        if (pathAndQuery.contains("/adserver/") || pathAndQuery.contains("/ad_server/")) return true
        if (pathAndQuery.contains("/richmedia/")) return true
        if (pathAndQuery.contains("/interstitial_ad") || pathAndQuery.contains("/vignette")) return true
        if (pathAndQuery.contains("/mcanvas") || pathAndQuery.contains("/celtra")) return true
        if (pathAndQuery.contains("/bonzai") || pathAndQuery.contains("/hockeycurve")) return true
        if (pathAndQuery.contains("/adgebra") || pathAndQuery.contains("/vdo.ai")) return true
        if (pathAndQuery.contains("/andbeyond") || pathAndQuery.contains("/clmbtech")) return true
        if (pathAndQuery.contains("/adpushup")) return true
        if (pathAndQuery.contains("/inimage") || pathAndQuery.contains("/in-image")) return true
        if (pathAndQuery.contains("/inscreen") || pathAndQuery.contains("/in-screen")) return true
        if (pathAndQuery.contains("/dfp.js") || pathAndQuery.contains("/openrtb")) return true
        if (pathAndQuery.contains("/header-bidding")) return true
        if (pathAndQuery.contains("/floorad") || pathAndQuery.contains("/floor-ad")) return true
        if (isThirdParty) {
            if (pathAndQuery.contains("/collect?")) return true
            if (pathAndQuery.contains("/beacon?")) return true
            if (pathAndQuery.contains("/telemetry")) return true
            if (pathAndQuery.contains("/tr?id=")) return true
            if (pathAndQuery.contains("/ads/banner")) return true
            if (pathAndQuery.contains("/sponsors/") || pathAndQuery.contains("/sponsored/")) return true
            if (pathAndQuery.contains("/events/track")) return true
            if (pathAndQuery.contains("/clicktag") || pathAndQuery.contains("/adclick")) return true
            if (pathAndQuery.contains("/adview") || pathAndQuery.contains("/adtag")) return true
            if (pathAndQuery.contains("/adunit") || pathAndQuery.contains("/adbox")) return true
            if (pathAndQuery.contains("/adframe") || pathAndQuery.contains("/banner/")) return true
            if (pathAndQuery.contains("/banners/") || pathAndQuery.contains("/nativead")) return true
            if (pathAndQuery.contains("/native-ad") || pathAndQuery.contains("/outstream")) return true
            if (pathAndQuery.contains("/inread") || pathAndQuery.contains("/floating-ad")) return true
            if (pathAndQuery.contains("/sticky-ad") || pathAndQuery.contains("/anchor-ad")) return true
            if (pathAndQuery.contains("/rtb/") || pathAndQuery.contains("/vast/")) return true
            if (pathAndQuery.contains("/vpaid") || pathAndQuery.contains("/hb.js")) return true
        }
        return false
    }

    /**
     * Lightweight, idempotent cosmetic CSS + throttled MutationObserver + popup guard injected
     * early on page load. Hides ad banners, rich-media/in-image floating overlays, and interstitials
     * without disturbing core navigation, articles, video players, or login dialogs.
     */
    val COSMETIC_FILTER_JS: String = """
        (function() {
            try {
                var STYLE_ID = 'gala-shields-cosmetic-css';
                var AD_CSS = [
                    '.ad-banner,.ad-container,.ad-wrapper,.ad-slot,.ad-box,.ad-unit,.ad-space,',
                    '.ads-container,.ads-wrapper,.ads-banner,.adsbox,.adsbygoogle,ins.adsbygoogle,',
                    'ins[data-ad-status],amp-ad,amp-embed,amp-sticky-ad,amp-fx-flying-carpet,zeus-ad,ad-slot,fbs-ad,',
                    '.sponsored-content,.sponsored-post,.sponsored-ad,.native-ad,.promo-banner,',
                    '.banner-ad,.sticky-ad,.floating-ad,.bottom-ad,.top-ad,.sidebar-ad,.interstitial-ad,',
                    '.taboola-widget,.trc_related_container,.OUTBRAIN,[id*="google_ads"],',
                    '[id^="div-gpt-ad"],[id^="aswift_"],[id*="google_vignette"],[id^="taboola-"],[id^="outbrain_widget"],',
                    '[data-ad-slot],[data-ad-unit],[data-ad-client],[data-google-query-id],[data-google-av-cxn],',
                    '[data-ad-name],[data-ad-type],[data-ad-id],[data-ad-manager-id],',
                    '[aria-label="Advertisement"],[aria-label="advertisement"],[aria-label="Sponsored"],[title="Advertisement"],',
                    '[id*="celtra"],[class*="celtra"],[id*="mcanvas"],[class*="mcanvas"],[id*="bonzai"],[class*="bonzai"],',
                    '[id*="hockeycurve"],[class*="hockeycurve"],[id*="gumgum"],[class*="gumgum"],',
                    '[id*="seedtag"],[class*="seedtag"],[id*="kargo"],[class*="kargo"],[id*="teads"],[class*="teads"],',
                    '[id*="adpushup"],[class*="adpushup"],[id*="vdo_ai"],[id*="vdo-ai"],[class*="vdo-ai"],',
                    '[id*="andbeyond"],[class*="andbeyond"],[id*="colombia"],[class*="colombia"],',
                    '[id*="adgebra"],[class*="adgebra"],[id*="izooto"],[class*="izooto"],',
                    '[id*="connatix"],[class*="connatix"],[id*="primis"],[class*="primis"],[id*="aniview"],[class*="aniview"],',
                    '[id*="mgid"],[class*="mgid"],[id*="revcontent"],[class*="revcontent"],[id*="zergnet"],[class*="zergnet"],',
                    '[id*="ezoic"],[class*="ezoic"],[id*="playwire"],[class*="playwire"],',
                    '[id*="mediavine"],[class*="mediavine"],[id*="adthrive"],[class*="adthrive"],',
                    '[class*="ad-overlay"],[id*="ad-overlay"],[class*="overlay-ad"],[id*="overlay-ad"],',
                    '[class*="in-image-ad"],[class*="inimage-ad"],[class*="in-screen-ad"],[class*="inscreen-ad"],',
                    '[class*="floor-ad"],[class*="anchor-ad"],[class*="flyin-ad"],[class*="fly-in-ad"],',
                    '[class*="interstitial-overlay"],[class*="ads-sticky"],[class*="ad-sticky"],[class*="ad-float"],',
                    '[class*="dfp-ad"],[id*="dfp-ad"],[class*="gam-ad"],[class*="gpt-ad"],[id*="ad_unit"],[class*="ad_unit"],',
                    'iframe[src*="2mdn.net"],iframe[src*="googletagservices.com"],',
                    'iframe[src*="doubleclick.net"],iframe[src*="googlesyndication.com"],',
                    'iframe[src*="adservice.google"],iframe[src*="taboola.com"],iframe[src*="outbrain.com"],iframe[src*="mgid.com"],',
                    'iframe[src*="popads.net"],iframe[src*="exoclick.com"],iframe[src*="adsterra.com"],',
                    'iframe[src*="celtra.com"],iframe[src*="mcanvas.com"],iframe[src*="bonzai.co"],',
                    'iframe[src*="gumgum.com"],iframe[src*="seedtag.com"],iframe[src*="teads.tv"],',
                    'iframe[src*="clmbtech.com"],iframe[src*="andbeyond.media"],iframe[src*="vdo.ai"],',
                    'iframe[src*="adgebra"],iframe[src*="criteo"],iframe[src*="pubmatic"],iframe[src*="adnxs"],iframe[src*="rubiconproject"],',
                    'iframe[id^="google_ads_iframe"],iframe[name^="google_ads_iframe"],iframe[id^="aswift_"],iframe[name^="aswift_"]',
                    '{display:none!important;visibility:hidden!important;height:0!important;min-height:0!important;max-height:0!important;margin:0!important;padding:0!important;overflow:hidden!important;pointer-events:none!important;}'
                ].join('');

                function ensureStyle() {
                    if (!document.getElementById(STYLE_ID)) {
                        var style = document.createElement('style');
                        style.id = STYLE_ID;
                        style.type = 'text/css';
                        style.textContent = AD_CSS;
                        (document.head || document.documentElement).appendChild(style);
                    }
                }
                ensureStyle();

                if (!window.__galaShieldsPopupGuard) {
                    window.__galaShieldsPopupGuard = true;
                    var origOpen = window.open;
                    window.open = function(url, name, specs) {
                        var u = String(url || '').toLowerCase();
                        if (!u || /2mdn|doubleclick|googletagservices|googlesyndication|popads|popcash|propeller|adsterra|exoclick|taboola|outbrain|mgid|clickadu|adcash|juicyads|hilltopads|clmbtech|andbeyond|vdo\.ai|mcanvas|celtra|bonzai|adgebra|adnxs|criteo|pubmatic|monetag|richads|ad-?maven|onclasrv|pemsrv|magsrv/.test(u)) {
                            return null;
                        }
                        if (typeof origOpen === 'function') {
                            return origOpen.apply(window, arguments);
                        }
                        return null;
                    };
                }

                var host = (location.hostname || '').toLowerCase().replace(/^www\./, '').replace(/^m\./, '');
                var isSafeMajorSite = /(^|\.)(google\.com|youtube\.com|music\.youtube\.com|wikipedia\.org|github\.com|reddit\.com|instagram\.com|facebook\.com|x\.com|twitter\.com|amazon\.[a-z.]+|flipkart\.com)$/.test(host);

                var AD_URL_RE = /2mdn\.net|doubleclick\.net|googlesyndication\.com|googletagservices\.com|googleadservices\.com|adservice\.google|taboola\.com|outbrain\.com|mgid\.com|popads\.net|popcash\.net|propellerads\.com|adsterra\.com|exoclick\.com|clickadu\.com|adcash\.com|hilltopads\.net|monetag\.com|celtra\.com|mcanvas\.com|bonzai\.co|hockeycurve\.com|gumgum\.com|seedtag\.com|teads\.tv|kargo\.com|clmbtech\.com|andbeyond\.media|vdo\.ai|adgebra\.co\.in|adpushup\.com|criteo\.|pubmatic\.|adnxs\.com|rubiconproject\.|izooto\.com|clicktag|adclick/i;
                var AD_TOKEN_RE = /(^|[-_\s])(ad|ads|adv|advert|advertisement|sponsored|dfp|gpt|gam|celtra|mcanvas|bonzai|hockeycurve|gumgum|seedtag|teads|kargo|inimage|inscreen|floorad|vignette|interstitial|outstream|adpushup|andbeyond|clmbtech|adgebra|richmedia)([-_\s]|$)/i;
                var CLOSE_TXT_RE = /^(\s*[x×✕✖✗]\s*|close|skip)$/i;
                var SAFE_TAG_RE = /^(HTML|BODY|HEADER|NAV|FOOTER|MAIN|ARTICLE|SECTION|FORM|VIDEO|AUDIO|INPUT|TEXTAREA|SELECT)$/i;

                function hideEl(el) {
                    if (!el || el.dataset.galaShielded) return;
                    el.dataset.galaShielded = '1';
                    el.style.setProperty('display', 'none', 'important');
                    el.style.setProperty('visibility', 'hidden', 'important');
                    el.style.setProperty('pointer-events', 'none', 'important');
                    el.style.setProperty('opacity', '0', 'important');
                }

                function isThirdPartyUrl(rawUrl) {
                    if (!rawUrl || rawUrl.indexOf('http') !== 0) return false;
                    try {
                        var uHost = new URL(rawUrl, location.href).hostname.toLowerCase().replace(/^www\./, '').replace(/^m\./, '');
                        if (!uHost || uHost === host) return false;
                        var hParts = host.split('.');
                        var uParts = uHost.split('.');
                        if (hParts.length >= 2 && uParts.length >= 2) {
                            if (hParts.slice(-2).join('.') === uParts.slice(-2).join('.')) return false;
                        }
                        return true;
                    } catch (e) {
                        return false;
                    }
                }

                function hasTinyCloseButton(container) {
                    var btns = container.querySelectorAll('button, [role="button"], span, div, a, svg');
                    var limit = Math.min(btns.length, 40);
                    for (var i = 0; i < limit; i++) {
                        var b = btns[i];
                        var txt = (b.textContent || '').trim();
                        var aria = (b.getAttribute('aria-label') || b.getAttribute('title') || b.className || b.id || '').toString();
                        if (CLOSE_TXT_RE.test(txt) || /close[-_\s]?btn|btn[-_\s]?close|dismiss|skip[-_\s]?ad|close[-_\s]?ad|ad[-_\s]?close/i.test(aria)) {
                            var br = b.getBoundingClientRect();
                            if (br.width > 8 && br.width <= 48 && br.height > 8 && br.height <= 48) {
                                return true;
                            }
                        }
                    }
                    return false;
                }

                function hasAdSignal(el) {
                    var meta = (el.id || '') + ' ' + (typeof el.className === 'string' ? el.className : '') + ' ' + (el.getAttribute('aria-label') || '') + ' ' + (el.getAttribute('title') || '') + ' ' + (el.getAttribute('name') || '');
                    if (AD_TOKEN_RE.test(meta) || AD_URL_RE.test(meta)) return true;
                    var attrs = el.attributes;
                    if (attrs) {
                        for (var i = 0; i < attrs.length; i++) {
                            var nm = attrs[i].name || '';
                            var val = attrs[i].value || '';
                            if (/^data-(ad|gpt|dfp|gam|celtra|mcanvas|bonzai|gumgum|seedtag|google-query|sponsor)/i.test(nm)) return true;
                            if (val && AD_URL_RE.test(val)) return true;
                        }
                    }
                    var links = el.querySelectorAll('a[href], iframe[src], img[src], script[src]');
                    var lLimit = Math.min(links.length, 16);
                    for (var j = 0; j < lLimit; j++) {
                        var ref = links[j].getAttribute('href') || links[j].getAttribute('src') || '';
                        if (ref && AD_URL_RE.test(ref)) return true;
                    }
                    return false;
                }

                function overlaysContentImage(el, rect) {
                    if (isSafeMajorSite) return false;
                    var scope = el.parentElement;
                    if (scope && scope.parentElement && scope.querySelectorAll('img').length <= 1) {
                        scope = scope.parentElement;
                    }
                    if (!scope) return false;
                    var imgs = scope.querySelectorAll('img');
                    for (var i = 0; i < Math.min(imgs.length, 8); i++) {
                        var im = imgs[i];
                        if (el.contains(im)) continue;
                        var ir = im.getBoundingClientRect();
                        if (ir.width < 180 || ir.height < 120) continue;
                        var overlapW = Math.min(rect.right, ir.right) - Math.max(rect.left, ir.left);
                        var overlapH = Math.min(rect.bottom, ir.bottom) - Math.max(rect.top, ir.top);
                        if (overlapW > ir.width * 0.4 && overlapH > ir.height * 0.4) {
                            var hasRichMedia = el.querySelector('canvas, iframe, svg') !== null;
                            var overlayImgs = el.querySelectorAll('img[src]');
                            var hasThirdPartyImg = false;
                            for (var k = 0; k < Math.min(overlayImgs.length, 8); k++) {
                                if (isThirdPartyUrl(overlayImgs[k].getAttribute('src') || '')) {
                                    hasThirdPartyImg = true;
                                    break;
                                }
                            }
                            if (hasRichMedia || hasThirdPartyImg) return true;
                        }
                    }
                    return false;
                }

                function sweepAds() {
                    ensureStyle();
                    // 1. Hide ad iframes added dynamically
                    var iframes = document.querySelectorAll('iframe');
                    for (var i = 0; i < iframes.length; i++) {
                        var f = iframes[i];
                        if (f.dataset.galaShielded) continue;
                        var fSrc = f.getAttribute('src') || f.getAttribute('data-src') || '';
                        var fId = (f.id || '') + ' ' + (f.name || '') + ' ' + (typeof f.className === 'string' ? f.className : '');
                        if ((fSrc && AD_URL_RE.test(fSrc)) || /google_ads_iframe|aswift_|celtra|mcanvas|bonzai|gumgum|seedtag|teads|taboola|outbrain|mgid|adgebra|vdo[-_]?ai|andbeyond|clmbtech/i.test(fId)) {
                            hideEl(f);
                        }
                    }
                    if (isSafeMajorSite) return;

                    // 2. Scan positioned/floating overlay elements (catches rich-media in-image & interactive overlay ads)
                    var vw = window.innerWidth || 360;
                    var vh = window.innerHeight || 640;
                    var allBoxes = document.querySelectorAll('div, aside, ins, section, span');
                    var candidates = [];
                    if (allBoxes.length <= 900) {
                        candidates = allBoxes;
                    } else {
                        var targeted = document.querySelectorAll('[style*="position"], [style*="z-index"], [id*="ad"], [class*="ad"], ins, aside, [data-ad-slot], [data-ad-unit]');
                        for (var t = 0; t < targeted.length; t++) candidates.push(targeted[t]);
                        var tailStart = allBoxes.length - 300;
                        for (var b = tailStart; b < allBoxes.length; b++) candidates.push(allBoxes[b]);
                    }
                    for (var j = 0; j < candidates.length; j++) {
                        var el = candidates[j];
                        if (!el || el.dataset.galaShielded || SAFE_TAG_RE.test(el.tagName)) continue;
                        if (el.getAttribute('role') === 'dialog' || el.getAttribute('aria-modal') === 'true') continue;
                        if (el.querySelector('input, textarea, select, video')) continue;
                        var st = window.getComputedStyle(el);
                        if (!st || (st.position !== 'fixed' && st.position !== 'absolute')) continue;
                        var zi = parseInt(st.zIndex, 10) || 0;
                        if (zi < 10 && st.position === 'absolute') continue;
                        var r = el.getBoundingClientRect();
                        if (r.width < 80 || r.height < 60) continue;
                        if (r.width >= vw * 0.92 && r.height >= vh * 0.92) continue;

                        if (hasAdSignal(el) && (zi >= 2 || hasTinyCloseButton(el))) {
                            hideEl(el);
                        } else if (hasTinyCloseButton(el) && overlaysContentImage(el, r)) {
                            hideEl(el);
                        } else if (
                            zi >= 50 &&
                            r.width >= vw * 0.5 &&
                            r.height >= vh * 0.5 &&
                            (el.textContent || '').trim().length === 0 &&
                            el.querySelector('img, svg, canvas, video, button, [role="button"], input') === null
                        ) {
                            // Invisible click-jacking overlay trap (transparent empty layer waiting to open pop-unders)
                            var bg = st.backgroundColor || '';
                            var alphaMatch = bg.match(/rgba\(\s*\d+\s*,\s*\d+\s*,\s*\d+\s*,\s*([0-9.]+)\s*\)/i);
                            var bgAlpha = bg === 'transparent' ? 0 : (alphaMatch ? parseFloat(alphaMatch[1]) : 1);
                            var op = parseFloat(st.opacity);
                            if (op <= 0.08 || bgAlpha <= 0.08) {
                                hideEl(el);
                            }
                        }
                    }

                    // 3. Neutralize invisible full-screen cross-origin click-trap anchors (<a target="_blank">)
                    var anchors = document.querySelectorAll('a[target="_blank"]');
                    for (var a = 0; a < Math.min(anchors.length, 40); a++) {
                        var an = anchors[a];
                        if (an.dataset.galaShielded) continue;
                        var href = an.getAttribute('href') || '';
                        if (!href || (!isThirdPartyUrl(href) && !AD_URL_RE.test(href))) continue;
                        var ast = window.getComputedStyle(an);
                        if (!ast || (ast.position !== 'fixed' && ast.position !== 'absolute')) continue;
                        var ar = an.getBoundingClientRect();
                        if (ar.width >= vw * 0.45 && ar.height >= vh * 0.45 && (an.textContent || '').trim().length === 0) {
                            hideEl(an);
                        }
                    }
                }

                window.__galaShieldsSweep = sweepAds;
                sweepAds();

                if (!window.__galaShieldsObserver) {
                    var timer = null;
                    function scheduleSweep() {
                        if (timer) return;
                        timer = setTimeout(function() {
                            timer = null;
                            try { sweepAds(); } catch (e) {}
                        }, 180);
                    }
                    window.__galaShieldsObserver = new MutationObserver(scheduleSweep);
                    window.__galaShieldsObserver.observe(document.documentElement, {
                        childList: true,
                        subtree: true
                    });
                    [900, 2200, 4500, 7500].forEach(function(ms) {
                        setTimeout(function() { try { sweepAds(); } catch (e) {} }, ms);
                    });
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun blockedDomainCount(): Int = blockedDomains.size
}
