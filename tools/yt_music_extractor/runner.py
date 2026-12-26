"""
Gala companion runner for yt-music-extractor (v1.0.3).

Uses ONLY the documented interactive entry points (no invented CLI flags):
  - Installed package: yt-music-extractor
  - Source script:     python main.py

Pipes a validated YouTube / YouTube Music URL into stdin ("Enter the YouTube URL:")
and emits structured JSON 7-stage progress events to stdout for Gala.
"""

from __future__ import annotations

import json
import os
import re
import shutil
import subprocess
import sys
from dataclasses import asdict, dataclass
from pathlib import Path
from typing import Callable, Optional
from urllib.parse import urlparse

import config

YOUTUBE_HOSTS = {
    "youtube.com",
    "www.youtube.com",
    "m.youtube.com",
    "music.youtube.com",
    "youtu.be",
}

INVALID_FILENAME_CHARS = re.compile(r'[<>:"/\\|?*\x00-\x1f]')


@dataclass
class EnvironmentReport:
    python_ok: bool
    python_version: str
    ffmpeg_ok: bool
    ffmpeg_path: Optional[str]
    package_entrypoint: Optional[str]
    missing_packages: list[str]


@dataclass
class JobProgress:
    stage: int  # 1..7
    stage_name: str
    percent: int
    message: str
    output_dir: Optional[str] = None
    error: Optional[str] = None


def check_environment() -> EnvironmentReport:
    py_ok = sys.version_info >= (3, 7)
    ffmpeg_path = shutil.which("ffmpeg")
    pkg_entry = shutil.which("yt-music-extractor")

    missing: list[str] = []
    for mod_name in ("yt_dlp", "moviepy", "mutagen", "PIL", "requests"):
        try:
            __import__(mod_name)
        except Exception:
            missing.append(mod_name)

    return EnvironmentReport(
        python_ok=py_ok,
        python_version=f"{sys.version_info.major}.{sys.version_info.minor}.{sys.version_info.micro}",
        ffmpeg_ok=ffmpeg_path is not None,
        ffmpeg_path=ffmpeg_path,
        package_entrypoint=pkg_entry,
        missing_packages=missing,
    )


def validate_youtube_url(raw_url: str) -> tuple[bool, str, str]:
    """
    Validates a single-track or album/playlist YouTube / YouTube Music URL.
    Returns (is_valid, kind['single'|'playlist'|'invalid'], normalized_or_error).
    """
    url = (raw_url or "").strip()
    if not url:
        return False, "invalid", "URL is empty."
    parsed = urlparse(url)
    if parsed.scheme not in ("http", "https"):
        return False, "invalid", "Only http/https YouTube URLs are supported."
    host = (parsed.hostname or "").lower()
    if host not in YOUTUBE_HOSTS:
        return False, "invalid", f"Unsupported host '{host}'. Use youtube.com or music.youtube.com."
    if "/playlist" in parsed.path or "list=" in (parsed.query or ""):
        return True, "playlist", url
    if "v=" in (parsed.query or "") or host == "youtu.be":
        return True, "single", url
    return False, "invalid", "URL must point to a video (watch?v=...) or playlist (playlist?list=...)."


def sanitize_filename(name: str) -> str:
    """Cross-platform filename sanitization for special characters."""
    cleaned = INVALID_FILENAME_CHARS.sub("_", name).strip(" .")
    return cleaned or "Untitled"


def _emit(event: JobProgress, callback: Optional[Callable[[JobProgress], None]] = None) -> None:
    if callback is not None:
        callback(event)
    print(json.dumps(asdict(event), ensure_ascii=False), flush=True)


def _infer_stage(line: str) -> Optional[tuple[int, str, int]]:
    low = line.lower()
    if any(k in low for k in ("analyz", "detect", "playlist", "fetching metadata", "enter the youtube url")):
        return 1, "Analyzing URL", 12
    if any(k in low for k in ("downloading", "[download]", "yt-dlp")):
        return 2, "Downloading best audio", 32
    if any(k in low for k in ("convert", "ffmpeg", "aac", "already m4a")):
        return 3, "Converting to M4A (AAC)", 52
    if any(k in low for k in ("cover", "crop", "thumbnail", "500")):
        return 4, "Processing 500x500 cover art", 68
    if any(k in low for k in ("metadata", "mutagen", "mp4cover", "tag", "embed")):
        return 5, "Embedding metadata & MP4Cover", 82
    if any(k in low for k in ("saving", "organized", "single -", "track ", "cover.jpg")):
        return 6, "Saving organized folders", 92
    if any(k in low for k in ("clean", "temp", "done", "complete", "finished")):
        return 7, "Cleaning up temporary files", 100
    return None


