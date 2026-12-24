# 3. App content: answers for each form

Play Console: **Monitor and improve > Policy and programs > App content**. You make these declarations as the developer, so read each one before you submit. If the app changes, update them.

| Section | Answer |
|---|---|
| Privacy policy | The public HTTPS address of your policy page |
| Ads | No, the app does not contain ads |
| App access | All functionality is available without special access |
| Target audience | 18 and over is the simplest choice. Add 13 to 17 only if you want to. Do not select under 13, which brings in the Families policy. |
| News, health, financial or government app | No |

If the form asks for review notes, use this:

> No account is needed. To test, open Sources, add a source, and choose a device folder that contains any video. Then tap the dice on Home. Network (SMB) sources are optional and need a file share on the same local network.

## Data safety

| Question | Suggested answer |
|---|---|
| Does your app collect or share any of the required user data types? | **No** |

**Why:** the app has no developer server, analytics or ads. Library, history and settings stay in the app's private storage.

**One judgement call:** Google defines "collect" as sending data off the device. RandPlayer signs in to a file server the user chooses and runs themselves. Neither you nor a third party working for you receives that data, so "No" is a reasonable answer, but Google's page doesn't address this case directly. Read the current definitions before you submit. The form must be completed even when the answer is No.

Don't claim "Data is encrypted in transit". SMB encryption depends on the user's server.

## Content rating

Fill in the IARC questionnaire with your support email. Suggested answers:

| Topic | Answer |
|---|---|
| Category | Utility, or "all other app types" |
| Violence, sexual content, language, drugs, gambling | No. The app supplies no content, and the dice involves no betting. |
| Users can interact or share content with each other | No |
| Shares location, or sells digital goods | No |
| Web browser or search engine | No |

## Foreground services

### Media playback: required

| Field | Text to paste |
|---|---|
| Use case | Media playback |
| Description | The user starts a video. Playback can continue in the background with media controls in the notification, if the user turned on background playback. The service also keeps a user-started network video streaming to the video player app the user chose. |
| If deferred or interrupted | Playback would stop or fail to start straight after the user pressed play, so the app's main feature would not work. |
| Video | Link to an unlisted YouTube video, or another link reviewers can open without signing in |

Record this in about 30 seconds: open RandPlayer, turn on Background playback, start a video, press Home, pull down the notification shade and use the pause and play controls.

### Data sync: only if you keep the permission

`01-fix-before-upload.md` explains why removing it is better.

| Field | Text to paste |
|---|---|
| Use case | Network transfer: upload or download |
| Description | When the user starts a library sync, the app reads the file list of the folders and network shares the user added. A notification shows while it runs on older Android versions. |
| If deferred or interrupted | The library would be out of date and new videos would not be available to play. |
| Video | Show the user starting a sync themselves |

## Permissions in the release build

None of these is on the short list, such as SMS and call log, that Google names as needing the separate permissions form. Play Console tells you after the upload if it wants more.

| Permission | Why |
|---|---|
| INTERNET, ACCESS_NETWORK_STATE, ACCESS_WIFI_STATE | Reach SMB shares and check the connection |
| NEARBY_WIFI_DEVICES (marked never for location), ACCESS_LOCAL_NETWORK | Find and connect to shares on the local network |
| FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PLAYBACK | Playback and streaming |
| FOREGROUND_SERVICE_DATA_SYNC | Library sync on older Android versions |
| POST_NOTIFICATIONS | Sync and streaming notifications |
| WAKE_LOCK, RECEIVE_BOOT_COMPLETED | Keep playing, and restore the sync schedule after a restart |

NEARBY_WIFI_DEVICES and ACCESS_LOCAL_NETWORK are asked for only on the network share screen.
