# Publishing RandPlayer on Google Play

Start here. Google's rules were checked on 24 December 2026. They change, so follow Play Console if it says something different.

## What is in this folder

| File | Use it for |
|---|---|
| `01-fix-before-upload.md` | Fixes made before the first upload, and what to keep in mind |
| `02-store-listing.md` | Name, descriptions and release notes to paste |
| `03-app-content-answers.md` | Data safety, content rating and permission answers |
| `04-testing-and-release.md` | The 12-tester rule, tester message and launch |
| `05-project-details.md` | Technical facts, features and signing |
| `privacy-policy/index.html` | Your privacy policy page, ready to host |
| `graphics/` | Icon, feature graphic and 7 phone screenshots |

## Steps

### 1. Create the developer account
- [ ] Sign up at <https://play.google.com/console>. There is a one-time US$25 fee, and you must be 18 or older.
- [ ] Verify your identity, email and an Android phone.
- [ ] Choose personal or organisation carefully. For a personal account, Google shows your **legal name, country and developer email** publicly. If you later earn money from apps, it shows your full address.

### 2. Publish the privacy policy
- [x] Published at <https://profile-mcj130101.vercel.app/privacy/randplayer>. The app links to it under Settings > About > Privacy policy.
- [ ] Open the address in a private browser window to check it.

### 3. Prepare the app
- [x] The required fixes are done in version code 11; version code 12 adds the link to the privacy page.
- [x] The recommended fixes are done in version code 13.
- [ ] Push the code to GitHub before you publish: the licences screen links to it (see `01-fix-before-upload.md`).
- [ ] If you change the app, raise `versionCode` in `app/build.gradle.kts` and run `./gradlew :app:bundleRelease` again.
- [ ] Back up the keystore and its passwords in two places.

### 4. Create the app in Play Console
- [ ] Create app: name, English, App, Free.
- [ ] Accept Play App Signing and let Google generate the signing key.
- [ ] Check that the package name shows as registered for Android developer verification. Google normally does this automatically for new Play apps.

### 5. Fill in the listing and forms
- [ ] Paste the text and upload the graphics using `02-store-listing.md`.
- [ ] Complete every App content section using `03-app-content-answers.md`.
- [ ] Record the short foreground service video.

### 6. Test
- [ ] Upload the bundle to **internal testing** and install it from Play yourself.
- [ ] Read the pre-launch report and fix any crashes.
- [ ] Start **closed testing**. New personal accounts need 12 testers for 14 days in a row.

### 7. Release
- [ ] Apply for production access if your account needs it.
- [ ] Choose countries, create the production release and send it for review.

**Allow about 4 weeks with a new personal account:** time to find testers, the 14-day test, then up to a week or more for review.

## What makes the listing trustworthy

- A real support email that you answer, and a working privacy policy
- Claims that match the app, with limits stated openly
- Few permissions, each explained
- Replies to reviews, and regular fixes

## Google's pages

- [Listing graphics](https://support.google.com/googleplay/android-developer/answer/9866151)
- [Testing rules for new personal accounts](https://support.google.com/googleplay/android-developer/answer/14151465)
- [Data safety](https://support.google.com/googleplay/android-developer/answer/10787469)
- [Foreground services](https://support.google.com/googleplay/android-developer/answer/13392821)
- [Preparing for review](https://support.google.com/googleplay/android-developer/answer/9859455)
- [Metadata policy](https://support.google.com/googleplay/android-developer/answer/9898842)
- [Developer details shown publicly](https://support.google.com/googleplay/android-developer/answer/13628312)
- [Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756)
- [Target API level](https://support.google.com/googleplay/android-developer/answer/11926878)
- [Package name registration](https://support.google.com/googleplay/android-developer/answer/16984799)