def _classify_error(stderr_or_line: str) -> Optional[str]:
    low = stderr_or_line.lower()
    if "ffmpeg" in low and ("not found" in low or "missing" in low or "no such file" in low):
        return "FFmpeg is missing or not available on PATH."
    if "geo" in low or "not available in your country" in low:
        return "Track is geo-blocked or unavailable in your region."
    if "private video" in low or "sign in" in low or "unavailable" in low:
        return "Video/playlist is inaccessible, private, or unavailable."
    if "mutagen" in low or "mp4cover" in low or "metadata" in low and "error" in low:
        return "Failed to embed M4A metadata or cover artwork."
    if "connection" in low or "timed out" in low or "network" in low or "urle" in low:
        return "Network error occurred while downloading audio."
    return None


def build_command(source_dir: Optional[Path] = None) -> list[str]:
    """
    Uses ONLY documented entry points:
      - `yt-music-extractor` (when installed via pip)
      - `python main.py` (when running from the cloned source repo)
    """
    pkg = shutil.which("yt-music-extractor")
    if pkg and source_dir is None:
        return [pkg]
    if source_dir is not None and (source_dir / "main.py").exists():
        return [sys.executable, str(source_dir / "main.py")]
    if pkg:
        return [pkg]
    return [sys.executable, "main.py"]


def run_job(
    url: str,
    source_dir: Optional[Path] = None,
    audio_bitrate: str = config.AUDIO_BITRATE,
    image_target_size: int = config.IMAGE_TARGET_SIZE,
    image_quality: int = config.IMAGE_QUALITY,
    max_workers: int = config.MAX_WORKERS,
    verbose: bool = config.VERBOSE_LOGGING,
    on_progress: Optional[Callable[[JobProgress], None]] = None,
) -> int:
    env_report = check_environment()
    if not env_report.python_ok:
        _emit(JobProgress(1, "Environment error", 0, "Python >= 3.7 required.", error=env_report.python_version), on_progress)
        return 2
    if not env_report.ffmpeg_ok:
        _emit(JobProgress(1, "Environment error", 0, "FFmpeg not found on PATH.", error="MISSING_FFMPEG"), on_progress)
        return 3

    valid, kind, detail = validate_youtube_url(url)
    if not valid:
        _emit(JobProgress(1, "Invalid URL", 0, detail, error="INVALID_URL"), on_progress)
        return 4

    _emit(JobProgress(1, f"Analyzing URL ({kind})", 8, f"Detected {kind}: {detail}"), on_progress)

    env = os.environ.copy()
    env.update(
        {
            "AUDIO_BITRATE": str(audio_bitrate),
            "IMAGE_TARGET_SIZE": str(image_target_size),
            "IMAGE_QUALITY": str(image_quality),
            "MAX_WORKERS": str(max_workers),
            "GALA_DEFAULT_GENRE": config.DEFAULT_GENRE,
            "YT_DLP_VERBOSE": "1" if verbose else "0",
            "PYTHONUNBUFFERED": "1",
        }
    )

    cmd = build_command(source_dir)
    cwd = str(source_dir) if source_dir is not None else None

    try:
        proc = subprocess.Popen(
            cmd,
            cwd=cwd,
            env=env,
            stdin=subprocess.PIPE,
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            text=True,
            encoding="utf-8",
            errors="replace",
        )
    except FileNotFoundError as exc:
        _emit(
            JobProgress(1, "Runner missing", 0, f"Could not launch {cmd[0]}: {exc}", error="ENTRY_NOT_FOUND"),
            on_progress,
        )
        return 5

    assert proc.stdin is not None
    assert proc.stdout is not None

    # Safely pipe the validated YouTube / YouTube Music URL into stdin prompt
    try:
        proc.stdin.write(detail + "\n")
        proc.stdin.flush()
        proc.stdin.close()
    except OSError as exc:
        proc.kill()
        _emit(JobProgress(1, "Pipe error", 0, f"Failed writing URL to stdin: {exc}", error="STDIN_ERROR"), on_progress)
        return 6

    last_stage = 1
    detected_error: Optional[str] = None
    for raw_line in proc.stdout:
        line = raw_line.strip()
        if not line:
            continue
        if verbose:
            print(f"[yt-music-extractor] {line}", file=sys.stderr, flush=True)
        err = _classify_error(line)
        if err:
            detected_error = err
        inferred = _infer_stage(line)
        if inferred:
            st, st_name, pct = inferred
            last_stage = max(last_stage, st)
            _emit(JobProgress(last_stage, st_name, pct, line), on_progress)

    code = proc.wait()
    if code != 0:
        _emit(
            JobProgress(
                last_stage,
                "Failed",
                0,
                detected_error or f"Extractor exited with code {code}.",
                error=detected_error or f"EXIT_{code}",
            ),
            on_progress,
        )
        return code

    _emit(JobProgress(7, "Completed", 100, "Saved organized M4A and cover.jpg files."), on_progress)
    return 0


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print("Usage: python runner.py <youtube_or_yt_music_url>", file=sys.stderr)
        sys.exit(1)
    url_arg = sys.argv[1]
    verbose_flag = "--verbose" in sys.argv[2:]
    sys.exit(run_job(url_arg, verbose=verbose_flag))
