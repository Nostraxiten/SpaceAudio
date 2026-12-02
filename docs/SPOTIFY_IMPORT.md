# Spotify metadata import

Spotify metadata uses Client Credentials when credentials are available, then
falls back to the public song.link API. Put optional credentials in the ignored
`local.properties` file (or environment variables) before building:

```properties
spotifyClientId=...
spotifyClientSecret=...
```

```text
SPOTIFY_CLIENT_ID
SPOTIFY_CLIENT_SECRET
```

The app also works with empty credentials by trying song.link. Spotify client
secrets are embedded in an Android APK and cannot be kept confidential from a
determined APK user; use a dedicated restricted client and rotate it if exposed.
