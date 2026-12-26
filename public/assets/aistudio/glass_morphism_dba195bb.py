[PART 1 OF 5 — Store this specification and wait for Parts 2–5 before modifying any files. Reply only: "Part 1/5 received."]

# MASTER ENGINEERING & UI SPECIFICATION: GALA PLAYER (`com.asofficial.galaplayer`)
## Full Build & Low-Opacity "Crystal Glass" Glassmorphism UI Prompt for Google AI Studio

### 0. Mission, Hard Overrides & Non-Negotiable Ground Rules
You are building, refining, and unifying the **actual interactive mobile music & media application `Gala Player` (Android package: `com.asofficial.galaplayer`)** — NOT a video, NOT a promotional landing page, NOT a static screenshot mockup.

**HARD OVERRIDE — NO `yt-dlp` / NO YOUTUBE EXTRACTOR:**
- There is **NO `yt-dlp`** in Gala Player. Gala Player uses **SoundCloud** for online music discovery/streaming (strictly matching whatever SoundCloud implementation already exists in the current repository).
- Do **NOT** install, import, scaffold, reference, or re-add `io.github.junkfood02.youtubedl-android`, `yt-dlp`, `ffmpeg`, `aria2c`, `yt-dlp-ejs`, Deno/QuickJS/Node JS-runtime hooks, `android:extractNativeLibs="true"`, `Settings > yt-dlp Engine`, `Update yt-dlp`, or any YouTube extraction / `"Search More on YouTube"` buttons or services.

**Primary Visual Identity:**
A razor-sharp, sleek, ultra-clean, **low-opacity translucent "Crystal Glass" Glassmorphism UI** where the user's custom wallpaper and ambient colors breathe naturally through frosted floating layers, crisp `1px` specular light rims, subtle inner top-edge highlights, disciplined blur budgets, and electric cyan accents (`#00E5FF` / `#22D3EE`)—while keeping track titles, BPM metadata, mood chips, SoundCloud artwork/waveforms, icons, and dense lists crisp and immediately readable over **both dark and bright/busy wallpapers**.

**Codebase Respect & Stack Detection Rules:**
1. First inspect the entire repository to detect the active stack and exact existing features/tabs:
   - **If Android Native / Kotlin + Jetpack Compose:** Implement design tokens via `CompositionLocalProvider` + immutable `GlassThemeTokens`, native blur via `RenderEffect` / Haze (with automatic tint fallback on API < 31), `Media3 / ExoPlayer`, `Room` or `DataStore`, and `OnBackPressedDispatcher` / `BackHandler`.
   - **If WebView / React / TypeScript / Tailwind / CSS (wrapped as Android APK or PWA preview):** Implement design tokens via root CSS custom properties (`:root` / `[data-glass-preset]`), `backdrop-filter` + `-webkit-backdrop-filter` with `@supports` fallbacks, IndexedDB / `localStorage`, single-loop Canvas/SVG visualizer, and clean bridge hooks for Android native WebView features (`CookieManager`, `MediaStore`, PiP, haptics). Provide graceful web-sandbox diagnostics ONLY where native Android APIs cannot physically execute in browser preview, without breaking real Android builds.
2. **Existing Codebase Safety:** Preserve all working features, API integrations, and navigation tabs currently present in the repository—**especially the existing SoundCloud integration**. **Do NOT re-add deleted/removed features, screens, tabs, or modules** if they are missing from the current codebase; skip any missing piece cleanly and list what you skipped in your report. Never delete working logic, replace real networking with fake placeholder songs, invent hardcoded private API secrets, or swallow real exceptions behind vague generic error messages.
3. **No Truncation / Phased Integrity:** Write complete, compilable, production-grade code—no `// ... rest of implementation` stubs. If the full workspace upgrade exceeds one turn, execute cleanly across Phases 1–7 (Section 8), verify each phase compiles without errors, report concisely what was completed and skipped, and pause for `"Next"`.

---

## 1. DESIGN SYSTEM: "CRYSTAL GLASS" LOW-OPACITY GLASSMORPHISM

### 1.1 The 6-Layer Z-Depth Compositing Model
Every screen must follow this vertical stacking hierarchy so glass surfaces look genuinely optical and physical—never flat, muddy, or washed out:

- **Z0 — Ambient Background Plane:**
  - Full-bleed edge-to-edge user-selected custom wallpaper (photo/abstract/neon/monochrome) OR optional heavily blurred dynamic album-art backdrop extracted from the currently playing local or SoundCloud track.
  - Smooth crossfade (`450ms ease-out`) when wallpaper or dynamic artwork changes.
- **Z1 — Optical Scrim / Dimmer Plane:**
  - Configurable dark overlay above the wallpaper (`0%` to `45%`, default `15%`).
  - Subtle edge vignette (`linear-gradient(180deg, rgba(0,0,0,0.28) 0%, rgba(0,0,0,0.06) 24%, rgba(0,0,0,0.08) 76%, rgba(0,0,0,0.34) 100%)`) so status-bar glyphs and bottom navigation labels stay legible even over bright wallpaper corners.
  - Optional **Anti-Banding Micro-Grain Overlay** (seamless monochrome noise tile at `1.5%–2.5%` opacity) to soften 8-bit dark gradient banding on OLED screens.
- **Z2 — Scrolling Content Plane (Performance-First):**
  - Song lists (`Song mixes`), `Speed dial` 3×2 tiles, horizontal carousels (`Listen again`, `Mixed for you`, `Forgotten favorites`, `Because you like...`), Library rows, Playlist cards, and SoundCloud result lists.
  - **CRITICAL GPU RULE:** Do **NOT** attach real-time `backdrop-filter: blur(...)` or live `RenderEffect` blur independently onto every individual scrolling row. Keep rows ultra-light translucent tint + subtle hairline divider or bevel edge so scrolling stays smooth at 60–120fps even on mid-range/older Android phones. Reserve live backdrop blur for floating chrome (Z3) and elevated sheets/modals (Z4).
- **Z3 — Floating Glass Chrome Plane (Signature Blur Layer):**
  - Top floating **`Gala Player`** Header Pill, compact Search Pill, sticky horizontal Mood + Learned Genre Chip Bar, Floating **Mini-Player Dock**, and Floating **Bottom Navigation Bar** (exact tabs present in repo, e.g., `Home`, `Library`, `Playlists`, `EQ`, `SoundCloud`, plus `Browser` only if present).
  - Real translucent blur + saturation lift (`saturate(135%–145%)`) so colors passing underneath stay rich and vibrant like crystal rather than turning flat gray.
- **Z4 — Elevated Frosted Sheets, Menus & Popovers:**
  - Track 3-dot context menu, `Up Next` queue drawer, SoundCloud track/playlist detail sheet, Edit Genre/Mood modal, Playlist creation modal, and (only if present in repo) `Detected Media` sheet, Inline Preview modal, and Long-Press download mini-sheet.
  - Higher legibility tint (`32%–45%` opacity) and stronger blur (`18px–24px`) so dense track specs, switches, sliders, and metadata read effortlessly without wallpaper interference.
- **Z5 — Full-Screen Overlays & Critical Prompts:**
  - Expanded Full Now Playing sheet, OLED pure-black (`#000000`) Live Beat Visualizer canvas, Font Preview active banner/toast, Confirmation dialogs (`Reset Taste Data`, `Delete Playlist`), Diagnostics Error Viewer, and fatal/auth alerts.

### 1.2 Exact Low-Opacity Glass Surface Tokens (Single Theme Source)
Drive **every** background, blur radius, rim border, inner highlight, glow, and shadow from one centralized theme token provider. Do not scatter hardcoded opaque hex fills inside individual screen components.

