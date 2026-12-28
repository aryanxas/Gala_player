# Gemini Studio Improvement Prompt — Gala Player v1.1

Copy everything below the line into Gemini Studio (AI Studio) as your prompt.

---

You are a senior Android media-app engineer. Improve **Gala Player** (`com.asofficial.galaplayer`, v1.1) — a Kotlin + Jetpack Compose + Material 3 music player with Media3/ExoPlayer playback, a keyless YouTube music mode, an in-app browser, and a downloader. Work on the current branch, change only what is listed, and **do not break any existing feature**.

## Current architecture (context)

- **Build:** minSdk 24, target/compileSdk 37, Java 17, core library desugaring. No backend, no cloud sync — everything on-device.
- **Playback:** Media3 ExoPlayer with a foreground `GalaPlaybackService`, a custom `PcmVisualizerProcessor` attached to `DefaultAudioSink` (zero-permission visualizer data), and `AudioEffectsController` (Equalizer / BassBoost / Virtualizer). 60fps multi-visualizer studio (7 styles) driven by that PCM signal.
- **YouTube extraction (hybrid engines, in order):**
  1. `YoutubeDlStreamExtractor` — yt-dlp via the already-bundled youtubedl-android 0.18.1, `--extractor-args "youtube:player_client=web_signed,tv_signed,android,android_vr,tv"` (poToken-free signed clients) → maps `VideoFormat`s into `PlayableStreamCandidate.AudioOnly / AdaptiveMerged / MuxedVideo` for native ExoPlayer (full EQ + PCM visualizer).
  2. `NewPipeYouTubeClient` — NewPipeExtractor v0.27.1 WEB client with a hardened `NewPipeOkHttpDownloader` (desktop-Chrome UA, cookies, SAPISIDHASH, visitor id).
  3. `HybridYouTubeWebPlayer` — last-resort WebView (IFrame API → `m.youtube.com/watch` on error 101/150/152/153).
  - `YouTubeMusicRepository.extractPlayableStreams(track, forceRefresh, preferYtDlp)` orchestrates the engine chain, caches results per videoId (10-minute TTL, LRU cap 60), marks yt-dlp failures per-video for 5 minutes so retries skip straight to NewPipe, and ORs `isLoginRequired` across engine errors so the WebView fallback still triggers.
  - Search + related tracks stay on NewPipeExtractor (fast, keyless, no subprocess); 30-second in-row previews use `preferYtDlp = false` for snappiness.
- **WebView isolation:** `GalaWebViewPool` — one long-lived off-screen WebView on a dedicated `HandlerThread`, reused for background token work; `onRenderProcessGone` returns `true` and rebuilds it. `WebClientPoTokenProvider` never blocks the extraction hot path (returns cached token or null, warms in background via the pool) and only ever supplies a **real non-empty** poToken (empty poToken is worse than none). `YoutubeDlInitializer` is a process-wide suspend `Mutex` guard so the native runtime is extracted exactly once (shared by playback extraction + `YoutubeDlDownloadManager`).

## What must NOT change (hard constraints)

- Local library (MediaStore + SAF import), 60fps visualizers, EQ/BassBoost/Virtualizer, `PcmVisualizerProcessor` (zero `RECORD_AUDIO`), downloads, in-app browser, YouTube sign-in dialog, LRCLIB synced lyrics, playlists/favorites, sleep timer, BPM/mood analysis, OTA update manager.
- No Google Drive, no backend server, no new permissions.
- No new heavy dependencies — use what's bundled (NewPipeExtractor 0.27.1, youtubedl-android 0.18.1, Media3, OkHttp, Room, DataStore, Retrofit/Moshi, Coil).

## Tasks for you

1. **Extraction pipeline hardening.** Review `YoutubeDlStreamExtractor` + `YouTubeMusicRepository`: add exponential backoff on repeated engine failures, a process-wide "yt-dlp unhealthy" circuit breaker (e.g., 3 consecutive timeouts → prefer NewPipe for 10 minutes), and pre-warm `YoutubeDlInitializer` on first app idle instead of first play. Keep extraction off the main thread and serialized.
2. **Search-to-play latency.** Add a per-videoId in-flight dedup (single extraction request shared by all callers), kick off extraction for the top search result while the user is still browsing the list, and reduce the perceived "Extracting stream…" delay with an instant muted-redirect from cached preview URLs when available.
3. **WebView stability.** Audit every remaining WebView creation site (`BrowserScreen`, `YouTubeSignInDialog`, `HybridYouTubeWebPlayer`): route any *background* use through `GalaWebViewPool`, add `onRenderProcessGone` containment everywhere, and make `HybridYouTubeWebPlayer` tear down cleanly after 3 consecutive renderer deaths (hand playback back to native engines).
4. **Hybrid player polish.** For `HybridYouTubeWebPlayer`: keep IFrame-autoplay reliable (user-gesture gate, `playsinline=1`, retry once on error 150 before switching to `m.youtube.com`), debounce JS bridge progress events to ≤4/sec, and keep the minimized `1.dp` WebView alive without audio dropouts; never create it unless both native engines failed.
5. **Cache correctness.** CDN URLs expire (~6h): store extraction timestamps and auto-invalidate `playableMediaCache` entries older than 4 hours; on ExoPlayer error code 2003/403 mid-playback, transparently re-extract once with `forceRefresh = true` before surfacing an error.
6. **Error UX.** Map engine errors to friendly states: "Bot check — retrying with a different engine…", "Sign-in may help for this track", "This video can't be embedded — playing web fallback". Never show raw stack traces.

## Deliverables

- Minimal, surgical diffs per task with brief explanations.
- Unit-testable pure logic (cache eviction, backoff, error mapping) where practical.
- A short "what changed & why" summary at the end, plus any risks you spotted but didn't touch.

Do not refactor unrelated code, do not rename public APIs, do not touch the visualizer/EQ pipeline, and do not introduce network calls to anything other than YouTube/LRCLIB endpoints the app already uses.
