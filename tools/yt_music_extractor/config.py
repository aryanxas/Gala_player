# Configuration for yt-music-extractor (v1.0.3) integration in Gala

AUDIO_BITRATE = "256k"   # default; allow higher AAC quality selection (up to "320k")
IMAGE_TARGET_SIZE = 500  # 1:1 square cover art width/height in px
IMAGE_QUALITY = 95       # JPEG quality percentage
MAX_WORKERS = 4          # ThreadPoolExecutor concurrency for albums/playlists
VERBOSE_LOGGING = False  # Toggle verbose yt-dlp logging for debugging
DEFAULT_GENRE = "YouTube Music"