| Surface Role | `Crystal` (Ultra-Clear) | `Balanced Glass` (Default) | `Frosted` (Soft Matte) | `Dark Solid` (Max Contrast) | Blur Radius (Base) | Saturation | Border Rim (Top→Bottom Alpha) |
|---|---|---|---|---|---|---|---|
| **Top `Gala Player` Header Pill** | `rgba(10,12,20,0.12)` | `rgba(12,14,22,0.18)` | `rgba(14,16,24,0.34)` | `rgba(12,14,20,0.78)` | `14px` | `140%` | `0.26 → 0.10` |
| **Search Bar Pill** | `rgba(12,14,22,0.10)` | `rgba(12,14,22,0.14)` | `rgba(14,16,24,0.28)` | `rgba(18,20,28,0.76)` | `12px` | `135%` | `0.22 → 0.08` |
| **Unselected Mood / Genre / Filter Pills** | `rgba(255,255,255,0.06)` | `rgba(255,255,255,0.09)` | `rgba(255,255,255,0.14)` | `rgba(32,36,48,0.78)` | `10px` | `130%` | `0.18 → 0.08` |
| **Selected Mood / Active Pill** | `rgba(0,229,255,0.18)` | `rgba(0,229,255,0.24)` | `rgba(0,229,255,0.30)` | `rgba(0,229,255,0.26)` | `12px` | `145%` | Cyan `0.62 → 0.25` |
| **Song Row / SoundCloud Result Row** | `rgba(10,12,20,0.06)` | `rgba(10,12,20,0.10)` | `rgba(12,14,22,0.20)` | `rgba(18,20,28,0.68)` | `0px` (scroll-safe) | — | `0.10 → 0.04` |
| **Speed Dial 3×2 Tile Frame** | `rgba(10,12,20,0.10)` | `rgba(10,12,20,0.14)` | `rgba(12,14,22,0.24)` | `rgba(18,20,28,0.75)` | `0px` (art fills) | — | `0.20 → 0.08` |
| **Floating Mini-Player Dock** | `rgba(10,12,22,0.16)` | `rgba(12,14,24,0.22)` | `rgba(14,16,28,0.38)` | `rgba(14,16,24,0.86)` | `18px` | `145%` | `0.26 → 0.12` |
| **Bottom Navigation Bar** | `rgba(10,12,20,0.16)` | `rgba(12,14,22,0.22)` | `rgba(14,16,24,0.38)` | `rgba(12,14,20,0.88)` | `18px` | `145%` | `0.24 → 0.10` |
| **Bottom Sheets / Modals / Settings Cards** | `rgba(12,14,22,0.30)` | `rgba(14,16,26,0.38)` | `rgba(16,18,28,0.52)` | `rgba(16,18,24,0.92)` | `22px` | `145%` | `0.24 → 0.10` |
| **Floating Dialogs / Context Menus** | `rgba(12,14,22,0.38)` | `rgba(14,16,26,0.45)` | `rgba(16,18,28,0.60)` | `rgba(16,18,24,0.95)` | `24px` | `150%` | `0.28 → 0.12` |

### 1.3 Specular Rim Lighting, Elevation & Legibility Safeguards
Low-opacity glass vanishes or looks flat if you only reduce alpha. Apply all five optical-glass cues:
1. **Directional `1px` Hairline Bevel Border:** Render top/left slightly brighter (`rgba(255,255,255,0.24)`) and bottom/right softer (`rgba(255,255,255,0.08)`), simulating crisp overhead light hitting chamfered glass.
2. **Inner Top-Edge Sheen:** `inset 0 1px 0 rgba(255,255,255,0.18)` plus a subtle diagonal sheen gradient (`linear-gradient(135deg, rgba(255,255,255,0.09) 0%, rgba(255,255,255,0.0) 42%)`).
3. **Soft Ambient Shadow:** Floating docks, header pills, and sheets get `0 8px 28px rgba(0,0,0,0.32), 0 1px 2px rgba(0,0,0,0.24)` so they float optically above scrolling content without muddy dark halos.
4. **Anti-Washout Typography Contrast:**
   - Primary text: `#F8FAFC` with subtle dark halo (`text-shadow: 0 1px 6px rgba(0,0,0,0.48)`).
   - Secondary metadata (`Artist · 133 BPM · 1:45` or SoundCloud `Artist · Plays · 3:12`): `rgba(241,245,249,0.78)` with `text-shadow: 0 1px 5px rgba(0,0,0,0.52)` (avoid dim gray `#64748B` over translucent glass).
   - Muted micro-hints / timestamps: `rgba(226,232,240,0.68)` with soft dark halo.
5. **Active Glow Instead of Heavy Solid Blocks:** Highlight the active Bottom Nav icon (`Home`, `SoundCloud`, etc.), currently playing `Speed dial` tile, active waveform scrubber, and selected equalizer rails using a crisp cyan hairline rim (`rgba(0,229,255,0.65)`) + soft diffused halo (`0 0 16px rgba(0,229,255,0.28)`), NOT thick opaque fills covering the wallpaper.

### 1.4 Color Palette & Semantic Accents
- **Primary Accent (Default):** Electric Cyan `#00E5FF` | Hover/Pressed `#67E8F9` | Soft Fill `rgba(0,229,255,0.18)` | Halo `rgba(0,229,255,0.28)`.
- **Optional Dynamic Album-Art Accent:** When enabled in Settings, smoothly extract a vibrant dominant hue from the active track's artwork and softly tint ambient halos/scrims (while keeping interactive controls clearly legible, with toggle `Always Cyan` vs `Dynamic Cover Tint`).
- **SoundCloud Source Micro-Badge:** Subtle warm amber/orange glass dot or compact outline badge (`#FF5500` tinted low-opacity glass `rgba(255,85,0,0.16)`, rim `rgba(255,85,0,0.42)`, text `#FDBA74`) strictly for tiny source indicators (`SC`) so SoundCloud streams stay instantly distinguishable from local files without clashing with the cool cyan glass palette.
- **Visualizer Signature Palette:**
  - Sharingan Crimson Core `#FF1A1A` → Deep Rim `#990000` | Limbal Border `#080808` | Sclera `#F5F5FA`.
  - Rinnegan Core `#F0E4FF` → Pale Lavender `#C69BFF` | Concentric Rings `#1A1024` | Outer Violet Bloom `#B44CFF`.
  - Pure OLED Canvas `#000000`.
- **Semantic Status Badges (Low-opacity tinted glass pill + bright rim + crisp label):**
  - `Local`: `#22D3EE` (tint `0.16`, text `#A5F3FC`, border `0.40`).
  - `SoundCloud` (`SC`): `#FF5500` (tint `0.16`, text `#FDBA74`, border `0.42`).
  - `Cached / Offline`: `#10B981` (tint `0.18`, text `#6EE7B7`, border `0.40`).
  - `Offline Mode Active`: `#FBBF24` (tint `0.18`, text `#FDE68A`, border `0.42`).
  - `Playing Now`: `#00E5FF` (tint `0.22`, text `#A5F3FC`, border `0.55`).
  - `Video + Audio` / `Video only` / `Audio only` / `Protected (DRM)` (used only if Browser module exists): `#10B981` / `#F59E0B` / `#8B5CF6` / `#EF4444`.

