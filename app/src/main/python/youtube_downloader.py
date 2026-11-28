import json
from pathlib import Path
from urllib.parse import urlparse

import yt_dlp


def _is_youtube_url(url: str) -> bool:
    host = (urlparse(url).hostname or "").lower()
    return any(
        domain in host
        for domain in ("youtube.com", "youtu.be", "youtube-nocookie.com")
    )


def _build_youtube_options(temporary_dir: Path, player_clients: list, on_progress) -> dict:
    """Build yt-dlp options for YouTube player clients."""
    return {
        # Best audio-only in m4a/aac, fallback to any best audio
        "format": "bestaudio[ext=m4a]/bestaudio[ext=webm]/bestaudio/best",
        "outtmpl": str(temporary_dir / "%(id)s.%(ext)s"),
        "noplaylist": True,
        "quiet": True,
        "no_warnings": True,
        "retries": 3,
        "fragment_retries": 3,
        # Disable the SABR/PoToken streaming that causes 403 on modern clients
        "extractor_args": {
            "youtube": {
                "player_client": player_clients,
                # Skip webpage parsing to avoid bot-detection triggers
                "player_skip": ["webpage", "configs"],
            }
        },
        "http_headers": {
            "User-Agent": (
                "com.google.ios.youtube/19.45.4 "
                "(iPhone16,2; U; CPU iPhone OS 18_1_0 like Mac OS X)"
            ),
            "X-YouTube-Client-Name": "5",
            "X-YouTube-Client-Version": "19.45.4",
        },
        "progress_hooks": [on_progress],
    }


def _build_generic_options(temporary_dir: Path, on_progress) -> dict:
    """Build yt-dlp options for TikTok and other non-YouTube sources.

    yt-dlp fetches the raw CDN stream directly without TikTok's app-saved
    end-card watermark jingle.
    """
    return {
        "format": "bestaudio/best",
        "outtmpl": str(temporary_dir / "%(id)s.%(ext)s"),
        "noplaylist": True,
        "quiet": True,
        "no_warnings": True,
        "retries": 3,
        "fragment_retries": 3,
        "http_headers": {
            "User-Agent": (
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) "
                "AppleWebKit/537.36 (KHTML, like Gecko) "
                "Chrome/128.0.0.0 Mobile Safari/537.36"
            ),
        },
        "progress_hooks": [on_progress],
    }


def analyze_url(url: str) -> str:
    """Extract metadata without downloading the media."""
    opts = {
        "noplaylist": True,
        "quiet": True,
        "no_warnings": True,
        "skip_download": True,
    }
    if _is_youtube_url(url):
        opts["extractor_args"] = {
            "youtube": {
                "player_client": ["ios", "mweb"],
                "player_skip": ["webpage", "configs"],
            }
        }

    with yt_dlp.YoutubeDL(opts) as downloader:
        info = downloader.extract_info(url, download=False) or {}

    track_title = info.get("track") or info.get("title") or "Audio"
    author = (
        info.get("artist")
        or info.get("creator")
        or info.get("uploader")
        or info.get("channel")
        or "Creator"
    )
    result = {
        "title": track_title,
        "author": author,
        "durationMs": int((info.get("duration") or 0) * 1000),
        "thumbnailUrl": info.get("thumbnail") or "",
        "videoId": info.get("id") or "",
    }
    return json.dumps(result)


def download_audio(url: str, output_dir: str) -> str:
    destination = Path(output_dir)
    destination.mkdir(parents=True, exist_ok=True)
    temporary_dir = destination / ".yt-dlp"
    temporary_dir.mkdir(parents=True, exist_ok=True)
    downloaded_path = None
    info = None

    def on_progress(data):
        nonlocal downloaded_path
        if data.get("status") == "finished":
            downloaded_path = data.get("filename")

    if _is_youtube_url(url):
        # Cascade of player clients — ordered by 403-bypass effectiveness
        strategies = [
            _build_youtube_options(temporary_dir, ["ios"], on_progress),
            _build_youtube_options(temporary_dir, ["mweb"], on_progress),
            _build_youtube_options(temporary_dir, ["ios", "mweb"], on_progress),
            _build_youtube_options(temporary_dir, ["web_creator", "android_creator"], on_progress),
            _build_youtube_options(temporary_dir, ["android_vr", "android"], on_progress),
        ]
    else:
        strategies = [_build_generic_options(temporary_dir, on_progress)]

    last_error = None
    for opts in strategies:
        try:
            downloaded_path = None
            with yt_dlp.YoutubeDL(opts) as downloader:
                info = downloader.extract_info(url, download=True)
                if downloaded_path is None and info is not None:
                    downloaded_path = downloader.prepare_filename(info)
            if downloaded_path and Path(downloaded_path).is_file() and Path(downloaded_path).stat().st_size > 0:
                break
        except Exception as e:
            last_error = e
            downloaded_path = None
            info = None

    if not downloaded_path or not Path(downloaded_path).is_file():
        raise RuntimeError(
            f"All yt-dlp strategies failed for {url}. "
            f"Last error: {last_error}"
        )

    info = info or {}
    title = info.get("track") or info.get("title") or "Audio"
    author = (
        info.get("artist")
        or info.get("creator")
        or info.get("uploader")
        or info.get("channel")
        or "Creator"
    )
    result = {
        "path": str(downloaded_path),
        "title": title,
        "author": author,
        "durationMs": int((info.get("duration") or 0) * 1000),
        "thumbnailUrl": info.get("thumbnail") or "",
        "videoId": info.get("id") or "",
    }
    return json.dumps(result)
