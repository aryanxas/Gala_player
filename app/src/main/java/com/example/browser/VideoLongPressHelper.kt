package com.example.browser

import android.net.Uri
import android.util.Log
import android.webkit.CookieManager
import org.json.JSONObject
import java.util.Locale

data class LongPressedVideoPayload(
    val rawSrc: String,
    val srcType: String,
    val sourceUrls: List<String>,
    val posterUrl: String,
    val width: Int,
    val height: Int,
    val durationSec: Double,
    val postUrl: String,
    val shortcode: String,
    val pageUrl: String,
    val pageTitle: String,
    val isPlaying: Boolean,
    val hasMediaKeys: Boolean
)

sealed class LongPressResolution {
    data class Resolved(val video: SniffedVideo, val matchReason: String) : LongPressResolution()
    data class NeedsExtraction(val postUrl: String, val payload: LongPressedVideoPayload) : LongPressResolution()
    data class Protected(val message: String) : LongPressResolution()
    data class Unresolved(val message: String, val payload: LongPressedVideoPayload) : LongPressResolution()
}

object VideoLongPressHelper {
    const val TAG = "VideoLongPress"

    /**
     * Injected in WebViewClient.onPageFinished (idempotent).
     * - Detects a ~500ms single-finger hold anywhere over a <video>, even under transparent
     *   overlay <div> layers (Instagram Reels/feed, etc.) via document.elementsFromPoint().
     * - Cancels if finger moves >10px, lifts early, or the page scrolls.
     * - Prevents context menu / text selection only when a video hold fires, flashes a subtle
     *   cyan outline around the targeted video, and forwards rich metadata to Kotlin.
     */
    val VIDEO_LONG_PRESS_JS: String = """
(function() {
  if (window.__galaLongPressInstalled) return;
  window.__galaLongPressInstalled = true;

  var HOLD_MS = 500;
  var MOVE_CANCEL_PX = 10;
  var timerId = null;
  var startX = 0;
  var startY = 0;
  var suppressContextUntil = 0;
  var lastScrollReport = 0;

  function clearHold() {
    if (timerId !== null) {
      clearTimeout(timerId);
      timerId = null;
    }
  }

  function isRectHit(rect, x, y, pad) {
    if (!rect || rect.width < 40 || rect.height < 40) return false;
    return x >= rect.left - pad && x <= rect.right + pad &&
           y >= rect.top - pad && y <= rect.bottom + pad;
  }

  function isVisibleVideo(v) {
    if (!v || v.tagName !== 'VIDEO') return false;
    var rect = v.getBoundingClientRect();
    if (rect.width < 40 || rect.height < 40) return false;
    if (rect.bottom < 0 || rect.right < 0 ||
        rect.top > (window.innerHeight || document.documentElement.clientHeight) ||
        rect.left > (window.innerWidth || document.documentElement.clientWidth)) {
      return false;
    }
    try {
      var st = window.getComputedStyle(v);
      if (st && (st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity) === 0)) {
        return false;
      }
    } catch (_) {}
    return true;
  }

  function findVideoAtPoint(x, y) {
    var stack = [];
    try {
      if (document.elementsFromPoint) {
        stack = document.elementsFromPoint(x, y) || [];
      }
    } catch (_) {}

    // 1. Direct <video> hit inside overlay stack
    for (var i = 0; i < stack.length; i++) {
      var el = stack[i];
      if (el && el.tagName === 'VIDEO' && isVisibleVideo(el)) {
        return el;
      }
    }

    // 2. Descendant <video> inside a small/specific container under the touch point
    var best = null;
    var bestArea = Infinity;
    for (var j = 0; j < stack.length; j++) {
      var node = stack[j];
      if (!node || !node.querySelectorAll) continue;
      // Avoid jumping up to body/html immediately before checking tighter containers
      if (node === document.body || node === document.documentElement) continue;
      var vids = node.querySelectorAll('video');
      for (var k = 0; k < vids.length; k++) {
        var v = vids[k];
        if (!isVisibleVideo(v)) continue;
        var rect = v.getBoundingClientRect();
        if (isRectHit(rect, x, y, 14)) {
          var area = rect.width * rect.height;
          if (area < bestArea) {
            bestArea = area;
            best = v;
          }
        }
      }
      if (best) return best;
    }

    // 3. Fallback scan of all visible videos whose rect encloses (x, y)
    var allVids = document.querySelectorAll('video');
    var fallback = null;
    var fallbackScore = -1;
    for (var m = 0; m < allVids.length; m++) {
      var cand = allVids[m];
      if (!isVisibleVideo(cand)) continue;
      var r = cand.getBoundingClientRect();
      if (isRectHit(r, x, y, 14)) {
        var playing = (!cand.paused && !cand.ended) ? 10 : 0;
        var score = playing + 1;
        if (score > fallbackScore) {
          fallbackScore = score;
          fallback = cand;
        }
      }
    }
    return fallback;
  }

  function normalizeHref(href) {
    if (!href || typeof href !== 'string') return '';
    try {
      return new URL(href, window.location.href).href;
    } catch (_) {
      return '';
    }
  }

  function extractShortcode(url) {
    if (!url) return '';
    var m = url.match(/\/(?:reel|reels|p|tv)\/([A-Za-z0-9_-]{4,})/i);
    return m && m[1] ? m[1] : '';
  }

  function findNearestPostUrl(video) {
    var selectors = 'a[href*="/reel/"], a[href*="/reels/"], a[href*="/p/"], a[href*="/tv/"]';
    var cur = video;
    for (var depth = 0; depth < 14 && cur; depth++) {
      if (cur.tagName === 'A' && cur.getAttribute) {
        var selfHref = cur.getAttribute('href') || '';
        if (/\/(reel|reels|p|tv)\//i.test(selfHref)) {
          return normalizeHref(selfHref);
        }
      }
      if (cur.querySelectorAll) {
        var links = cur.querySelectorAll(selectors);
        if (links && links.length > 0) {
          // Prefer a link whose href has a clean shortcode
          for (var i = 0; i < links.length; i++) {
            var norm = normalizeHref(links[i].getAttribute('href'));
            if (extractShortcode(norm)) return norm;
          }
          var fallbackNorm = normalizeHref(links[0].getAttribute('href'));
          if (fallbackNorm) return fallbackNorm;
        }
      }
      if (cur.tagName === 'ARTICLE') break;
      cur = cur.parentElement;
    }
    var here = window.location.href || '';
    if (/\/(reel|reels|p|tv)\//i.test(here)) return here;
    return '';
  }

  function flashHighlight(video) {
    try {
      var prevOutline = video.style.outline;
      var prevOffset = video.style.outlineOffset;
      var prevShadow = video.style.boxShadow;
      video.style.outline = '2.5px solid #00E5FF';
      video.style.outlineOffset = '-3px';
      video.style.boxShadow = '0 0 18px rgba(0, 229, 255, 0.55)';
      setTimeout(function() {
        try {
          video.style.outline = prevOutline;
          video.style.outlineOffset = prevOffset;
          video.style.boxShadow = prevShadow;
        } catch (_) {}
      }, 900);
    } catch (_) {}
  }

  function buildPayload(video) {
    var rect = video.getBoundingClientRect();
    var currentSrc = (video.currentSrc || '').trim();
    var attrSrc = (video.getAttribute && video.getAttribute('src') ? video.getAttribute('src') : '').trim();
    var sourceUrls = [];
    var sources = video.querySelectorAll ? video.querySelectorAll('source') : [];
    for (var i = 0; i < sources.length; i++) {
      var s = (sources[i].src || (sources[i].getAttribute && sources[i].getAttribute('src')) || '').trim();
      if (s) sourceUrls.push(s);
    }
    var rawSrc = currentSrc || attrSrc || (sourceUrls.length > 0 ? sourceUrls[0] : '');
    var srcType = 'empty';
    if (rawSrc.indexOf('http://') === 0 || rawSrc.indexOf('https://') === 0) {
      srcType = 'http';
    } else if (rawSrc.indexOf('blob:') === 0) {
      srcType = 'blob';
    } else if (rawSrc.length > 0) {
      srcType = 'other';
    }
    var postUrl = findNearestPostUrl(video);
    var shortcode = extractShortcode(postUrl) || extractShortcode(window.location.href || '');
    var dur = (typeof video.duration === 'number' && isFinite(video.duration)) ? video.duration : 0;
    return {
      rawSrc: rawSrc,
      srcType: srcType,
      sourceUrls: sourceUrls,
      posterUrl: (video.poster || (video.getAttribute && video.getAttribute('poster')) || '').trim(),
      width: video.videoWidth || Math.round(rect.width) || 0,
      height: video.videoHeight || Math.round(rect.height) || 0,
      durationSec: dur,
      postUrl: postUrl,
      shortcode: shortcode,
      pageUrl: window.location.href || '',
      pageTitle: document.title || '',
      isPlaying: !video.paused && !video.ended,
      hasMediaKeys: !!video.mediaKeys
    };
  }

  document.addEventListener('touchstart', function(e) {
    clearHold();
    if (!e.touches || e.touches.length !== 1) return;
    var t = e.touches[0];
    startX = t.clientX;
    startY = t.clientY;

    // Only arm timer if something video-related is under the finger
    var targetVideo = findVideoAtPoint(startX, startY);
    if (!targetVideo) return;

    timerId = setTimeout(function() {
      timerId = null;
      var v = findVideoAtPoint(startX, startY) || targetVideo;
      if (!v) return;
      suppressContextUntil = Date.now() + 1200;
      try {
        var sel = window.getSelection && window.getSelection();
        if (sel && sel.removeAllRanges) sel.removeAllRanges();
      } catch (_) {}
      try {
        if (navigator.vibrate) navigator.vibrate(20);
      } catch (_) {}
      flashHighlight(v);
      try {
        if (window.GalaVideoSniffer && window.GalaVideoSniffer.onVideoLongPressed) {
          window.GalaVideoSniffer.onVideoLongPressed(JSON.stringify(buildPayload(v)));
        }
      } catch (_) {}
    }, HOLD_MS);
  }, { passive: true, capture: true });

  document.addEventListener('touchmove', function(e) {
    if (timerId === null) return;
    if (!e.touches || e.touches.length !== 1) {
      clearHold();
      return;
    }
    var t = e.touches[0];
    var dx = t.clientX - startX;
    var dy = t.clientY - startY;
    if (Math.sqrt(dx * dx + dy * dy) > MOVE_CANCEL_PX) {
      clearHold();
    }
  }, { passive: true, capture: true });

  document.addEventListener('touchend', clearHold, { passive: true, capture: true });
  document.addEventListener('touchcancel', clearHold, { passive: true, capture: true });

  document.addEventListener('scroll', function() {
    clearHold();
    var now = Date.now();
    if (now - lastScrollReport > 250) {
      lastScrollReport = now;
      try {
        if (window.GalaVideoSniffer && window.GalaVideoSniffer.onPageScrolled) {
          window.GalaVideoSniffer.onPageScrolled();
        }
      } catch (_) {}
    }
  }, { passive: true, capture: true });

  document.addEventListener('contextmenu', function(e) {
    if (Date.now() < suppressContextUntil) {
      e.preventDefault();
      e.stopPropagation();
    }
  }, { passive: false, capture: true });
})();
""".trimIndent()