### 1.5 Graceful Blur Engine & Hardware Tier Fallbacks
- **WebView / CSS Token Blueprint (single root stylesheet):**
```css
:root {
  /* Dynamic user-controlled sliders (persisted locally) */
  --ui-scale: 0.96;                    /* 0.85 | 0.92 | 1.00 | 1.10 */
  --glass-surface-alpha: 0.18;         /* 0.04 to 0.65 */
  --glass-sheet-alpha: 0.38;           /* Auto-floored for dense sheets */
  --glass-blur-px: 16px;               /* 0px to 24px */
  --glass-saturate: 140%;
  --glass-rim-alpha: 0.22;             /* 0 to 0.40 (scaled by Rim slider) */
  --wallpaper-dim-alpha: 0.15;         /* 0.00 to 0.45 */
  --accent-primary: #00E5FF;
  --accent-glow: rgba(0, 229, 255, 0.28);
  --sc-tint: rgba(255, 85, 0, 0.16);
  --sc-border: rgba(255, 85, 0, 0.42);
  --sc-text: #FDBA74;
  --app-font-family: system-ui, -apple-system, Roboto, sans-serif;
  --font-optical-scale: 1;
  --font-optical-tracking: 0em;

  /* Derived surface tokens */
  --glass-bg-header: rgba(12, 14, 22, var(--glass-surface-alpha));
  --glass-bg-pill: rgba(255, 255, 255, calc(var(--glass-surface-alpha) * 0.50));
  --glass-bg-pill-active: rgba(0, 229, 255, calc(0.14 + var(--glass-surface-alpha) * 0.55));
  --glass-bg-dock: rgba(12, 14, 24, calc(var(--glass-surface-alpha) + 0.04));
  --glass-bg-card: rgba(10, 12, 20, calc(var(--glass-surface-alpha) * 0.58));
  --glass-bg-sheet: rgba(14, 16, 26, clamp(0.28, calc(var(--glass-surface-alpha) + 0.20), 0.94));
  --glass-bg-modal: rgba(14, 16, 26, clamp(0.36, calc(var(--glass-surface-alpha) + 0.27), 0.96));

  /* Borders & lighting */
  --glass-border-top: rgba(255, 255, 255, var(--glass-rim-alpha));
  --glass-border-bottom: rgba(255, 255, 255, calc(var(--glass-rim-alpha) * 0.36));
  --glass-sheen: linear-gradient(135deg, rgba(255,255,255,0.10) 0%, rgba(255,255,255,0.0) 44%);
  --glass-shadow-float: 0 8px 28px rgba(0, 0, 0, 0.32), 0 1px 2px rgba(0, 0, 0, 0.24);
  --text-primary: #F8FAFC;
  --text-secondary: rgba(241, 245, 249, 0.78);
  --text-muted: rgba(226, 232, 240, 0.68);
  --text-shadow-glass: 0 1px 6px rgba(0, 0, 0, 0.48);
}

.glass-chrome {
  background: var(--glass-sheen), var(--glass-bg-dock);
  backdrop-filter: blur(var(--glass-blur-px)) saturate(var(--glass-saturate));
  -webkit-backdrop-filter: blur(var(--glass-blur-px)) saturate(var(--glass-saturate));
  border: 1px solid var(--glass-border-bottom);
  border-top-color: var(--glass-border-top);
  border-left-color: var(--glass-border-top);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, calc(var(--glass-rim-alpha) * 0.8)), var(--glass-shadow-float);
}

.glass-row {
  background: var(--glass-bg-card);
  border: 1px solid rgba(255, 255, 255, calc(var(--glass-rim-alpha) * 0.38));
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, calc(var(--glass-rim-alpha) * 0.22));
}

@supports not ((backdrop-filter: blur(1px)) or (-webkit-backdrop-filter: blur(1px))) {
  .glass-chrome {
    background: rgba(14, 16, 26, calc(var(--glass-surface-alpha) + 0.12));
  }
}
[data-reduce-blur="true"] .glass-chrome {
  backdrop-filter: none !important;
  -webkit-backdrop-filter: none !important;
  background: rgba(14, 16, 26, calc(var(--glass-surface-alpha) + 0.10));
}
```
- **Native Android (Jetpack Compose) Token Blueprint:**
```kotlin
enum class GlassPreset(
    val label: String,
    val surfaceAlpha: Float,
    val sheetAlpha: Float,
    val blurDp: Float,
    val rimAlpha: Float
) {
    CRYSTAL("Crystal", 0.10f, 0.30f, 14f, 0.24f),
    BALANCED("Balanced Glass", 0.18f, 0.38f, 16f, 0.22f),
    FROSTED("Frosted", 0.34f, 0.52f, 20f, 0.20f),
    DARK_SOLID("Dark Solid", 0.78f, 0.92f, 0f, 0.14f)
}

@Immutable
data class GlassConfig(
    val preset: GlassPreset = GlassPreset.BALANCED,
    val surfaceAlpha: Float = 0.18f,       // 0.04f..0.65f
    val blurRadiusDp: Float = 16f,         // 0f..24f
    val wallpaperDimAlpha: Float = 0.15f,  // 0f..0.45f
    val rimIntensity: Float = 1.0f,        // 0f..1f
    val antiBandingGrain: Boolean = true,
    val dynamicCoverAccent: Boolean = false,
    val autoReduceBlurOnLowApiOrBattery: Boolean = true,
    val wallpaperUri: String? = null
)
```
  - On **Android 12+ (API 31+)**, use real hardware backdrop blur (`RenderEffect` / Haze backdrop) on Z3 floating chrome and Z4 sheets.
  - On **Android < 12 (API < 31)** or when Power Saver is enabled (with `autoReduceBlurOnLowApiOrBattery == true`), skip live blur passes and automatically lift fill alpha by `+0.08f` to `+0.10f` while keeping the crisp top-left bevel border + inner sheen so scrolling stays smooth at 60fps.

### 1.6 Live Glassmorphism Studio (`Settings > Appearance > Glassmorphism`)
All controls update the entire app **live without restarting** and persist immediately:
1. **Pinned Live Mini Preview Card** over the active wallpaper: sample `Gala Player` header pill, unselected `Calm` pill, active `Focused` cyan-rimmed pill, compact track row (`Vazio Funk` / `Prey, SXID · 133 BPM · 1:45`), and compact `SC` badge.
2. **4 Quick Presets:** `Crystal` (~10%), `Balanced Glass` (default ~18%), `Frosted` (~34%), `Dark Solid` (~75%).
3. **Surface Opacity Slider:** `4%` → `65%` (scales cards/pills/chrome proportionally while keeping a legibility floor on dense modals/sheets).
4. **Blur Strength Slider:** `0px` → `24px`.
5. **Wallpaper Dim / Scrim Slider:** `0%` → `45%`.
6. **Specular Rim Intensity Slider:** `0%` → `100%`.
7. **Toggles & Wallpaper Picker:** `Custom Wallpaper` picker (crop/preview/reset to default dark ambient gradient), `Dynamic Cover Tint`, `Anti-Banding Grain`, `Smart Low-End Blur Fallback`, and one-tap `Reset Glass Defaults`.
[PART 2 OF 5 — Store this specification and wait for Parts 3–5 before modifying any files. Reply only: "Part 2/5 received."]

## 2. RESPONSIVE HIGH-DENSITY SCALING & `UI SCALE` SYSTEM

Ensure Gala Player maintains crisp, high-density proportions across all Android phones—including narrower `dp` widths (`~320–360dp`) or phones with larger system Display Size / Font Size settings where `Speed dial` otherwise gets pushed off-screen.

1. **Clamp System Font / WebView Zoom Inflation:**
   - WebView: set `webView.settings.textZoom = 100` (or clamp `coerceIn(90, 105)`).
   - CSS root: `html { font-size: clamp(13px, 3.6vw, 15.5px); -webkit-text-size-adjust: 100%; text-size-adjust: 100%; }`.
   - Jetpack Compose: wrap root `LocalDensity` to clamp system `fontScale` inside `0.85f..1.12f` (letting users explicitly choose `Large 110%` inside app settings when desired).
2. **Compact-Viewport Breakpoints (`width < 380dp/px` OR `height < 740dp/px`):**
   - Tightly scale vertical paddings (`12dp → 8dp`), section gaps (`16dp → 10dp`), header pill height (`48dp → 40dp`), search bar (`42dp → 36dp`), mood pill height (`32dp → 28dp`), and track row height (`58dp → 48dp`) so **Header + Search + ~5–6 Mood Pills + Song mixes (4-row slice) + full 2-row Speed dial grid + Mini-Player + Bottom Nav** stay balanced above the fold.
3. **Never Prematurely Clip BPM or Duration:**
   - Track row metadata uses a horizontal flex container where **`Artist`** has `min-width: 0; flex: 1 1 auto; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;`, and **`· 133 BPM · 1:45`** (or SoundCloud **`· 12K plays · 3:12`**) has `flex-shrink: 0; white-space: nowrap;`.
4. **Edge-to-Edge Safe Areas:**
   - Respect Android `statusBars`, `displayCutout` (camera punch-holes), `ime` keyboard insets, and gesture navigation pill (`navigationBars`) so floating chrome never hides underneath system bars.
5. **User Control (`Settings > Appearance > UI Density / Scale`):**
   - Persisted, instant-apply presets: **`Compact (85%)`**, **`Balanced (92%)`**, **`Default (100%)`**, **`Large (110%)`**.

---

## 3. CUSTOM FONT SELECTOR + LIVE IN-APP PREVIEW (`Settings > Appearance > Fonts`)

1. **Built-In Font Presets + Custom Import:**
   - **`System Default`** — native Android system font (`system-ui, -apple-system, Roboto, sans-serif` / `FontFamily.Default`). Badge: `System`.
   - **`Agency FB`** — tall, condensed geometric style. Check bundled `agency_fb.ttf` first; if missing, fall back automatically to free Google Font `Barlow Condensed` or `Oswald`. Badge: `Built-in` or `Fallback`.
   - **`Comic Sans`** — playful rounded handwritten style. Check bundled `comic_sans.ttf` / `Comic Sans MS` first; if missing, fall back automatically to `Comic Neue`. Badge: `Built-in` or `Fallback`.
   - **`Nothing Dot`** — Nothing OS dot-matrix style. Check bundled `ndot.ttf` first; if missing, fall back automatically to `Doto` or `DotGothic16`. Badge: `Built-in` or `Fallback`.
   - **`+ Import Custom Font (.ttf / .otf)`** — SAF/file picker, copy & persist binary inside app-internal storage, prompt for display name, allow select, rename, or delete later. Badge: `Imported`.
2. **Safe Global Application & Icon Protection:**
   - Wire through one root theme variable (`--app-font-family`) or Compose `Typography` / `CompositionLocalProvider`.
   - **NEVER override icon font families or SVG glyph elements** so play/pause, SoundCloud, heart, navigation, and settings icons never render as broken boxes (`□`).
   - **Per-Font Optical Tuning Matrix** (prevents wrapping/clipping in tight headers & nav bars):
     - `System Default`: scale `1.00`, letter-spacing `0em`.
     - `Agency FB` / fallback: scale `1.04`, letter-spacing `0.01em`.
     - `Comic Sans` / `Comic Neue`: scale `0.94`, letter-spacing `-0.01em`.
     - `Nothing Dot` / `Doto`: scale `0.91`, letter-spacing `-0.015em` (keeps `SoundCloud` / `Playlists` nav labels and `133 BPM · 1:45` on one clean line).
   - **`Target Scope` Toggle:** `App UI Only` vs `Whole App (Titles + Lists + Player)`.
   - **Offline-First Safety:** Cache loaded fonts locally; if Offline Mode is ON and Google Fonts is unreachable, silently log a warning and fall back cleanly to `System Default` with zero crashes.
