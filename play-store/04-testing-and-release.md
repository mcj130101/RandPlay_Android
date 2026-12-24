# 4. Testing and release

## Does the 14-day test apply to you?

| Your developer account | Requirement |
|---|---|
| Personal, created after 13 November 2023 | A closed test with **at least 12 testers opted in for 14 days in a row** before you can apply for production |
| Personal and older, or an organisation | No such requirement, but a short test is still wise |

A tester who leaves before 14 days does not count, so invite 15 to 20 people. Use real testers who will open the app, because Google can ask for more testing if engagement is low.

## Message for testers

```
Hi! I'm testing RandPlayer, an Android app that rolls a dice and plays a random video from your own collection.

1. Send me the Google account email you use on your phone.
2. Open the opt-in link I send you and tap "Become a tester".
3. Install RandPlayer from Google Play and stay opted in for at least 14 days.
4. Please use it a few times a week and tell me what breaks or confuses you.

It has no ads, no account and no tracking.
```

## What testers should try

- [ ] Add a phone folder and roll the dice
- [ ] Add a network share, play from it, then turn Wi-Fi off and on
- [ ] Each random mode, and the liked and unwatched filters
- [ ] Gestures, subtitles, audio tracks and speed
- [ ] Back button with "Mini player when going back" on, then off
- [ ] Picture-in-picture and background playback
- [ ] Widget, Quick Settings tile and shake
- [ ] Back up, reinstall and restore
- [ ] An older phone (Android 8 to 11), a recent phone and a tablet

## Keep notes for the production application

Google asks for these when you apply, so collect them during the test:

| Google asks about | Write down |
|---|---|
| Your closed test | How you found testers, which features they used, how they sent feedback and what they said |
| Your app | Who it is for, what makes it useful, and expected installs in the first year |
| Readiness | What you changed because of feedback, and why you consider it ready |

Answer truthfully and specifically. Review usually takes seven days or less, but can take longer.

## Moving from your own copy to the Play version

Google signs the app it delivers with its own key, so the copy you installed by hand will most likely not update from Play. Before you uninstall it, use **Settings > Data > Back up**, then install from Play and restore. Network passwords must be entered again.

## After launch

- Start production at a partial rollout if Play Console offers it, then increase it as crash reports stay clean.
- Check **Android vitals** for crashes and freezes, and reply to reviews.
- Raise the version code and write release notes for every update.
- Raise the target API level every year. Google has announced API 37 from August 2027, which the app already meets.