    fun parsePayload(rawJson: String?): LongPressedVideoPayload? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(rawJson)
            val sourcesArr = obj.optJSONArray("sourceUrls")
            val sources = buildList {
                if (sourcesArr != null) {
                    for (i in 0 until sourcesArr.length()) {
                        val s = sourcesArr.optString(i).trim()
                        if (s.isNotEmpty() && s.length <= 4096) add(s)
                    }
                }
            }
            LongPressedVideoPayload(
                rawSrc = obj.optString("rawSrc").trim().take(4096),
                srcType = obj.optString("srcType").trim().ifBlank { "empty" },
                sourceUrls = sources,
                posterUrl = obj.optString("posterUrl").trim().take(2048),
                width = obj.optInt("width", 0).coerceAtLeast(0),
                height = obj.optInt("height", 0).coerceAtLeast(0),
                durationSec = obj.optDouble("durationSec", 0.0).takeIf { it.isFinite() } ?: 0.0,
                postUrl = obj.optString("postUrl").trim().take(2048),
                shortcode = obj.optString("shortcode").trim().take(128),
                pageUrl = obj.optString("pageUrl").trim().take(2048),
                pageTitle = obj.optString("pageTitle").trim().take(160),
                isPlaying = obj.optBoolean("isPlaying", false),
                hasMediaKeys = obj.optBoolean("hasMediaKeys", false)
            )
        }.onFailure { err ->
            Log.e(TAG, "Failed to parse long-press payload: ${err.localizedMessage}")
        }.getOrNull()
    }

    fun resolveLongPressedVideo(
        payload: LongPressedVideoPayload,
        candidates: List<SniffedVideo>,
        fallbackPageUrl: String?,
        fallbackPageTitle: String?,
        userAgent: String?
    ): LongPressResolution {
        val effectivePageUrl = payload.pageUrl.takeIf { BrowserSecurityHelper.isSafeHttpUrl(it) }
            ?: fallbackPageUrl
        val effectiveTitle = payload.pageTitle.ifBlank { fallbackPageTitle.orEmpty() }

        Log.d(
            TAG,
            "Long-press received: srcType=${payload.srcType}, rawSrc=${payload.rawSrc.take(120)}, " +
                "sources=${payload.sourceUrls.size}, postUrl=${payload.postUrl}, " +
                "shortcode=${payload.shortcode}, dims=${payload.width}x${payload.height}, " +
                "poster=${payload.posterUrl.take(80)}, playing=${payload.isPlaying}, " +
                "drm=${payload.hasMediaKeys}, candidates=${candidates.size}"
        )

        // 1. DRM-protected video check
        if (payload.hasMediaKeys) {
            Log.w(TAG, "Video has active MediaKeys (DRM protected).")
            return LongPressResolution.Protected(
                "This video is DRM-protected and cannot be downloaded."
            )
        }

        // 2. Direct http/https URL on <video> or child <source>
        val directUrl = listOf(payload.rawSrc).plus(payload.sourceUrls)
            .firstOrNull { cand ->
                BrowserSecurityHelper.isSafeHttpUrl(cand) && !VideoSnifferBridge.isIgnoredUrl(cand)
            }
        if (directUrl != null) {
            val existing = candidates.firstOrNull { it.url == directUrl }
            val ext = inferExt(directUrl)
            val cookie = runCatching { CookieManager.getInstance().getCookie(directUrl) }
                .getOrNull()?.takeIf { it.isNotBlank() }
            val resLabel = formatDimensions(payload.width, payload.height)
            val resolved = existing?.copy(
                resolution = existing.resolution ?: resLabel,
                referer = existing.referer ?: effectivePageUrl,
                origin = existing.origin ?: deriveOrigin(effectivePageUrl),
                userAgent = existing.userAgent ?: userAgent,
                cookie = existing.cookie ?: cookie
            ) ?: SniffedVideo(
                id = "lp_${directUrl.hashCode()}",
                url = directUrl,
                title = buildTitle(directUrl, effectiveTitle, payload.shortcode, ext),
                extension = ext,
                mimeHint = if (ext == "m3u8") "application/x-mpegURL" else "video/mp4",
                source = SniffSource.DOM,
                referer = effectivePageUrl,
                origin = deriveOrigin(effectivePageUrl),
                userAgent = userAgent,
                cookie = cookie,
                resolution = resLabel,
                isAudioOnly = false
            )
            Log.d(TAG, "Resolved direct HTTP video src: ${resolved.url.take(120)}")
            return LongPressResolution.Resolved(resolved, matchReason = "direct_src")
        }

        // 3. blob: or empty src — match against intercepted sniffer/extracted candidates
        val shortcode = payload.shortcode.lowercase(Locale.US)
        val postUrlLower = payload.postUrl.lowercase(Locale.US).substringBefore('?').trimEnd('/')
        val posterToken = extractPosterMediaToken(payload.posterUrl)

        var bestMatch: SniffedVideo? = null
        var bestScore = 0
        var bestReason = ""

        candidates.forEachIndexed { idx, cand ->
            var score = 0
            val urlLower = cand.url.lowercase(Locale.US)
            val refLower = cand.referer.orEmpty().lowercase(Locale.US)
            val titleLower = cand.title.lowercase(Locale.US)
            val reasons = mutableListOf<String>()

            if (postUrlLower.isNotBlank() &&
                (urlLower.substringBefore('?').trimEnd('/') == postUrlLower ||
                    refLower.substringBefore('?').trimEnd('/') == postUrlLower)
            ) {
                score += 100
                reasons.add("postUrl")
            }
            if (shortcode.isNotBlank() &&
                (urlLower.contains(shortcode) || refLower.contains(shortcode) || titleLower.contains(shortcode))
            ) {
                score += 80
                reasons.add("shortcode")
            }
            if (posterToken != null && urlLower.contains(posterToken)) {
                score += 65
                reasons.add("posterToken")
            }
            if (cand.source == SniffSource.EXTRACTED && !cand.isAudioOnly) {
                if (cand.streamKindLabel == "Audio + Video") score += 20
                else score += 5
            }
            if (score > 0 && idx < 4) {
                // Gentle recency tie-breaker when multiple formats match the same post
                score += (4 - idx)
            }

            if (score > bestScore) {
                bestScore = score
                bestMatch = cand
                bestReason = reasons.joinToString("+").ifBlank { "candidate" }
            }
        }

        if (bestMatch != null && bestScore >= 65) {
            Log.d(TAG, "Matched blob video to candidate ($bestReason, score=$bestScore): ${bestMatch.url.take(120)}")
            return LongPressResolution.Resolved(bestMatch, matchReason = bestReason)
        }

        // 4. If we have an extractable post/reel URL (e.g. Instagram /reel/..., /p/..., YouTube),
        // auto-run existing Extract Page logic for THAT specific post URL so we don't guess!
        val targetExtractUrl = payload.postUrl.takeIf { VideoSnifferBridge.isExtractablePageUrl(it) }
            ?: effectivePageUrl?.takeIf { VideoSnifferBridge.isExtractablePageUrl(it) }
        if (targetExtractUrl != null) {
            Log.d(TAG, "No exact blob match (bestScore=$bestScore); requesting extraction for $targetExtractUrl")
            return LongPressResolution.NeedsExtraction(targetExtractUrl, payload)
        }

        // 5. Non-extractable page with an unambiguous single stream candidate
        val videoCandidates = candidates.filter { !it.isAudioOnly }
        if (videoCandidates.size == 1) {
            Log.d(TAG, "Using single unambiguous video candidate: ${videoCandidates.first().url.take(120)}")
            return LongPressResolution.Resolved(videoCandidates.first(), matchReason = "single_candidate")
        }

        Log.w(
            TAG,
            "Could not resolve video: srcType=${payload.srcType}, rawSrc=${payload.rawSrc.take(120)}, " +
                "postUrl=${payload.postUrl}, candidateCount=${candidates.size}, bestScore=$bestScore"
        )
        return LongPressResolution.Unresolved(
            message = "Could not resolve direct stream for this video — try Extract Page",
            payload = payload
        )
    }

    fun pickBestFormat(formats: List<SniffedVideo>): SniffedVideo? {
        if (formats.isEmpty()) return null
        return formats.sortedWith(
            compareByDescending<SniffedVideo> { !it.isAudioOnly }
                .thenByDescending { it.streamKindLabel == "Audio + Video" }
                .thenByDescending { it.extension.equals("mp4", ignoreCase = true) }
                .thenByDescending { parseHeightScore(it.resolution) }
                .thenByDescending { it.fileSizeBytes }
        ).firstOrNull()
    }

    fun buildPromptSubtitle(video: SniffedVideo): String {
        val parts = buildList {
            video.resolution?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (video.fileSizeBytes > 0L) {
                add(BrowserSecurityHelper.formatByteSize(video.fileSizeBytes))
            }
            video.streamKindLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                ?: add(video.badgeLabel)
        }
        return parts.joinToString(" · ")
    }

    private fun parseHeightScore(res: String?): Int {
        if (res.isNullOrBlank()) return 0
        val match = Regex("(\\d{3,4})p").find(res.lowercase(Locale.US))
        return match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private fun extractPosterMediaToken(posterUrl: String): String? {
        if (posterUrl.isBlank()) return null
        val uri = runCatching { Uri.parse(posterUrl) }.getOrNull() ?: return null
        val lastSeg = uri.lastPathSegment?.substringBefore('.')?.lowercase(Locale.US).orEmpty()
        // Instagram CDN filenames look like 462819201_1234567890_n.jpg — pick long numeric token
        val numericToken = Regex("\\d{8,}").findAll(lastSeg)
            .maxByOrNull { it.value.length }?.value
        return numericToken ?: lastSeg.takeIf { it.length >= 10 }
    }

    private fun formatDimensions(w: Int, h: Int): String? {
        return if (w > 0 && h > 0) "${w}×${h}" else null
    }

    private fun inferExt(url: String): String {
        val lower = url.lowercase(Locale.US).substringBefore('?')
        return if (lower.endsWith(".m3u8") || lower.contains(".m3u8")) "m3u8" else "mp4"
    }

    private fun buildTitle(url: String, pageTitle: String, shortcode: String, ext: String): String {
        return when {
            shortcode.isNotBlank() -> "Video_$shortcode.$ext"
            pageTitle.isNotBlank() -> "${pageTitle.take(36).trim()}.$ext"
            else -> "${BrowserSecurityHelper.extractDomain(url).ifBlank { "video" }}.$ext"
        }
    }

    private fun deriveOrigin(pageUrl: String?): String? {
        if (!BrowserSecurityHelper.isSafeHttpUrl(pageUrl)) return null
        val uri = runCatching { Uri.parse(pageUrl) }.getOrNull() ?: return null
        val scheme = uri.scheme ?: return null
        val host = uri.host ?: return null
        val port = if (uri.port > 0 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
        return "$scheme://$host$port"
    }
}