3. **Interactive Live Preview Inside Settings:**
   - **Pinned Live Gala Preview Card** showing:
     - Header: `Gala Player` & `Song mixes`
     - Track Row: `Vazio Funk` / `Prey, SXID · 133 BPM · 1:45`
     - Pill + Section + Timestamp: `Calm` pill, `Speed dial`, `02:14`
     - Mini-player sample bar
     - Weight & Contrast strip: Regular · Medium · Bold sample text
   - **Self-Rendered List Items:** Every font name in the selector renders **in its own actual typeface**.
   - Tapping a font updates the Live Preview immediately (no restart). Include **`Apply Font`**, **`Reset to Default`**, and **`Preview on Home Screen`** (jumps to Home with a dismissible frosted glass banner naming the active font).
   - Report the exact folder path (`app/src/main/res/font/` or `public/fonts/` / `assets/fonts/`) for dropping original `agency_fb.ttf`, `comic_sans.ttf`, and `ndot.ttf` binaries.

---

## 4. COMPLETE SCREEN-BY-SCREEN UI & COMPONENT ARCHITECTURE

### 4.1 Global Persistent Shell Layout (Portrait Wireframe)
```text
+-------------------------------------------------------+
|  [ (o) Gala Player        (Sync) (Offline) (Gear) ]   | <- Z3 Floating Glass Pill
|  [ (Q) Search songs, artists, BPM, SoundCloud.. (F) ] | <- Z3 Glass Search Pill
|  [All] [Calm] [Chill] [Focused] [Warm] [Phonk]  -->   | <- Z3 Sticky Glass Chips
+-------------------------------------------------------+
|  Song mixes                      (Based on evening)   |
|                                         [ Play all ]  |
|  [art] Vazio Funk                       (<3)  ( ... ) | <- Z2 Scroll-Safe Rows
|        Prey, SXID · 133 BPM · 1:45                    |
|  [art] ENGRADA - Ultra Slowed    [SC]   (<3)  ( ... ) |
|        Artist · 92 BPM · 2:14                         |
|  [art] Ijazat                           (<3)  ( ... ) |
|        Artist · 114 BPM · 4:10                        |
|  [art] Track 4                          (<3)  ( ... ) |
|        ...                    (swipeable pages • • o) |
|                                                       |
|  Speed dial                                           |
|  +---------------+ +---------------+ +--------------+ |
|  |   Art Tile 1  | |   Art Tile 2  | |  Art Tile 3  | | <- Z2 3x2 Artwork Grid
|  |  Title (scrim)| |  Title        | |  Title       | |    (active: cyan rim)
|  +---------------+ +---------------+ +--------------+ |
|  |   Art Tile 4  | |   Art Tile 5  | |  Art Tile 6  | |
|  +---------------+ +---------------+ +--------------+ |
|  Listen again (horizontal squares)                    |
|  Mixed for you (horizontal 2x2 mosaic collage cards)  |
|  Forgotten favorites (auto-hides if none >=14 days)   |
|  Because you like [Top Artist/Genre]                  |
+-------------------------------------------------------+
|  [art] Vazio Funk · Prey, SXID    (Viz) (|>||) (>|)   | <- Z3 Floating Mini-Player
|  =========----------------------------  cyan progress |    (radius 24dp, blur 18px)
+-------------------------------------------------------+
|  [ (Home)*  (Library)  (Playlists)  (EQ) (SoundCloud) ] <- Z3 Floating Glass Nav
+-------------------------------------------------------+
```
*(Preserve the exact bottom navigation tabs present in the existing repository—never resurrect a removed tab or hide an existing working tab.)*

### 4.2 Screen 1 — Home Feed (Personalized Glass Music Hub)
1. **Top Floating Header Pill:** App emblem + `Gala Player`, live sync micro-indicator (subtle breathing cyan ring during Drive sync, amber dot on error, brief check on complete), `Offline` pill when active, Settings gear icon.
2. **Search Pill + Quick Filter:** Instant client-side fuzzy search across local Title, Artist, Album, Genre, Mood, and BPM range (e.g., `130` or `phonk`), plus a compact quick pill to jump directly to **SoundCloud Search** with the same query when Offline Mode is OFF.
3. **Dynamic Mood + Top Genre Pills:** Keep `All`, `Calm`, `Chill`, `Focused`, `Warm`, `Energetic`, dynamically appending the top `2–3` learned genres (e.g., `Phonk`, `Funk`, `Bollywood`). Horizontal scroll with soft alpha edge fades. Active pill slides smoothly with glowing cyan-tinted glass highlight and re-filters all feed shelves without reloading.
4. **Cold-Start Card (`< 5` completed plays):** Compact single-row glass card `"Pick 2–3 vibes or genres you like"` with tappable chips to seed personalization immediately.
5. **Song mixes (Quick Picks):** Horizontally swipeable paged list of 4 rows per page (tiny page dots), `Play all` frosted pill, subtle context subtitle (`Based on your evening vibe` / `Fresh Phonk picks`), track row with art, title, optional tiny `SC` badge if sourced from SoundCloud, non-clipping `Artist · BPM · Duration`, Like heart, and 3-dot glass sheet (`Play Next`, `Add to Queue`, `Start Radio Mix`, `Add to Playlist`, `Edit Genre / Mood`, `Open on SoundCloud` if SC track, `Share`, `Not Interested / Show Less`).
6. **Speed dial (3×2 Artwork Grid):** 6 highest-affinity active tracks (local + SoundCloud tracks if already integrated in history). Corner micro-badge or long-press quick action for `Start Radio Mix`. Active playing tile gets electric cyan rim + subtle inner glow + tiny animated equalizer bars.
7. **Listen again:** Horizontal compact square artwork carousel of recently completed tracks/albums.
8. **Mixed for you (Auto-Generated Mixes):** Horizontal carousel of 2×2 mosaic collage cover cards (`My Supermix`, 2–4 dynamic `Genre/Vibe Mixes` such as `High-BPM Mix` / `Slowed & Late Night`, and `Discovery Mix`), with floating translucent Play orb and concise genre subtitle.
9. **Forgotten favorites:** Compact horizontal carousel of high lifetime-affinity tracks unplayed for `14+` days (auto-hide cleanly when empty).
10. **Because you like [Top Artist / Genre]:** Local (and previously cached) matches by shared genre, mood, and `±15%` BPM band, plus a compact **`"Search More on SoundCloud"`** glass pill that jumps to the SoundCloud tab pre-filled with that artist/genre query when Offline Mode is OFF.

### 4.3 Screen 2 — Full Now Playing Sheet & `Up Next Radio` Queue
- Triggered by tapping or dragging up the Floating Mini-Player (smooth spring reveal).
- Backdrop: high-res blurred album/SoundCloud track artwork tinting the frosted glass sheet smoothly.
- Centered large rounded square artwork (`aspect-ratio: 1/1`, soft ambient drop shadow) with one-tap toggle pill to flip into a compact inline **Live Beat Visualizer** or expand to Full OLED Visualizer.
- Track title, Artist, subtle interactive glass micro-badges (`Local` or `SC`, `133 BPM` when known, `Phonk`, `Energetic` — tapping genre/mood opens `Edit Genre/Mood` sheet), and Heart button.
- Precision seek bar: glowing thin cyan track (or subtle translucent waveform preview behind the seek line for SoundCloud tracks when waveform data is available from the existing integration), frosted thumb knob expanding slightly on drag with floating glass timestamp pill.
- Transport controls: `Shuffle`, `Previous`, large glowing cyan frosted `Play / Pause` circle, `Next`, `Repeat (Off / All / One)`.
- Secondary Glass Action Bar: `Visualizer` (eye icon), `Up Next Queue`, `EQ`, `Sleep Timer`, `Speed / Playback Rate`, `Source Info / Open Link`, `Drive Sync Status`.
- **`Up Next` Drawer:** Shows user-queued songs + auto-appended `Up Next Radio` songs (local and/or SoundCloud radio tracks if the repo supports them) with tiny reason tag (`Matches 130 BPM · Phonk`), drag-to-reorder handles, swipe-to-remove, `Clear Queue`, and `Save Queue as Playlist`.

