import json
import re
import time
import urllib.request
from pathlib import Path
from urllib.parse import urlparse

import yt_dlp

_MOBILE_UA = (
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) "
    "AppleWebKit/537.36 (KHTML, like Gecko) "
    "Chrome/128.0.0.0 Mobile Safari/537.36"
)

_GENERIC_TITLES = {
    "original sound",
    "sonido original",
    "оригинальный звук",
    "som original",
    "son original",
    "originalton",
    "suara asli",
    "suono originale",
    "tiktok sound",
    "audio",
}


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


def _disambiguate_title(raw_title: str, author: str, music_id: str, item_list: list) -> str:
    """Avoid identical titles for generic TikTok 'original sound' tracks."""
    clean = (raw_title or "").strip()
    if clean.lower() not in _GENERIC_TITLES and len(clean) > 0:
        return clean

    # Try to extract a meaningful description from the first video using this sound
    if isinstance(item_list, list) and item_list:
        first_desc = (item_list[0].get("desc") or "").strip()
        # Strip hashtags and URLs
        first_desc = re.sub(r"#\S+", "", first_desc)
        first_desc = re.sub(r"https?://\S+", "", first_desc).strip(" -|•\n\t")
        if len(first_desc) >= 4:
            short_desc = first_desc[:48].strip()
            return f"{short_desc} ({author})"

    short_id = music_id[-4:] if music_id else ""
    if author and author != "TikTok Creator":
        return f"{author} - Sonido #{short_id}" if short_id else f"{author} - Sonido original"
    return f"TikTok Sound #{short_id}" if short_id else "TikTok Sound"


def _fetch_tiktok_music_info(url: str) -> dict:
    """Fetch TikTok sound metadata + direct playUrl from mobile share page with retries."""
    music_id = _extract_tiktok_music_id(url)
    target_url = (
        f"https://m.tiktok.com/h5/share/music/{music_id}.html"
        if music_id
        else url
    )

    last_err = None
    for attempt in range(3):
        try:
            if attempt > 0:
                time.sleep(1.5 * attempt)

            req = urllib.request.Request(
                target_url,
                headers={
                    "User-Agent": _MOBILE_UA,
                    "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                    "Accept-Language": "es-ES,es;q=0.9,en-US;q=0.8,en;q=0.7",
                },
            )
            with urllib.request.urlopen(req, timeout=20) as resp:
                html = resp.read().decode("utf-8", "ignore")

            m = re.search(
                r'<script id="__UNIVERSAL_DATA_FOR_REHYDRATION__"[^>]*>(.*?)</script>',
                html,
            )
            if not m:
                last_err = RuntimeError("TikTok music page did not contain rehydration data")
                continue

            data = json.loads(m.group(1))
            scope = data.get("__DEFAULT_SCOPE__", {})

            music_state = scope.get("sharing.music.music_state", {})
            item_list = scope.get("sharing.music.music_list_state", {}).get("itemList", [])
            basic = music_state.get("musicInfo", {}).get("basic", {})

            if basic and basic.get("musicPlay", {}).get("playUrl"):
                play_urls = [u for u in basic["musicPlay"]["playUrl"] if u]
                if play_urls:
                    covers = basic.get("coverLarge") or basic.get("coverMedium") or []
                    mid = str(basic.get("id") or music_id or "tiktok_sound")
                    author = (basic.get("authorName") or "TikTok Creator").strip()
                    title = _disambiguate_title(basic.get("title") or "", author, mid, item_list)
                    return {
                        "id": mid,
                        "title": title,
                        "author": author,
                        "durationMs": int(float(basic.get("duration") or 0) * 1000),
                        "thumbnailUrl": covers[0] if isinstance(covers, list) and covers else "",
                        "playUrls": play_urls,
                        "fallbackVideoUrl": None,
                    }

            # Fallback 1: webapp.music-detail structure
            detail = scope.get("webapp.music-detail", {}).get("musicInfo", {})
            music = detail.get("music", {})
            author_obj = detail.get("author", {})
            if music and music.get("playUrl"):
                mid = str(music.get("id") or music_id or "tiktok_sound")
                author = (author_obj.get("nickname") or music.get("authorName") or "TikTok Creator").strip()
                title = _disambiguate_title(music.get("title") or "", author, mid, item_list)
                return {
                    "id": mid,
                    "title": title,
                    "author": author,
                    "durationMs": int(float(music.get("duration") or 0) * 1000),
                    "thumbnailUrl": music.get("coverLarge") or music.get("coverMedium") or "",
                    "playUrls": [music["playUrl"]],
                    "fallbackVideoUrl": None,
                }

            # Fallback 2: extract audio from the first video using this sound via yt-dlp
            if isinstance(item_list, list) and item_list:
                first_item = item_list[0]
                vid_id = first_item.get("id")
                if vid_id:
                    mid = str(music_id or vid_id)
                    author = (basic.get("authorName") or "TikTok Creator").strip()
                    title = _disambiguate_title(basic.get("title") or "", author, mid, item_list)
                    return {
                        "id": mid,
                        "title": title,
                        "author": author,
                        "durationMs": int(float(basic.get("duration") or 0) * 1000),
                        "thumbnailUrl": "",
                        "playUrls": [],
                        "fallbackVideoUrl": f"https://www.tiktok.com/@tiktok/video/{vid_id}",
                    }

            last_err = RuntimeError("Could not find playUrl or fallback video in TikTok music metadata")
        except Exception as e:
            last_err = e

    raise RuntimeError(f"TikTok music fetch failed after retries: {last_err}")


def _build_youtube_options(temporary_dir: Path, player_clients: list, on_progress) -> dict:
    """Build yt-dlp options for YouTube player clients."""
    return {
        "format": "bestaudio[ext=m4a]/bestaudio[ext=webm]/bestaudio/best",
        "outtmpl": str(temporary_dir / "%(id)s.%(ext)s"),
        "noplaylist": True,
        "quiet": True,
        "no_warnings": True,
        "retries": 3,
        "fragment_retries": 3,
        "extractor_args": {
            "youtube": {
                "player_client": player_clients,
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
    """Build yt-dlp options for TikTok videos and other non-YouTube sources."""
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

    # Direct TikTok Sound / Music extraction
    if _is_tiktok_music_url(url):
        info = _fetch_tiktok_music_info(url)
        if info["playUrls"]:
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
            if out_path.is_file() and out_path.stat().st_size > 0:
                return json.dumps({
                    "path": str(out_path),
                    "title": info["title"],
                    "author": info["author"],
                    "durationMs": info["durationMs"],
                    "thumbnailUrl": info["thumbnailUrl"],
                    "videoId": info["id"],
                })
            if not info.get("fallbackVideoUrl"):
                raise RuntimeError(f"Failed to download TikTok sound audio: {last_err}")

        # Fallback: download audio from first video using this sound
        if info.get("fallbackVideoUrl"):
            url = info["fallbackVideoUrl"]

    downloaded_path = None
    info = None

    def on_progress(data):
        nonlocal downloaded_path
        if data.get("status") == "finished":
            downloaded_path = data.get("filename")

    if _is_youtube_url(url):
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
