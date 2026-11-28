import json
import re
import urllib.request
from pathlib import Path
from urllib.parse import urlparse

import yt_dlp

_MOBILE_UA = (
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) "
    "AppleWebKit/537.36 (KHTML, like Gecko) "
    "Chrome/128.0.0.0 Mobile Safari/537.36"
)


def _is_youtube_url(url: str) -> bool:
    host = (urlparse(url).hostname or "").lower()
    return any(
        domain in host
        for domain in ("youtube.com", "youtu.be", "youtube-nocookie.com")
    )


def _is_tiktok_music_url(url: str) -> bool:
    host = (urlparse(url).hostname or "").lower()
    if "tiktok" not in host:
        return False
    return "/music/" in url or "/h5/share/music/" in url


def _extract_tiktok_music_id(url: str) -> str | None:
    m = re.search(r"/h5/share/music/(\d+)", url)
    if m:
        return m.group(1)
    m = re.search(r"/music/[^/?#]*-(\d+)", url)
    if m:
        return m.group(1)
    m = re.search(r"/music/(\d+)", url)
    if m:
        return m.group(1)
    return None


def _fetch_tiktok_music_info(url: str) -> dict:
    """Fetch TikTok sound metadata + direct playUrl from mobile share page."""
    music_id = _extract_tiktok_music_id(url)
    target_url = (
        f"https://m.tiktok.com/h5/share/music/{music_id}.html"
        if music_id
        else url
    )
    req = urllib.request.Request(
        target_url,
        headers={
            "User-Agent": _MOBILE_UA,
            "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language": "en-US,en;q=0.9",
        },
    )
    with urllib.request.urlopen(req, timeout=20) as resp:
        html = resp.read().decode("utf-8", "ignore")

    m = re.search(
        r'<script id="__UNIVERSAL_DATA_FOR_REHYDRATION__"[^>]*>(.*?)</script>',
        html,
    )
    if not m:
        raise RuntimeError("TikTok music page did not contain rehydration data")

    data = json.loads(m.group(1))
    scope = data.get("__DEFAULT_SCOPE__", {})

    # Mobile share structure
    music_state = scope.get("sharing.music.music_state", {})
    basic = music_state.get("musicInfo", {}).get("basic", {})
    if basic and basic.get("musicPlay", {}).get("playUrl"):
        play_urls = basic["musicPlay"]["playUrl"]
        covers = basic.get("coverLarge") or basic.get("coverMedium") or []
        return {
            "id": str(basic.get("id") or music_id or "tiktok_sound"),
            "title": basic.get("title") or "TikTok Sound",
            "author": basic.get("authorName") or "TikTok Creator",
            "durationMs": int(float(basic.get("duration") or 0) * 1000),
            "thumbnailUrl": covers[0] if isinstance(covers, list) and covers else "",
            "playUrls": play_urls,
        }

    # Fallback: webapp.music-detail structure
    detail = scope.get("webapp.music-detail", {}).get("musicInfo", {})
    music = detail.get("music", {})
    author_obj = detail.get("author", {})
    if music and music.get("playUrl"):
        return {
            "id": str(music.get("id") or music_id or "tiktok_sound"),
            "title": music.get("title") or "TikTok Sound",
            "author": author_obj.get("nickname") or music.get("authorName") or "TikTok Creator",
            "durationMs": int(float(music.get("duration") or 0) * 1000),
            "thumbnailUrl": music.get("coverLarge") or music.get("coverMedium") or "",
            "playUrls": [music["playUrl"]],
        }

    raise RuntimeError("Could not find playUrl in TikTok music metadata")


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
    """Build yt-dlp options for TikTok videos and other non-YouTube sources.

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
            "User-Agent": _MOBILE_UA,
        },
        "progress_hooks": [on_progress],
    }


def analyze_url(url: str) -> str:
    """Extract metadata without downloading the media."""
    if _is_tiktok_music_url(url):
        info = _fetch_tiktok_music_info(url)
        return json.dumps({
            "title": info["title"],
            "author": info["author"],
            "durationMs": info["durationMs"],
            "thumbnailUrl": info["thumbnailUrl"],
            "videoId": info["id"],
        })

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

    # Direct TikTok Sound / Music extraction (yt-dlp does not download /music/ audio tracks)
    if _is_tiktok_music_url(url):
        info = _fetch_tiktok_music_info(url)
        out_path = temporary_dir / f"{info['id']}.mp3"
        last_err = None
        for play_url in info["playUrls"]:
            try:
                req = urllib.request.Request(
                    play_url,
                    headers={
                        "User-Agent": _MOBILE_UA,
                        "Referer": "https://www.tiktok.com/",
                    },
                )
                with urllib.request.urlopen(req, timeout=30) as resp:
                    data = resp.read()
                if data and len(data) > 0:
                    out_path.write_bytes(data)
                    break
            except Exception as e:
                last_err = e
        if not out_path.is_file() or out_path.stat().st_size == 0:
            raise RuntimeError(f"Failed to download TikTok sound audio: {last_err}")

        return json.dumps({
            "path": str(out_path),
            "title": info["title"],
            "author": info["author"],
            "durationMs": info["durationMs"],
            "thumbnailUrl": info["thumbnailUrl"],
            "videoId": info["id"],
        })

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