### 4.4 Screen 3 — Local Library
- Floating segmented glass tabs (match repo tabs): `Tracks`, `Albums`, `Artists`, `Folders`, plus `Saved / Downloads` (if present in repo).
- Compact horizontal filter/sort chips: `Recent`, `A–Z`, `Most Played`, `BPM ↑`, `BPM ↓`, `Genre`.
- Inline `Your Sound Snapshot` pill linking straight to `Settings > Taste & Feed`.
- Right-edge fast A–Z scrubber displaying a floating glass letter loupe bubble while dragging.
- `Rescan Library` trigger with non-blocking glass progress banner showing files scanned & BPMs analyzed.
- Matching glass empty-state and Android storage permission request cards.

### 4.5 Screen 4 — Playlists
- Pinned Smart Auto-Playlists (`Liked Tracks`, `My Supermix`, `Discovery Mix`, `High-BPM Energy`, `Late Night Slowed`, `SoundCloud Likes/Saved` if supported by repo, `Offline Downloaded` if present) styled with subtle accent borders.
- User Playlists 2-column grid (2×2 mosaic covers, track count, total runtime, tiny `Mixed` / `SC` / `Local` indicator where applicable).
- `+ New Playlist` frosted glass modal, custom name/description, multi-select track picker, reorder inside playlist, rename, delete (with confirmation), and `.m3u` export/share for local tracks.

### 4.6 Screen 5 — Equalizer (EQ) & Audio FX
- Frosted vertical glass sliders (5-band or 10-band synced to device audio session `Equalizer` API / WebAudio `BiquadFilterNode`) connected by a live glowing cyan Bézier frequency response curve behind the knobs.
- Scrollable preset chips: `Flat`, `Bass Boost`, `Phonk Punch`, `Slowed Warmth`, `Vocal Clarity`, `Acoustic`, `Electronic`, `Custom`.
- Compact glass cards for `Bass Boost`, `Virtualizer / Stereo Width`, `Preamp` (with subtle red clipping indicator when pushed too high), `Playback Speed (0.5x–2.0x)`.
- Master Bypass frosted toggle switch.
[PART 3 OF 5 — Store this specification and wait for Parts 4–5 before modifying any files. Reply only: "Part 3/5 received."]

### 4.7 Screen 6 — SoundCloud Integration (Crystal Glass Stream & Discovery Hub)
**Core Rule:** Inspect the existing SoundCloud implementation in the repository first. **Keep its real working API endpoints, client/auth flow, stream resolver, search logic, playlist handling, and caching/offline capabilities intact**—style every screen/component in Crystal Glass and fix genuine bugs, lag, or layout glitches without inventing fake mock catalogs, bypassing auth/ToS, or adding hardcoded private credentials.

1. **Floating Glass Search & Header Zone:**
   - Top sleek translucent search pill (`Search SoundCloud tracks, artists, playlists...`) with clear button, debounce (`~350ms`), recent searches chips (persisted locally), and subtle warm-amber `SC` source indicator icon.
   - Horizontal filter chips in matching glass styling: adapt to whatever the existing integration supports (e.g., `Tracks`, `Artists`, `Playlists`, `Trending / Explore`, `Likes / Saved`, `Cached`).
2. **Offline Mode & Network State Handling:**
   - When global **Offline Mode** is ON (or device has no network), display a compact frosted glass banner (`Offline Mode is active — showing cached/available tracks only`) with a one-tap `Go Online` button (toggling Offline Mode off only when user taps it) rather than crashing or hanging on an endless spinner.
   - Show crisp skeleton shimmer cards while fetching; on HTTP/network failure (`401`, `403`, `404`, `429` rate limit, timeout, stream-URL expired), show a clean frosted retry card with the **real underlying status/error detail** (never fake empty results or silent catches).
3. **High-Density Crystal Glass SoundCloud Track Cards:**
   - Scroll-safe Z2 rows (no per-row live blur!) matching `Song mixes` proportions:
     - Crisp square artwork thumbnail with tiny translucent Play/Equalizer overlay when active (clean glass music-wave fallback if artwork fails to load).
     - Track Title (1 line, crisp `#F8FAFC` + glass text shadow) + tiny `SC` micro-badge.
     - Non-clipping metadata row: `Uploader / Artist` (`min-width: 0; truncate`) + `· Plays` (if returned) + `· Duration` (`flex-shrink: 0`).
     - Subtle optional **waveform bar strip** under active/expanded track cards rendered cleanly with low-opacity muted bars filling Electric Cyan `#00E5FF` (or subtle cyan-amber blend) as audio progresses—using real waveform JSON if the integration returns it, or a clean minimalist progress bar otherwise.
     - Quick action icons: `Like / Heart`, `3-dot Glass Menu` (`Play Now`, `Play Next`, `Add to Queue`, `Add to Playlist` if supported by schema, `Start Radio / Related` if supported, `Save / Cache Offline` **only if the existing repo already supports it**, `Open Permalink in Browser`, `Share Link`).
4. **Unified Playback, Taste & Visualizer Bridge:**
   - Playing a SoundCloud track routes cleanly into the **exact same global Floating Mini-Player, Full Now Playing Sheet, EQ pipeline (when audio session permits), Lockscreen/Media Notification, and Live Beat Visualizer** (automatically using BPM/energy pulse fallback when raw audio FFT cannot inspect cross-origin streams).
   - Record SoundCloud plays, completions (`>= 75%`), early skips (`< 20s` / `< 20%`), likes, and searches into the **Gala Taste Engine** so SoundCloud genres/titles naturally shape the Home feed alongside local music!
   - Handle **expiring signed stream URLs** gracefully: if playback fails mid-queue with `403`/`410`, automatically re-resolve the fresh stream URL once in the background before surfacing a clear playback error.
5. **SoundCloud Artist / Playlist Sheets:**
   - Tapping a playlist or artist opens a Z4 frosted glass detail sheet/view featuring blurred header banner artwork, follower/track counts (when returned), `Play All` + `Shuffle` frosted cyan pills, and scrollable track list sharing the same high-density row styling.

### 4.8 Optional Screen (ONLY IF PRESENT IN CODEBASE) — In-App Browser, Direct Media Grabber, Long-Press & Minimalist Player
**CHECK REPO FIRST:** *If the current codebase does NOT contain an In-App Browser / `Detected Media` module (or if it was removed/replaced by SoundCloud), SKIP this entire Section 4.8 cleanly and note it under Skipped Items.* **Do NOT add `yt-dlp`, `ffmpeg`, `aria2c`, or YouTube extraction even if the browser exists.**

If an In-App Browser & Direct Media Grabber **IS** currently present in the codebase:
1. **Glass Browser Chrome:** Floating translucent address/search bar with thin cyan load progress line, back/forward, reload/stop, lock badge, bookmarks/history, Desktop-site toggle, and glowing **`Detected Media (N)`** pill.
2. **Upgraded `Detected Media` Frosted Bottom Sheet (No `yt-dlp`):**
   - Preserve existing `Extract Page` card & header indicator micro-chips (`Referer`, `Origin`, `UA`, `Cookie`).
   - **Rich Metadata Cards:** Thumbnail (`poster` / `og:image` / video frame fallback / clean icon), smart title (page title, post caption/alt text, or shortened unique media ID — stop repeating `Instagram.mp4`), resolution (`1080p`, `720x1280`), duration, estimated file size (`HEAD` / `Content-Length`), container/codec, and status badge: **`Video + Audio`**, **`Video only`**, **`Audio only`**, **`Adaptive Stream (HLS/DASH)`**, or **`Protected (DRM)`**.
   - **Deduplication & Priority:** Strip expiring CDN query tokens when deduplicating; sort active/visible video to top with **`Playing Now`** badge.
   - **Inline Video Preview Modal:** Tappable thumbnail / **`Preview`** button opens a lightweight modal player forwarding `Referer`, `Origin`, `User-Agent`, and `CookieManager` cookies, with play/pause, mute, seek, and direct **`Download`** button for direct progressive streams.
3. **Long-Press Video to Download (Instagram Reels & Feed Ready):**
   - Injected JS hold detector: `~500ms` touch-hold; cancel immediately if finger moves `> 10px` (preserves smooth scrolling) or lifts early (`touchend` / `touchcancel`).
   - Use **`document.elementsFromPoint(clientX, clientY)`** + ancestor traversal to pierce transparent overlay `<div>` layers and locate the real `<video>` node underneath.
   - Suppress native context menu/selection; add subtle cyan outline + light haptic feedback on target video.
   - URL resolution: direct `http`/`https` `currentSrc`/`src`/`<source>` → grab immediately; `blob:` URL → match nearest `/reel/` or `/p/` link, shortcode, poster/dimensions, or active intercepted stream — otherwise trigger existing `Extract Page` on that post URL.
   - Forward `Referer`, `Origin`, `User-Agent`, and `CookieManager` cookies.
   - Floating glass **`Download This Video`** mini-sheet (metadata + secondary **`Open Detected Media`** link, dismiss on scroll/outside tap); on unresolvable/DRM streams, display exact clear message + log diagnostic details (`src` type, container link, matched candidates).
