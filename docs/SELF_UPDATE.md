# SpaceAudio self-update publishing

SpaceAudio checks the public GitHub endpoint for the latest release. Publish each
APK as a GitHub Release asset and use the app's integer `versionCode` as the tag:
`v3`, `v4`, and so on. The latest release must contain one `.apk` asset. The
release title and body are shown in the in-app update prompt.

The APK must be signed with the same signing certificate as the installed app.
Android intentionally rejects an update signed by a different key. A sideloaded
debug build therefore only updates from another build signed with the same debug
keystore; production releases should use a stable signing key.

The optional YouTube client hotfix lives at
`config/youtube_clients.json` on the repository's `main` branch. Its `clients`
array is validated against the clients supported by the embedded yt-dlp build.
The app retains the last valid value and has a built-in fallback, so this file
being unavailable never blocks offline operation.
