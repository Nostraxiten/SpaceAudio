# SpaceAudio

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Platform" />
  <img src="https://img.shields.io/badge/Language-Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Language" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Playback-Media3%20ExoPlayer-FF6F00?style=for-the-badge&logo=googleplay&logoColor=white" alt="Media3" />
  <img src="https://img.shields.io/badge/Database-Room-009688?style=for-the-badge&logo=sqlite&logoColor=white" alt="Room" />
  <img src="https://img.shields.io/badge/Min%20SDK-26%20(Android%208.0)-lightgrey?style=for-the-badge" alt="Minimum Android version" />
  <img src="https://img.shields.io/badge/Target%20SDK-35%20(Android%2015)-blue?style=for-the-badge" alt="Target Android version" />
</p>

SpaceAudio is an offline-first Android music player and local library. Import audio from supported links, organize it into folders and playlists, and play it locally with a queue, notification controls, and a customizable interface.

Spotify links are used to read track metadata and find matching YouTube uploads. Audio is obtained from the YouTube result chosen by the user; SpaceAudio does not stream or download audio from Spotify.

## Features

### Import and download

- Import supported YouTube, TikTok, and direct audio URLs, individually or as a list.
- Paste multiple URLs inside the app. Incomplete lists are saved as drafts and can be restored later.
- Preview and edit track metadata before saving. Failed list items are kept separate for retry.
- Stop an active search or download.
- Resolve a Spotify track to up to five YouTube candidates. Compare each result's title, uploader, duration, and thumbnail, then choose which one to download.
- Match Spotify metadata primarily by track title and duration. Artist information is used as a secondary signal.
- Convert supported downloads to MP3, add metadata tags, and save them in the local library.
- Import audio files from device storage and update track artwork manually.

### Playback

- Play local tracks offline with AndroidX Media3 / ExoPlayer and a media session.
- Use a persistent notification and Android lock-screen controls.
- Control the queue, repeat mode, playback speed, and shuffle. Shuffle keeps navigation history so the previous action returns to the track played before it.
- Set a sleep timer by duration or stop after the current track.
- Configure a crossfade between one and ten seconds, or turn it off.
- Reorder tracks in the queue and switch between the full player and mini-player.

### Library and playlists

- Organize tracks into folders, favorites, and playlists.
- Search and sort the library; select multiple tracks to move, delete, favorite, or add to a playlist at once.
- Keep track of play counts and recently played music.
- Export and restore the local library and its files with ZIP backups.

### Profiles and appearance

- Create a local profile with a name, username, description, avatar, banner, and pinned tracks.
- Choose a light or dark appearance, background gradients, accent and profile colors, player visualizer, and mini-player options.
- Enable the optional **Black and White** theme for a pure black background with monochrome text and borders.
- Application text uses black or white for contrast; custom profile text colors are not available.
- All profile settings and artwork remain local to the device and are included in app backups.

### Settings and updates

- Configure update checks and choose whether to check on every app launch or every 24 hours.
- Review local library storage and open backup management.
- Find developer diagnostics and refresh the YouTube extractor client configuration.
- Install app updates published as APK assets in GitHub Releases. Updates must be signed with the same certificate as the installed app.

## How audio import works

```text
URL or Spotify track link
          │
          ├── YouTube / TikTok / direct audio ──► source provider
          │
          └── Spotify ──► metadata lookup ──► YouTube candidates ──► user selection
                                                                  │
                                                                  ▼
                                                      yt-dlp download pipeline
                                                                  │
                                                     stream fallback when available
                                                                  │
                                                                  ▼
                                                    MP3 conversion and metadata tags
                                                                  │
                                                app storage + Room library database
```

The YouTube search preview shows the selected upload's own thumbnail and channel. Spotify's cover art is kept as source metadata only when the chosen upload has no usable thumbnail.

## Technology

| Area | Technologies |
|---|---|
| App and UI | Kotlin, Jetpack Compose, Material 3 |
| Playback | AndroidX Media3 / ExoPlayer, MediaSession |
| Audio import | Chaquopy, Python, yt-dlp, OkHttp, FFmpegKit Audio |
| Local data | Room, SQLite, DataStore Preferences, app-private file storage |
| Images | Coil Compose |
| Async work | Kotlin Coroutines, StateFlow |

The project also includes unit tests for YouTube match scoring, update logic, and crossfade calculations.

## Build from source

### Requirements

- Android SDK 35 and JDK 17.
- Python 3.14 for the Chaquopy build configured in `app/build.gradle.kts`.
- An Android-compatible NDK for the configured `arm64-v8a` and `x86_64` ABIs.

Chaquopy's `buildPython(...)` path in `app/build.gradle.kts` points to the build machine's Python installation. Update that path for your environment before building if necessary.

Spotify API credentials are optional. To use the Spotify Client Credentials lookup, add them to the ignored `local.properties` file:

```properties
spotifyClientId=your-client-id
spotifyClientSecret=your-client-secret
```

Alternatively, set `SPOTIFY_CLIENT_ID` and `SPOTIFY_CLIENT_SECRET` in the build environment. Without credentials, SpaceAudio tries song.link for Spotify metadata. Secrets embedded in an APK can be extracted, so use a restricted client. See [Spotify import notes](docs/SPOTIFY_IMPORT.md).

### Build the debug APK

On Windows:

```powershell
.\gradlew.bat :app:assembleDebug
```

On macOS or Linux:

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/SpaceAudio.apk`.

## Project layout

```text
app/src/main/java/com/spaceaudio/app/
├── core/       # Audio sources, Spotify matching, YouTube clients, updates
├── data/       # Room repositories, settings, local files, ZIP backups
├── player/     # Playback controller, state, and media service
└── ui/         # Compose screens, components, and theme
app/src/main/python/          # yt-dlp integration
app/src/test/                 # Unit tests
config/                       # Remote-refreshable YouTube client defaults
docs/                         # Import and self-update notes
```

## Permissions

Depending on Android version and the feature used, the app requests network access, media playback foreground-service and notification permissions, and permission to install downloaded APK updates. Audio downloads and profile data are kept in app-managed local storage.

## License

MIT. See [LICENSE](LICENSE).
