import json
import re
import time
import urllib.request
import urllib.parse
from pathlib import Path
from urllib.parse import urlparse

import yt_dlp


def warmup() -> str:
    """
    Pre-load the Python runtime and yt-dlp extractor registry so the first
    real download does not pay the cold-start penalty.

    Called from SpaceAudioApplication.onCreate() in a background coroutine.
    Returns "ok" on success or an error message (never raises).
    """
    try:
        # Instantiating YoutubeDL loads ALL extractors into memory.
        # Using skip_download + quiet so it does nothing visible.
        with yt_dlp.YoutubeDL({"quiet": True, "no_warnings": True, "skip_download": True}):
            pass
        return "ok"
    except Exception as e:
        return f"warmup error: {e}"

_MOBILE_UA = (
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) "
    "AppleWebKit/537.36 (KHTML, like Gecko) "
    "Chrome/128.0.0.0 Mobile Safari/537.36"
)

# Extra desktop UA — TikTok sometimes serves different data per UA
_DESKTOP_UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
    "AppleWebKit/537.36 (KHTML, like Gecko) "
    "Chrome/128.0.0.0 Safari/537.36"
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


def _http_get_html(url: str, ua: str, timeout: int = 20) -> str:
    """Simple HTTP GET returning decoded HTML. Raises on error."""
    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": ua,
            "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language": "es-ES,es;q=0.9,en-US;q=0.8,en;q=0.7",
            "Referer": "https://www.tiktok.com/",
        },
    )
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return resp.read().decode("utf-8", "ignore")


def _parse_rehydration_playurl(html: str, music_id: str, item_list_fallback: list | None = None) -> dict | None:
    """
    Try to extract playUrl from __UNIVERSAL_DATA_FOR_REHYDRATION__ script tag.
    Returns a result dict or None if not found.
    """
    m = re.search(
        r'<script id="__UNIVERSAL_DATA_FOR_REHYDRATION__"[^>]*>(.*?)</script>',
        html,
        re.DOTALL,
    )
    if not m:
        return None

    try:
        data = json.loads(m.group(1))
    except Exception:
        return None

    scope = data.get("__DEFAULT_SCOPE__", {})
    item_list = scope.get("sharing.music.music_list_state", {}).get("itemList", [])
    if item_list_fallback and not item_list:
        item_list = item_list_fallback

    # Strategy A: sharing.music.music_state
    music_state = scope.get("sharing.music.music_state", {})
    basic = music_state.get("musicInfo", {}).get("basic", {})
    if basic:
        play_urls = [u for u in (basic.get("musicPlay") or {}).get("playUrl", []) if u]
        if play_urls:
            covers = basic.get("coverLarge") or basic.get("coverMedium") or []
            mid = str(basic.get("id") or music_id or "tiktok_sound")
            author = (basic.get("authorName") or "TikTok Creator").strip()
            title = _disambiguate_title(basic.get("title") or "", author, mid, item_list)
            return {
                "id": mid, "title": title, "author": author,
                "durationMs": int(float(basic.get("duration") or 0) * 1000),
                "thumbnailUrl": covers[0] if isinstance(covers, list) and covers else "",
                "playUrls": play_urls, "fallbackVideoUrl": None,
            }

    # Strategy B: webapp.music-detail
    detail = scope.get("webapp.music-detail", {}).get("musicInfo", {})
    music = detail.get("music", {})
    author_obj = detail.get("author", {})
    if music and music.get("playUrl"):
        mid = str(music.get("id") or music_id or "tiktok_sound")
        author = (author_obj.get("nickname") or music.get("authorName") or "TikTok Creator").strip()
        title = _disambiguate_title(music.get("title") or "", author, mid, item_list)
        return {
            "id": mid, "title": title, "author": author,
            "durationMs": int(float(music.get("duration") or 0) * 1000),
            "thumbnailUrl": music.get("coverLarge") or music.get("coverMedium") or "",
            "playUrls": [music["playUrl"]], "fallbackVideoUrl": None,
        }

    # Strategy C: use first video in the item list as yt-dlp fallback
    if isinstance(item_list, list) and item_list:
        first_item = item_list[0]
        vid_id = first_item.get("id")
        if vid_id:
            mid = str(music_id or vid_id)
            author = (basic.get("authorName") or "TikTok Creator").strip()
            title = _disambiguate_title(basic.get("title") or "", author, mid, item_list)
            return {
                "id": mid, "title": title, "author": author,
                "durationMs": int(float(basic.get("duration") or 0) * 1000),
                "thumbnailUrl": "",
                "playUrls": [],
                "fallbackVideoUrl": f"https://www.tiktok.com/@tiktok/video/{vid_id}",
            }

    return None


