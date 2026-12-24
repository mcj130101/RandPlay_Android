# 1. Fix before you upload

## Done in version code 11

| Fix | What changed |
|---|---|
| Privacy policy inside the app | Settings > About > Privacy policy shows the full text, even offline. Google accepts a link or the text itself. |
| Saved passwords | Removing a network source now also deletes its saved sign-in details. A source removed with an older version may have left its encrypted details behind; clearing the app's storage removes them. |
| Network prompt | The local network prompt no longer appears when adding a phone folder. Scanning starts only on the network share screen. |
| Version code | Raised from 10 to 11. Raise it again for every later upload. |

If you change the policy, update both `privacy-policy/index.html` and `privacy_policy_sections` in `strings.xml`.

## Done in version code 12

The privacy policy in the app links to the published page.

## Done in version code 13

| Fix | What changed |
|---|---|
| Data sync foreground service | Permission and service type are gone, so Play needs no second declaration or video. Android 11 and older still sync with a short notification; newer versions never used it. |
| Notification permission | Asked once, with the reason, when a network video first goes to another player app from inside RandPlayer. The video plays whatever the answer is. A roll from the widget, tile or shortcut doesn't ask. |
| Open source licences | Settings > About > Open source licences. The text is in `app/src/main/assets/licences.txt`; add to it when you add a library. |
| Folder names | Sources, the source page, the Add Source sheet and scan messages show `Internal storage/Movies/Landscapes` instead of the raw address. |
| Singular counts | "1 play" and "Played once". |

### Decided: Android backup stays on
It lets people keep their likes and history on a new phone. Passwords are excluded, and the published privacy policy says so. To turn it off later, exclude the database in `backup_rules.xml` and `data_extraction_rules.xml` and change the policy in all three places.

### jcifs-ng and the LGPL
Its licence asks that people can swap the library for their own version. The licences screen names the library, includes the licence and links to this app's source on GitHub. **Keep that repository public and push the code of every version you publish.** If you want closed source later, replace jcifs-ng or get legal advice first.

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