4. **Direct Multi-Protocol Detection & Download Manager (No External Binaries):**
   - Sniff progressive streams (`.mp4`, `.webm`, `.mov`, `.m4v`, `.m4a`, `.mp3`) via `shouldInterceptRequest` + injected JS, saving via native Android `DownloadManager` / OkHttp + Scoped Storage **`MediaStore`** (`IS_PENDING`) to `Downloads/` / `Movies/` / `Music/` with one-tap `Add to Local Library`.
   - For adaptive manifests (`.m3u8` / `.mpd`), allow direct in-player streaming; if no native muxer exists in the repo, clearly label them `Adaptive stream (playback only)` rather than saving unplayable fragments or bundling external binaries.
   - Detect Widevine/EME encrypted DRM streams cleanly → show `"Protected (DRM) stream — cannot be downloaded"`.
   - Download Manager controls: queue, pause/resume/cancel, live progress + speed + ETA, foreground notification (`POST_NOTIFICATIONS` on Android 13+).
5. **Smart Minimalist In-Browser Media Player:**
   - Floating dark-glass + cyan **Mini-Player Bar** above bottom nav/browser bar expanding smoothly into **Full Minimalist Player**: double-tap left/right `-10s`/`+10s`, opt-in vertical edge swipes (brightness/volume), speed selector (`0.5x`–`2x`), loop, mute/audio-only, subtitles (when present), fullscreen landscape rotation, background audio notification, Android **PiP**, and smart actions (`Download`, `Save to Local Library`, `Share Link`, `Queue Next`).

### 4.9 Screen 7 — Live Beat Visualizer (OLED Pure-Black `#000000` Vector Canvas)
Procedural high-DPI vector graphics (`Canvas` / Compose `Canvas` / SVG) so curves stay razor-sharp at every phone resolution:
- **Pure pitch-black (`#000000`) backdrop** with subtle dark radial vignette.
- **Sharp Uchiha Eye Silhouette:** Narrow angled eye contour with crisp black lash/eyelid lines, luminous `#F5F5FA` sclera with subtle inner edge shadow, and dark eyelid clipping mask so spinning iris/tomoe never bleed outside the eye.
- **3-Tomoe Sharingan (Default Preset):** Deep crimson radial gradient iris (`#FF1A1A` core → `#990000` outer rim), `#080808` limbal rim, kick-dilating central black pupil, thin concentric black inner ring connecting **3 crisp black comma-shaped tomoe spaced exactly `120°` apart**, plus a **stationary glossy white specular arc** while the tomoe ring spins underneath.
- **Rinnegan Layer:** `5–6` crisp dark concentric rings (`#1A1024`) expanding across the full eye width (including sclera), glowing pale lavender-white fill (`#F0E4FF` → `#C69BFF`), vivid violet outer neon bloom (`#B44CFF`).
- **Audio-Reactive 60/90/120fps Animation Engine:**
  - Single frame loop (`requestAnimationFrame` / Choreographer / Compose frame clock) using **delta-time (`dt`) math** so spin speed stays consistent across 60Hz, 90Hz, and 120Hz phones. Pause cleanly when screen hides or app backgrounds.
  - Use real FFT/audio energy when available; **graceful BPM-sync pulse fallback** for SoundCloud/cross-origin streams or when raw FFT is unavailable (**do NOT add unnecessary `RECORD_AUDIO` permission solely for the visualizer**).
  - Tomoe spin ramps continuously with BPM & mid/bass energy (calm idle `~0.3–0.6 rad/s` when paused/calm, sharp acceleration + subtle burst arc trails on kick/snare hits).
  - Symmetrical **circular radial FFT bars** orbiting around outer iris ring / inner halo (crimson in Sharingan, violet in Rinnegan), plus bass-driven bloom & faint drifting embers. Avoid expensive per-bar live blur filters; use pre-layered alpha gradients.
- **Madara Beat-Drop Morph Sequence:**
  - Trigger on strong beat-drop energy crossing threshold (minimum `6–8s` cooldown to prevent strobing) OR on manual tap: concentric Rinnegan rings expand radially from pupil across sclera (briefly revealing crimson peeking at outer corners) → lavender-white Rinnegan holds during drop → smooth eyelid blink shut into pure black (`~220ms`) → swap state → blink back open (`~260ms`) into spinning Sharingan. Include occasional subtle natural blink and tap-to-blink / tap-to-morph.
- **Optional Hybrid Loop Preset (`Rinnegan Loop`):**
  - Load optional bundled asset `rinnegan_eyes.gif` / `.webp` / `.mp4` centered on `#000000` with `fit/contain` scaling, soft radial edge vignette, subtle bottom-right corner mask (blends any corner mark smoothly into black), beat-driven scale pulse (`1.0 → 1.06`) & violet brightness boost, freezing/dimming when paused. Report exact asset folder path.
- **Auto-Hiding Glass Pill Control Bar** (persisted locally):
  - **Eye Style:** `Sharingan` (default), `Madara (Sharingan ↔ Rinnegan)`, `Rinnegan`, `Rinnegan Loop`, `Classic Cyan`.
  - **Layout Mode:** `Single Eye` (centered portrait hero) vs `Dual Eyes` (wide pair ideal for landscape).
  - **Spin Intensity:** `Calm` / `Sync to BPM` / `Aggressive`.
  - Keep seek bar, song title, source badge (`Local` / `SC`), play/pause, and `Back` navigation cleanly overlaid on subtle auto-hiding glass pills.

### 4.10 Screen 8 — Settings Hub (Grouped Frosted Glass Cards)
Organize cleanly with crisp icons, live state subtitles, and instant persistence:
1. **Appearance > Glassmorphism** (4 presets, 4 live sliders, toggles, wallpaper picker, live mini preview, Reset Defaults).
2. **Appearance > Fonts** (4 presets + `.ttf`/`.otf` import, optical scale, scope toggle, pinned preview card, `Preview on Home Screen`).
3. **Appearance > UI Density / Scale** (`Compact 85%`, `Balanced 92%`, `Default 100%`, `Large 110%`).
4. **Taste & Feed** (`Your Sound Snapshot`: top 3 learned genres with `%` share, favorite BPM range e.g. `90–135 BPM`, peak vibe by time-of-day; `Enable Online Genre Lookup` toggle; `Pause Listening History` toggle; `Discovery Balance` slider `Familiar ↔ Balanced ↔ Explore`; `Re-scan Library Genres` with background progress bar; `Reset Taste Data` with confirmation modal).
5. **SoundCloud** *(only settings supported by the existing repo integration)*: connection/account status if authenticated, audio cache size + `Clear Stream Cache`, `Include SoundCloud in Taste Feed` toggle, `Clear Recent SoundCloud Searches`, stream quality selector (if exposed by existing API), and real API/rate-limit status viewer.
6. **Cloud Sync & Backup (Google Drive)** (connected account chip, explicit `drive.file` or `drive.appdata` status, `Backup Now` / `Restore`, `Auto-Sync on Wi-Fi`, last backup timestamp, real OAuth/API error code viewer).
7. **Playback & Offline Mode** (global `Offline Mode` toggle pausing network enrichment and SoundCloud streaming cleanly, gapless playback, crossfade, pause on disconnect).
8. **Diagnostics & Error Log Viewer** (compact developer glass modal displaying recent real `E/` app errors, HTTP/Drive/SoundCloud codes, and timestamps instead of swallowing failures silently).
[PART 4 OF 5 — Store this specification and wait for Part 5 before modifying any files. Reply only: "Part 4/5 received."]

## 5. CORE BACKEND ENGINES & DATA ARCHITECTURE

