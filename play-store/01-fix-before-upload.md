# 1. Fix before you upload

## Done in version code 11

| Fix | What changed |
|---|---|
| Privacy policy inside the app | Settings > About > Privacy policy shows the full text, even offline. Google accepts a link or the text itself. |
| Saved passwords | Removing a network source now also deletes its saved sign-in details. A source removed with an older version may have left its encrypted details behind; clearing the app's storage removes them. |
| Network prompt | The local network prompt no longer appears when adding a phone folder. Scanning starts only on the network share screen. |
| Version code | Raised from 10 to 11. Raise it again for every later upload. |

If you change the policy, update both `privacy-policy/index.html` and `privacy_policy_sections` in `strings.xml`.

## Strongly recommended

### Remove the data sync foreground service permission
The app declares `FOREGROUND_SERVICE_DATA_SYNC`, which adds a second Play declaration and demo video. The code only uses that service for quick syncs on Android 11 and older, where the permission does not exist.
Removing the permission **and** the `dataSync` service type should avoid the extra declaration. Test a sync on Android 11 or older and on a current version afterwards. If you keep it, use the answer in `03-app-content-answers.md`.

### Ask for the notification permission
`POST_NOTIFICATIONS` is declared, but the app never asks for it. On Android 13 and newer, the "Streaming to video player" notification and its Stop button therefore stay out of the notification shade unless the user turns notifications on. Ask when the user first streams to another player app, with a short reason.

### Add an open source licences screen
The app includes third-party libraries whose licences require notices, and it shows none. Check in particular:

| Library | Licence |
|---|---|
| jcifs-ng | LGPL 2.1. It has conditions beyond a notice, so read it before release. |
| Bouncy Castle | Bouncy Castle Licence (MIT style) |
| AndroidX, Media3, Hilt, Coil | Apache 2.0 |

### Decide about Android backup
Cloud backup is on, so watch history, the library and server addresses can be saved to the user's own Google account. Passwords are excluded. This is allowed and the privacy policy says so. If you would rather keep history on the device, exclude the database in `backup_rules.xml` and `data_extraction_rules.xml`, then update the policy.

### Small polish that reviewers and users will notice
- The Sources list shows raw addresses such as `content://com.android.externalstorage...`. Show a readable folder path instead.
- The Add Source sheet shows a selected folder as `2FLandscapes`. The path needs decoding.
- "1 plays" and "Played 1 times" should be singular.

## Already in good shape

| Check | Result |
|---|---|
| Target API level | 37. Play requires 36 or higher. |
| Play bundle (`.aab`) | Builds, about 13 MB. Users download less than this. |
| Release signing | RSA 2048 key, valid until 2051 |
| Code shrinking | On |
| Broad storage permission | Not used. The user picks folders. |
| Location, camera, contacts, microphone | Not requested |
| Ads and analytics libraries | None |
| Keystore and passwords in Git | Not in the repository history |
