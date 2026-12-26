# Gala `yt-music-extractor` (v1.0.3) Companion Integration

## Prerequisites
- Python >= 3.7
- FFmpeg installed and available on `PATH`

## Option A — PyPI package
```bash
pip install yt-music-extractor
```

## Option B — Source install with virtual environment
```bash
git clone https://github.com/Captain-Vikram/YTMusic_To_M4A
cd YTMusic_To_M4A
python -m venv .venv
# Windows: .venv\Scripts\activate
# macOS/Linux: source .venv/bin/activate
pip install -r requirements.txt
pip install -e .
```

## Required Dependencies
`yt-dlp`, `moviepy`, `mutagen`, `Pillow`, `requests` (plus system `ffmpeg`).

## Documented Entry Points
- Installed package entry point: `yt-music-extractor`
- Source script entry point: `python main.py`

Because `yt-music-extractor` prompts interactively via stdin (`Enter the YouTube URL:`), `runner.py` safely validates and pipes the YouTube / YouTube Music URL into stdin without inventing unsupported CLI flags (`--url`, `--output`, `--format`).

## Output Folder Layout
- **Single**: `Single - Song Title/Song Title.m4a` + `cover.jpg`
- **Album/Playlist**: `Album Title/Track 1.m4a`, `Track 2.m4a`, `cover.jpg`, and external `Track 1.jpg` (VLC compatible)

## Config (`config.py`)
- `AUDIO_BITRATE = "256k"` (default; supports up to `"320k"` AAC selection)
- `IMAGE_TARGET_SIZE = 500`
- `IMAGE_QUALITY = 95`
- `MAX_WORKERS = 4`