def _fetch_tiktok_music_info(url: str) -> dict:
    """
    Fetch TikTok sound metadata + direct playUrl using 4 cascading strategies:
    1. Mobile UA → __UNIVERSAL_DATA_FOR_REHYDRATION__
    2. Desktop UA → same script (sometimes different data)
    3. TikTok internal API (seo/h5/detail/music)
    4. yt-dlp on the /music/ www URL as last resort
    If all fail, raise RuntimeError.
    """
    music_id = _extract_tiktok_music_id(url)
    h5_url = (
        f"https://m.tiktok.com/h5/share/music/{music_id}.html"
        if music_id
        else url
    )
    # Also build the canonical www URL for strategy 4
    www_url = f"https://www.tiktok.com/music/x-{music_id}" if music_id else url

    last_err = None

    # ── Strategy 1: Mobile UA + rehydration ───────────────────────────────
    for attempt in range(3):
        try:
            if attempt > 0:
                time.sleep(1.5 * attempt)
            html = _http_get_html(h5_url, _MOBILE_UA)
            result = _parse_rehydration_playurl(html, music_id or "")
            if result:
                return result
            last_err = RuntimeError("No playUrl in mobile rehydration data")
        except Exception as e:
            last_err = e

    # ── Strategy 2: Desktop UA (different CDN path) ───────────────────────
    try:
        html = _http_get_html(h5_url, _DESKTOP_UA)
        result = _parse_rehydration_playurl(html, music_id or "")
        if result:
            return result
    except Exception as e:
        last_err = e

    # ── Strategy 3: TikTok internal API ──────────────────────────────────
    if music_id:
        try:
            api_url = (
                f"https://www.tiktok.com/api/music/detail/"
                f"?musicId={music_id}&aid=1988&app_language=es&app_name=tiktok_web"
            )
            req = urllib.request.Request(
                api_url,
                headers={
                    "User-Agent": _DESKTOP_UA,
                    "Referer": "https://www.tiktok.com/",
                    "Accept": "application/json, text/plain, */*",
                },
            )
            with urllib.request.urlopen(req, timeout=15) as resp:
                api_data = json.loads(resp.read().decode("utf-8", "ignore"))

            music_info = api_data.get("musicInfo", {})
            music_obj = music_info.get("music", {})
            author_obj = music_info.get("author", {})
            play_url = music_obj.get("playUrl") or music_obj.get("playUrl_2")
            if play_url:
                mid = str(music_obj.get("id") or music_id)
                author = (author_obj.get("nickname") or music_obj.get("authorName") or "TikTok Creator").strip()
                title = _disambiguate_title(music_obj.get("title") or "", author, mid, [])
                return {
                    "id": mid, "title": title, "author": author,
                    "durationMs": int(float(music_obj.get("duration") or 0) * 1000),
                    "thumbnailUrl": music_obj.get("coverLarge") or music_obj.get("coverMedium") or "",
                    "playUrls": [play_url], "fallbackVideoUrl": None,
                }
        except Exception as e:
            last_err = e

    # ── Strategy 4: yt-dlp on www /music/ URL ────────────────────────────
    if music_id:
        try:
            opts = {
                "format": "bestaudio/best",
                "quiet": True,
                "no_warnings": True,
                "skip_download": True,
                "http_headers": {"User-Agent": _MOBILE_UA},
            }
            with yt_dlp.YoutubeDL(opts) as ydl:
                info = ydl.extract_info(www_url, download=False) or {}
            # yt-dlp on /music/ URLs returns a playlist of videos using that sound
            entries = info.get("entries") or ([info] if info.get("url") else [])
            if entries:
                entry = entries[0]
                # We can't get a direct mp3 URL this way — use as fallback video
                vid_url = entry.get("webpage_url") or entry.get("url") or ""
                if vid_url:
                    mid = str(music_id)
                    author = (entry.get("uploader") or entry.get("creator") or "TikTok Creator").strip()
                    title = _disambiguate_title(
                        entry.get("track") or entry.get("title") or "", author, mid, []
                    )
                    return {
                        "id": mid, "title": title, "author": author,
                        "durationMs": int(float(entry.get("duration") or 0) * 1000),
                        "thumbnailUrl": entry.get("thumbnail") or "",
                        "playUrls": [],
                        "fallbackVideoUrl": vid_url,
                    }
        except Exception as e:
            last_err = e

    raise RuntimeError(f"TikTok music fetch failed after all strategies: {last_err}")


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
        # A previous client attempt may have left a partial segment behind.
        # Do not let yt-dlp resume that stale file across client fallbacks.
        "continuedl": False,
        "overwrites": True,
        "nopart": True,
        "extractor_args": {
            "youtube": {
                "player_client": player_clients,
            }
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


def _validated_player_clients(player_clients):
    defaults = ["ios", "mweb", "web_creator", "android_creator", "android_vr", "android"]
    allowed = set(defaults)
    if not isinstance(player_clients, (list, tuple)):
        return defaults
    clients = []
    for client in player_clients:
        if isinstance(client, str) and client.strip().lower() in allowed:
            name = client.strip().lower()
            if name not in clients:
                clients.append(name)
    return clients or defaults


def _youtube_client_strategies(player_clients):
    clients = _validated_player_clients(player_clients)
    strategies = [[client] for client in clients]
    strategies.extend([clients[:i] for i in range(2, len(clients) + 1)])
    # Keep one deterministic fallback even when a remote config omits a client.
    strategies.append(["ios", "mweb"])
    unique = []
    seen = set()
    for strategy in strategies:
        key = tuple(strategy)
        if key and key not in seen:
            seen.add(key)
            unique.append(strategy)
    return unique


def analyze_url(url: str, player_clients=None) -> str:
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
                "player_client": _validated_player_clients(player_clients),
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


def search_youtube(query: str, player_clients=None, limit: int = 5, cancel_token=None) -> str:
    """Return a small flat set of YouTube candidates for metadata matching."""
    clean_query = (query or "").strip()
    if not clean_query:
        return "[]"
    result_limit = max(1, min(int(limit or 5), 5))
    clients = _validated_player_clients(player_clients)
    options = {
        "quiet": True,
        "no_warnings": True,
        "skip_download": True,
        "socket_timeout": 8,
        "extract_flat": "in_playlist",
        "playlistend": result_limit,
        "noplaylist": False,
        "extractor_args": {"youtube": {"player_client": clients}},
    }
    with yt_dlp.YoutubeDL(options) as downloader:
        info = downloader.extract_info("ytsearch" + str(result_limit) + ":" + clean_query, download=False) or {}
    if cancel_token is not None and cancel_token.get():
        return "[]"
    candidates = []
    for entry in (info.get("entries") or [])[:result_limit]:
        if not entry:
            continue
        video_id = str(entry.get("id") or "")
        webpage_url = entry.get("webpage_url") or ("https://www.youtube.com/watch?v=" + video_id if video_id else "")
        if not webpage_url or not _is_youtube_url(webpage_url):
            continue
        candidates.append({
            "id": video_id,
            "url": webpage_url,
            "title": entry.get("track") or entry.get("title") or "",
            "artist": entry.get("artist") or entry.get("uploader") or entry.get("channel") or "",
            "durationMs": int(float(entry.get("duration") or 0) * 1000),
            "uploader": entry.get("uploader") or entry.get("channel") or "",
            "thumbnailUrl": entry.get("thumbnail") or "",
        })
    return json.dumps(candidates)


def extract_youtube_playlist(url: str, player_clients=None, limit: int = 200, cancel_token=None) -> str:
    """Extract flat entries (url, title, thumbnail, author, durationMs) from a YouTube playlist URL."""
    clean_url = (url or "").strip()
    if not clean_url:
        raise ValueError("Empty playlist URL")
    result_limit = max(1, min(int(limit or 200), 300))
    clients = _validated_player_clients(player_clients)
    options = {
        "quiet": True,
        "no_warnings": True,
        "skip_download": True,
        "ignoreerrors": True,
        "socket_timeout": 15,
        "extract_flat": "in_playlist",
        "playlistend": result_limit,
        "noplaylist": False,
        "extractor_args": {"youtube": {"player_client": clients}},
    }
    with yt_dlp.YoutubeDL(options) as downloader:
        info = downloader.extract_info(clean_url, download=False) or {}
    if cancel_token is not None and cancel_token.get():
        raise RuntimeError("Búsqueda cancelada por el usuario")

    items = []
    seen_ids = set()
    for entry in (info.get("entries") or [])[:result_limit]:
        if cancel_token is not None and cancel_token.get():
            raise RuntimeError("Búsqueda cancelada por el usuario")
        if not entry or not isinstance(entry, dict):
            continue
        raw_id = str(entry.get("id") or "").strip()
        raw_url = str(entry.get("webpage_url") or entry.get("url") or "").strip()
        video_id = raw_id
        if not video_id and "v=" in raw_url:
            video_id = raw_url.split("v=", 1)[1].split("&", 1)[0].strip()
        if not video_id or len(video_id) != 11 or video_id in seen_ids:
            continue

        title = (entry.get("track") or entry.get("title") or "").strip()
        if title in ("[Private video]", "[Deleted video]"):
            continue
        seen_ids.add(video_id)

        watch_url = f"https://www.youtube.com/watch?v={video_id}"
        thumbs = entry.get("thumbnails") or []
        thumb_url = (
            entry.get("thumbnail")
            or (thumbs[-1].get("url") if isinstance(thumbs, list) and thumbs and isinstance(thumbs[-1], dict) else "")
            or f"https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"
        )
        author = (
            entry.get("artist")
            or entry.get("uploader")
            or entry.get("channel")
            or info.get("uploader")
            or info.get("channel")
            or "YouTube"
        ).strip()
        items.append({
            "id": video_id,
            "url": watch_url,
            "title": title or f"YouTube Audio ({video_id})",
            "author": author,
            "durationMs": int(float(entry.get("duration") or 0) * 1000),
            "thumbnailUrl": thumb_url,
        })

    if not items:
        raise RuntimeError("No se encontraron vídeos disponibles en esta lista de YouTube.")

    result = {
        "title": (info.get("title") or "Lista de YouTube").strip(),
        "author": (info.get("uploader") or info.get("channel") or "YouTube").strip(),
        "playlistUrl": clean_url,
        "items": items,
    }
    return json.dumps(result)


def download_audio(url: str, output_dir: str, player_clients=None, cancel_token=None) -> str:
    def check_cancelled():
        if cancel_token is not None and cancel_token.get():
            raise RuntimeError("Descarga cancelada por el usuario")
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
        check_cancelled()
        if data.get("status") == "finished":
            downloaded_path = data.get("filename")

    if _is_youtube_url(url):
        strategies = [
            _build_youtube_options(temporary_dir, clients, on_progress)
            for clients in _youtube_client_strategies(player_clients)
        ]
    else:
        strategies = [_build_generic_options(temporary_dir, on_progress)]

    last_error = None
    for opts in strategies:
        try:
            check_cancelled()
            downloaded_path = None
            with yt_dlp.YoutubeDL(opts) as downloader:
                info = downloader.extract_info(url, download=True)
                if downloaded_path is None and info is not None:
                    downloaded_path = downloader.prepare_filename(info)
            if downloaded_path and Path(downloaded_path).is_file() and Path(downloaded_path).stat().st_size > 0:
                break
        except Exception as e:
            if cancel_token is not None and cancel_token.get():
                raise RuntimeError("Descarga cancelada por el usuario")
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