### 5.1 Gala Taste Engine (Offline-First YouTube Music–Style Recommender)
**Classifier Priority Chain** (persisted locally for seamless Offline Mode):
1. **Embedded Audio Tags / SoundCloud Metadata:** Read ID3 / MediaStore `GENRE`, `ARTIST`, `ALBUM`, `YEAR` for local tracks; read returned `genre`, `tag_list`, `title`, and `user.username` for SoundCloud tracks.
2. **Smart Title / Filename Parser:** Clean messy names (strip `(From ...)`, underscores, brackets, `Official Audio`, `Lyrics`, bitrate tags) + keyword heuristics (`phonk`, `funk`, `slowed`, `ultra slowed`, `reverb`, `lofi`, `ambient`, `acoustic`, `remix`, `classical`, `hip hop`, `rap`, `pop`, `rock`, `edm`, `synthwave`, `bollywood`, `punjabi`, `ghazal`, `sad`, `workout`).
3. **BPM + Mood Fusion:** Reuse existing BPM scanner (`< 85 BPM` + `slowed/acoustic` → `Chill`/`Calm`; `85–115 BPM` → `Focused`/`Warm`; `> 120 BPM` → `Energetic`) so untagged tracks inherit a baseline mood immediately.
4. **Optional Background Online Enrichment (ONLY when Offline Mode is OFF):**
   - Primary: **MusicBrainz API** (`https://musicbrainz.org/ws/2/...`, send `User-Agent: GalaPlayer/1.0`, throttle max `1 req/sec`).
   - Fallback: **iTunes Search API** (`https://itunes.apple.com/search?...`, throttle `< 20 req/min`).
   - Cache results locally; **never overwrite manually user-edited tags**; never crash or stall playback on API failure/timeout.

