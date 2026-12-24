# Gala Player — Handoff Summary for Gemini Studio

Gemini: you are connected to this repo. Read the files referenced below before changing anything. Work only within the scope described here. **Do not break existing features** (list at the bottom).

## Branch state

- Branch `arena/dfa0112f-gala-player` (based on `main` @ `d9e9591`). Changes are in the working tree — run `git status` / `git diff` to see them.

## What changed in this branch

### New files

1. **`app/src/main/java/com/example/browser/YoutubeDlInitializer.kt`**
   Process-wide suspend-`Mutex` guard around `YoutubeDL.getInstance().init(context)`. Memoized `initialized` flag, returns `Result<Unit>`. Shared by playback extraction and downloads so the native runtime is unpacked exactly once.

2. **`app/src/main/java/com/example/data/youtube/YoutubeDlStreamExtractor.kt`** — the **primary** stream engine.
   - yt-dlp via bundled youtubedl-android 0.18.1, `YoutubeDL.getInstance().getInfo(request)`.
   - `--extractor-args "youtube:player_client=web_signed,tv_signed,android,android_vr,tv"` → poToken-free **pre-signed** URLs (fixes `LOGIN_REQUIRED` without any poToken/sign-in).
   - Maps `VideoFormat`s into `NewPipeYouTubeClient.PlayableStreamCandidate` (`AudioOnly` / `AdaptiveMerged` = video-only paired with best audio / `MuxedVideo`).
   - 15s timeout, `Mutex`-serialized (one subprocess at a time), 5-minute per-video failure memory (`recentlyFailed`) so retries fall back fast.

3. **`app/src/main/java/com/example/data/youtube/GalaWebViewPool.kt`**
   One long-lived off-screen WebView on `HandlerThread("GalaWebViewPool")`, reused by all background token work. `onRenderProcessGone` → return `true` + rebuild on the pool thread. APIs: `loadUrl`, `evaluateJs` (suspend), `clear`, `release`. This replaces per-call WebView create/destroy churn — the cause of `aw_browser_terminator.cc(154)` renderer crashes (code -1) on low-memory/cloud emulators.

### Modified files

4. **`app/src/main/java/com/example/data/youtube/YouTubeMusicRepository.kt`**
   - `extractPlayableStreams(track, forceRefresh, preferYtDlp)` engine chain: **yt-dlp → NewPipe** (default). `extractAudioStreamUrls` (30s previews) passes `preferYtDlp = false` (NewPipe first for snappiness).
   - Shared `cacheExtracted()` → 10-min TTL LRU (cap 60) `playableMediaCache` + `previewUrlCache`.
   - `isLoginRequired` is ORed across engine errors so the WebView hybrid fallback still triggers when both engines fail.
   - Added `init(context)` storing `appContext`; `::appContext.isInitialized` guarded.

5. **`app/src/main/java/com/example/data/youtube/WebClientPoTokenProvider.kt`**
   Rewritten non-blocking: `getWebClientPoToken` returns a **real cached token or null immediately** (never an empty token), warms in background via `GalaWebViewPool`, single-flight (`AtomicBoolean` + `Mutex`). JS reads `ytcfg VISITOR_DATA` + `streamingData.playerPoToken`.

6. **`app/src/main/java/com/example/data/youtube/NewPipeDownloader.kt`** — UA corrected from Firefox 140 to **desktop Chrome 131** (NewPipe WEB client expects a desktop-Chrome fingerprint; mobile/Firefox UA contributes to bot checks).

7. **`app/src/main/java/com/example/browser/YoutubeDlDownloadManager.kt`** — init now delegates to `YoutubeDlInitializer` (local mutex removed).

8. **`app/src/main/java/com/example/GalaApplication.kt`** — `YouTubeMusicRepository.init(this)` + `GalaWebViewPool.init(this)` in `onCreate`.

## Root-cause notes (why this design)

- `LOGIN_REQUIRED`: NewPipeExtractor v0.27.1's WEB InnerTube client needs a genuine BotGuard poToken. The old provider read `window.ytcfg.get('PO_TOKEN')`, which is never populated → empty poToken sent → rejection **before cookies mattered**. That's why sign-in + SAPISIDHASH never helped. yt-dlp's `android`/`tv`/signed clients return pre-signed URLs, so ExoPlayer plays natively → Equalizer/BassBoost + `PcmVisualizerProcessor` all work (WebView audio never could).
- WebView crashes: 4 concurrent WebViews (Browser, sign-in, poToken provider, hybrid player) + create/destroy churn on a memory-starved cloud emulator. Pool + reuse + render-process containment fixes it.

## Invariants — do not violate

- **Features that must keep working:** local library, 60fps visualizers, EQ/BassBoost/Virtualizer, `PcmVisualizerProcessor` (zero `RECORD_AUDIO`), downloads, in-app browser, YouTube sign-in dialog, LRCLIB synced lyrics, playlists/favorites, sleep timer, BPM/mood analysis, OTA manager.
- On-device only: no backend, no Drive, no new permissions or heavy dependencies.
- **Never pass `-f` to yt-dlp `getInfo` requests** — `getInfo` adds `--dump-json` itself and `-f` collapses `formats` to one entry. Never pass `--dump-json` either.
- Never feed NewPipe an empty poToken (worse than none).
- Don't block playback/extraction coroutines on WebView work; everything WebView goes through `GalaWebViewPool` off the main thread.
- googlevideo CDN URLs expire (~6h) — don't cache stream URLs beyond the TTLs already in place.

## Suggested next tasks (in priority order)

1. **Resilience:** yt-dlp circuit breaker (3 consecutive timeouts → prefer NewPipe for 10 min); pre-warm `YoutubeDlInitializer` on first app idle.
2. **Latency:** per-videoId in-flight dedup of extractions; prefetch the top search result; instant muted redirect from cached preview URLs.
3. **WebView audit:** route any remaining background WebView use through `GalaWebViewPool`; after 3 renderer deaths, permanently disable `HybridYouTubeWebPlayer` for the session.
4. **Hybrid player:** autoplay user-gesture gate, one retry on IFrame error 150 before switching to `m.youtube.com`, debounce JS bridge progress to ≤4/sec, create it only when both native engines failed.
5. **Cache correctness:** auto-invalidate `playableMediaCache` entries older than 4h; on ExoPlayer error 2003/403 mid-playback, re-extract once with `forceRefresh = true` before surfacing an error.
6. **Error UX:** friendly states ("Bot check — trying another engine…", "Sign-in may help", "Can't embed — web fallback"), never raw stack traces.
