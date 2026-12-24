# 5. Project details

| | |
|---|---|
| App | RandPlayer |
| Package name | `com.mcj130101.randplayer`. It is permanent once published. |
| Version | 2.1 (code 14) |
| Android versions | 8.0 (API 26) and newer, targeting API 37 |
| Languages | English |
| Price | Free, no ads or purchases |
| Bundle command | `./gradlew :app:bundleRelease` |
| Bundle file | `app/build/outputs/bundle/release/app-release.aab` |
| Upload key fingerprint (SHA-256) | `05:56:2B:F0:A3:8F:AF:4A:8A:7C:59:BE:16:E7:59:CA:23:6B:02:E8:0B:34:19:E6:6E:C3:9A:FB:65:48:92:E1` |

## What it does

RandPlayer indexes videos in folders the user picks and on SMB network shares, then plays a random one on request.

| Area | Features |
|---|---|
| Random play | Uniform, weighted, smart shuffle and random folder modes. Filters for liked, unwatched and chosen sources. |
| Ways to roll | Home button, shake, widget, app shortcut, Quick Settings tile |
| Sources | Device folders through Android's folder picker, and SMB shares with network discovery |
| Player | Gestures, seek preview, subtitles, audio tracks, speed 0.1x to 4x, volume boost, sleep timer, lock, queue, picture-in-picture, mini player, background playback |
| Network streaming | Parallel read-ahead, disk cache, reconnection after Wi-Fi drops |
| Library | Folder explorer, likes, history, resume, statistics, list and grid views |
| Personalisation | Light, dark and pure black themes, dynamic and accent colours, button selection |
| Data | Automatic sync, backup and restore |

File types it looks for: mp4, mkv, avi, mov, webm, m4v, mpeg, mpg, ts, m2ts, 3gp, flv and wmv. Whether a file plays depends on its codecs and the device.

## How it is built

Kotlin and Jetpack Compose, Media3 ExoPlayer, Room, DataStore, WorkManager, Hilt, Coil, Glance, jcifs-ng and Bouncy Castle.

## Security

- Network passwords are encrypted with AES-256-GCM, using a key in the Android Keystore.
- Passwords are excluded from backup files and Android backup.
- With "Secure network streaming" on (the default), other player apps get a private link on the same device instead of one containing the password.

## Protect the signing key

The keystore and `keystore.properties` are deliberately not in Git, so your computer may hold the only copy. **Back up both now**, in two safe places such as a password manager and an encrypted drive. If you lose the upload key after joining Play App Signing, you can ask Google for a reset.