**Behavioral Scoring Weights & Guardrails:**
- Natural finish or `>= 75%` completion: **`+3` to `+5`**.
- Early skip (`< 15–20s` or `< 20%` played): **`-2`** + temporary session cooldown on that track/genre.
- Replay / loop within 24 hours: **repeat bonus**.
- Explicit feedback: Like/Heart **`+6`**, Add to Playlist **`+4`**, Search-and-Play **`+3`**, `"Not interested"` / `"Show less of this"` **`-10`** (temporarily suppressed from recommendations).
- **Time-of-Day Buckets:** `Morning (5–11 AM)`, `Afternoon (12–4 PM)`, `Evening (5–9 PM)`, `Late Night (10 PM–4 AM)` + weekday vs. weekend.
- **Recency Decay:** Recent `7–14` days weighted more heavily for active shelves; high lifetime-affinity tracks unplayed for `14+` days feed **`Forgotten favorites`**.
- **Diversity Rules:** Never place same artist back-to-back in `Song mixes` or `Up Next Radio`; cap any single dominant genre at `~50–60%` of discovery shelves (`80%` familiar/matched + `20%` fresh/unplayed, steered dynamically by user's `Discovery Balance` slider).
- **Cold-Start (`< 5` completed plays):** Seed from BPM distribution + detected genres + single-row `"Pick 2–3 vibes/genres you like"` card.
- **Performance:** Execute all classification, enrichment, BPM bucketing, and feed scoring strictly **off the main UI thread**. Cache computed feed rankings in memory/DB and recompute only on meaningful events (finish/skip/like/pill change/time-bucket shift/library update)—never per render frame. Handle small libraries (`< 10` tracks or `0` tagged genres) cleanly with zero infinite loops.

### 5.2 Google Drive Sync & Backup Auth Fix
Fix the failure where only the Gmail picker opens and immediately shows `"Google Drive permission was not granted."`:
1. Explicitly request **`https://www.googleapis.com/auth/drive.file`** (or `drive.appdata` if using hidden app-data folder)—never rely solely on basic `email`/`profile`/`openid` scopes.
2. Force consent screen when stale tokens lack Drive scope (`prompt: 'consent'` for web OAuth; revoke/re-request scopes on native Android when cached token is missing the Drive scope).
3. Verify the returned access token genuinely includes the Drive scope **before** uploading; trigger `"Google Drive permission was not granted."` only when the user genuinely cancels or denies consent.
4. Surface and log the **exact underlying OAuth / Drive API error code and message** (e.g., `invalid_scope`, `access_denied`, SHA-1/redirect mismatch).
5. Safely serialize tracks metadata, playlists, taste scores, SoundCloud preferences/saved refs (without dumping raw expired stream URLs or secrets!), and glass/font/UI scale preferences inside the backup payload.
6. Remind user briefly in the final report to verify Google Cloud Console (`Google Drive API` enabled, scope added under Data Access, Gmail listed under Test Users if in Testing mode, Android package name + SHA-1 fingerprint match).

### 5.3 SoundCloud Service & Stream Resilience Layer
Audit and harden whatever SoundCloud engine already exists in the codebase:
- **Zero Invented Secrets:** Keep existing SoundCloud config/tokens/keys intact in build config/env; never hardcode or fabricate credentials or ship broken scrapers.
- **Off-Main-Thread Networking & Debounce:** Execute search, metadata fetches, artwork loads, waveform parsing, and stream URL resolution strictly off the UI thread with request cancellation when a new search query replaces an old one.
- **Caching & Freshness:** Cache track metadata, artwork, recent searches, and waveform arrays safely locally (respecting cache limit & `Clear Stream Cache`), while **never permanently trusting expiring signed stream URLs**—re-resolve fresh stream URL on `403`/`410` once before displaying an error.
- **Rate-Limit & Error Surfacing:** Gracefully surface HTTP `401` (auth/client config), `403` (geo/restricted/expired), `404` (removed track), `429` (rate limit with retry hint), and network timeouts in both UI and Diagnostics log viewer.
- **Strict Offline Respect:** Pause outbound SoundCloud calls automatically when `Offline Mode` is ON.

### 5.4 Storage Schema Overview (Core Entities)
Maintain clean typed entities persisted in Room / SQLite / IndexedDB (with safe versioned migrations so existing user data is preserved):
- `Track`: `id`, `uri`, `title`, `artist`, `album`, `year`, `durationMs`, `bpm`, `primaryGenre`, `subGenres[]`, `moodTags[]`, `energyScore`, `manualTagOverride`, `artworkUri`, `fileSizeBytes`, `sourceType (local|soundcloud|download)`, `soundcloudTrackId?`, `permalinkUrl?`, `waveformData?`, `dateAdded`, `lastPlayedAt`, `playCount`, `skipCount`, `isLiked`, `isHiddenNotInterested`.
- `PlayEvent`: `id`, `trackId`, `sourceType`, `timestamp`, `timeBucket`, `isWeekend`, `playedPercent`, `isCompletion`, `isEarlySkip`, `wasReplay24h`, `sourceContext (mix|dial|search|radio|library|soundcloud)`.
- `Playlist` & `PlaylistTrackCrossRef`: `id`, `name`, `description`, `isSmart`, `sortOrder`, `createdAt`, `updatedAt`.
- `SoundCloudHistory` (optional helper table): `recentQueries[]`, `cachedTrackMeta`, `cachedAt`, `streamExpiresAt`.
- `AppAppearancePrefs`: `glassConfig` (preset, surfaceAlpha, blurRadius, wallpaperDim, rimIntensity, grain, dynamicAccent, autoReduceBlur, wallpaperUri), `uiScale` (0.85|0.92|1.00|1.10), `fontConfig` (activeFontId, customFonts[], targetScope).
- `TastePrefs`: `onlineEnrichmentEnabled`, `includeSoundCloudInTaste`, `historyPaused`, `discoveryBalance (0f..1f)`, `coldStartSeeds[]`.
- `VisualizerPrefs`: `style`, `layoutMode`, `spinIntensity`, `hybridAssetPath`.
- `DownloadTask` *(only if Browser / Download module exists in repo)*: `id`, `url`, `pageUrl`, `title`, `thumbnailUrl`, `headersJson`, `isAudioOnly`, `status (queued|running|paused|completed|failed|drm|adaptive_only)`, `progress`, `speedBps`, `etaSec`, `outputUri`, `errorReason`.

### 5.5 Recommended Modular Folder Structure
Keep architecture clean and maintainable (adapt `.kt` or `.ts/.tsx` extensions to match repo):
- `theme/` → `GlassTokens`, `GlassThemeProvider`, `FontRegistry`, `ResponsiveScale`, `GrainOverlay`, `DynamicColorExtractor`
- `ui/shell/` → `AppScaffold`, `HeaderPill`, `FloatingMiniPlayer`, `FloatingBottomNav`, `WallpaperLayer`
- `ui/screens/` → `HomeScreen`, `NowPlayingSheet`, `LibraryScreen`, `PlaylistsScreen`, `EqualizerScreen`, `SoundCloudScreen`, `VisualizerScreen`, `SettingsScreen` *(+ `BrowserScreen` only if present)*
- `ui/components/` → `GlassCard`, `GlassPill`, `GlassBottomSheet`, `GlassSlider`, `SongRow`, `SoundCloudTrackRow`, `MiniWaveformBar`, `SpeedDialGrid`, `MosaicMixCard`, `FontLivePreviewCard`, `GlassLivePreviewCard` *(+ `DetectedMediaSheet`, `LongPressDownloadSheet`, `InlinePreviewModal` only if Browser exists)*
- `engine/taste/` → `GenreClassifier`, `MetadataEnricher` (MusicBrainz/iTunes), `BehavioralScorer`, `MixGenerator`, `TasteRepository`
- `engine/soundcloud/` → `SoundCloudService`, `SoundCloudRepository`, `SoundCloudCache`, `SoundCloudStreamResolver` *(wrapping existing working repo code)*
- `engine/media/` → `AudioScanner`, `BpmReader`, `EqualizerController`, `BackgroundMediaService`, `PiPHelper`
- `engine/visualizer/` → `SharinganVectorRenderer`, `RinneganMorphController`, `BeatFftDriver`, `HybridLoopPlayer`
- `engine/cloud/` → `GoogleDriveAuth`, `DriveBackupSerializer`, `DriveSyncWorker`
- `engine/browser/` *(conditional — only if present in repo)* → `WebViewBridge`, `LongPressInjectorJS`, `MediaSniffer`, `StreamDeduplicator`, `DrmDetector`, `DirectDownloadManager`
- `diagnostics/` → `AppLogger`, `ErrorViewerModal`
[PART 5 OF 5 — Final section. You now have the complete specification (Parts 1–5). Follow the launch instruction at the end.]

## 6. MOTION, GESTURES, ACCESSIBILITY & MICRO-INTERACTIONS

- **Spring Physics:** Crisp, controlled transitions (Compose `spring(dampingRatio = 0.82f, stiffness = 420f)` / CSS `cubic-bezier(0.22, 1, 0.36, 1)`) — silky without bouncy overshoot.
- **Tactile Touch States:** Cards/pills compress gently (`scale: 0.97`) with a faint top-rim brightness lift + light haptic feedback on primary controls/long-press.
- **Shared Active Indicator:** Switching mood pills, bottom nav tabs, SoundCloud filter chips, or visualizer presets smoothly slides the glowing cyan-tinted glass highlight.
- **Skeleton Shimmer:** Translucent frosted diagonal shimmer bars while scanning local files, enriching genres, or loading SoundCloud search/explore feeds.
- **Touch Targets & Readability:** Minimum `44dp–48dp` interactive hit zones even when compact visuals are active; full `contentDescription` / `aria-label` on icon-only buttons; honor OS `prefers-reduced-motion` / animator scale.

---

## 7. ANDROID LOG HYGIENE & MANDATORY BUG-CHECK PROTOCOL

Run this audit on **every phase / edit** before completing:
1. **Actionable Warning Fixes:**
   - Migrate deprecated `onBackPressed()` calls to **`OnBackPressedDispatcher` / `BackHandler` stack**: `Collapse expanded player → Close preview/bottom sheet → Clear active SoundCloud detail/search sheet (or WebView back if present) → Exit app`, then enable `android:enableOnBackInvokedCallback="true"` in `AndroidManifest.xml`.
   - Audit `cr_media`: only declare `MODIFY_AUDIO_SETTINGS` / `RECORD_AUDIO` (with runtime prompts) if a feature genuinely requires mic/recording; otherwise leave them out and explain why.
   - Audit `FrameTracker` (`IME_INSETS_SHOW_ANIMATION`): ensure opening the keyboard (in Home search, SoundCloud search, or Playlist modal) triggers no heavy re-renders or blocking main-thread work.
   - **Ignore unfixable OS/debug noise:** Do NOT distort permissions or rendering configs to chase `InteractionJankMonitor` (`READ_DEVICE_CONFIG`), `HWUI` (`EGL_SWAP_BEHAVIOR_PRESERVED` / `101010-2` fallback), or OkHttp ART bytecode verification timing.
2. **Deep Static & Runtime Audit:**
   - Check compile errors, Kotlin/Java/TypeScript/JS bridge mismatches, null crashes, missing imports, unhandled coroutine/promise rejections, manifest declarations (`INTERNET`, `POST_NOTIFICATIONS` if media/download notifications need it, foreground service media type), and off-main-thread execution of all heavy tasks (SoundCloud calls, genre scans, `MusicBrainz`/`iTunes` calls, feed scoring, JSON parsing, backup serialization).
   - Confirm **NO `yt-dlp`, `youtubedl-android`, `ffmpeg`, `aria2c`, or `extractNativeLibs="true"`** references were introduced anywhere in Gradle/manifests/source.
   - Prioritize real `Error` (`E/`) logs, exceptions, and app-package crashes first; fix root causes directly and emit accurate diagnostic logs (never silent catches).
3. **Final Verification Matrix:**
   - Bright wallpaper + dark wallpaper legibility check (`Crystal ~10%` & `Balanced ~18%` presets).
   - Narrow phone (`320–360dp`) + bumped Android Display Size zoom check (`Speed dial` visible, BPM & SoundCloud duration never clipped, bottom nav labels single-line).
   - Font swap test across all 4 presets + `.ttf` import + Offline restart persistence + intact icons.
   - Offline Mode toggle test (enrichment & SoundCloud network calls pause cleanly, cached genres/feed/local library/radio still work, zero crash).
   - Taste Engine test (finish vs. early skip shifts rankings, mood pills filter all shelves, no back-to-back same artist, small library edge case).
   - SoundCloud test (search debounce, crisp glass rows, `SC` badge, stream playback inside Mini-Player & Full Now Playing, expired URL re-resolve, visualizer BPM fallback, real HTTP error display, Offline banner, `Search More on SoundCloud` shortcut).
   - Sharingan/Madara visualizer test (60/90/120Hz delta-time spin, eyelid clipping, Dual Eyes landscape, pauses in background).
   - Drive Sync test (real `drive.file`/`drive.appdata` scope verification & surfaced error codes).
   - *(Only if Browser module exists)* Detected Media deduplication, `Playing Now`, Instagram Reels overlay-piercing long-press, `blob:` mapping, `Preview` modal headers/cookies, DRM banner, PiP, Back-stack.

---

## 8. SAFE EXECUTION PHASES & REQUIRED REPORT FORMAT

To keep every edit clean, compilable, and untruncated, execute sequentially (if everything fits cleanly in one pass, deliver all; otherwise finish **Phase 1**, verify compile cleanly, and pause for `"Next"`):
- **Phase 1:** Crystal Glass Theme System, Live Wallpaper/Scrim/Grain Layer, `Glassmorphism` Settings Studio with Live Mini Preview, Responsive Viewport Clamping + `UI Scale`, and Custom Font Selector + Live Preview.
- **Phase 2:** Persistent Shell (Floating Header Pill, Mini-Player, exact existing Bottom Nav tabs), `Home` Feed UI layout, Full `Now Playing` + Queue Sheet, `Library`, `Playlists`, and `EQ` styled in unified Crystal Glass.
- **Phase 3:** Gala Taste Engine (Classifier, optional throttled MusicBrainz/iTunes enrichment, Behavioral Scorer, Auto-Mixes, `Up Next Radio`, `Taste & Feed` Settings, SoundCloud event compatibility).
- **Phase 4:** Live Beat Visualizer (Procedural Spinning Sharingan, Madara beat-drop morph to Rinnegan, radial FFT ring, optional `Rinnegan Loop` asset preset, auto-hiding glass controls).
- **Phase 5:** Google Drive Sync & Backup Auth Fix (`drive.file` / `drive.appdata`, consent verification, full payload serialization, real error surfacing).
- **Phase 6:** SoundCloud Crystal Glass Polish & Resilience (preserve existing endpoints/auth, search/cards/waveform/playlist sheets, Taste & Visualizer bridge, stream URL refresh, Offline banner, error surfacing) + *(ONLY if currently in repo)* direct `yt-dlp`-free In-App Browser / Grabber / Long-Press / Minimalist Player.
- **Phase 7:** Android Manifest / Log Hygiene Audit (`OnBackPressedDispatcher`, `IME` perf, `cr_media`, confirm zero `yt-dlp` references), full error sweep, and final QA matrix.

**Concise Report Format After Every Phase / Completion:**
1. **Errors/Bugs Found & Fixed:** exact file + root cause + fix.
2. **Files Created / Modified & Dependencies Added** (plus exact opacity/blur defaults and exact asset folder paths for optional `agency_fb.ttf`, `comic_sans.ttf`, `ndot.ttf`, and `rinnegan_eyes.gif`/`.webp`/`.mp4`).
3. **SoundCloud Components Found & Styled:** list the exact existing SoundCloud files/flows preserved and upgraded.
4. **Skipped Items & Ignored System Noise:** missing/removed repo features (such as absent Browser/Grabber code or `yt-dlp` exclusion) and harmless OS warnings left alone.
5. **Manual Device Checks:** exact tap-by-tap checks to verify on a real Android phone.

---

**START NOW:** Inspect the current repository, list the active stack and existing SoundCloud components you detected, confirm you excluded `yt-dlp`, then execute **Phase 1** completely and cleanly, report using the format above, and wait for `"Next"`.
