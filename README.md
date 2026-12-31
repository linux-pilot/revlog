# RevLog

An open source Android app that tracks the service and maintenance of your bike or scooter. It works offline and needs no account.

- **Service plan:** add each free or paid service from your owner's manual, with its km range and time limit. Whichever comes first decides when it is due.
- **Parts and fluids:** engine oil, gear oil, chain, filters, brake fluid and anything else, each with its own interval.
- **Used vehicles:** enter when each job was last done. Anything you don't know stays marked as missing, never guessed.
- **History:** services with cost, workshop, notes and bill photos, plus fuel fill-ups with km per litre.
- **Papers:** insurance, PUC and warranty expiry dates.
- **Reminders:** a daily check, and another after every change you save.
- **Updates:** the GitHub version can update itself from this repository's releases.
- **Backup:** save everything, including bill photos, to a file and restore it later.

## Why the app does not fill in intervals

Service intervals differ by model, model year and country, and there is no free database of them for Indian two-wheelers. A wrong interval can damage an engine or cost someone their warranty, so RevLog lists the usual jobs and leaves the numbers for you to copy from your own manual.

## How due dates work

- Km limits use only readings you enter. Services and fill-ups count as readings.
- Replacing a part also restarts its smaller jobs. After an oil change, the next top-up counts from the change.
- "Due soon" starts at 10% of the interval, up to 500 km or 15 days.
- Km per litre is measured from one full tank to the next.

The rules are in [`domain/`](app/src/main/java/com/revlog/app/domain), with tests based on published TVS, Bajaj and Hero schedules.

## Build

You need JDK 17 or newer and Android SDK platform 37.2. The app runs on Android 8.0 and newer.

```
./gradlew assembleGithubDebug                      # build
./gradlew testGithubDebugUnitTest lintGithubDebug  # tests and checks on your computer
./gradlew connectedGithubDebugAndroidTest          # tests on a connected phone or emulator
```

There are two versions of the app. `github` updates itself. `play` does not, because Google Play updates its own apps and does not allow them to update themselves.

The debug build installs as a separate app, and the on-device tests erase that app's data, not your real garage.

## Releases and updates

1. Set `revlog.githubRepo=owner/name` in `gradle.properties`. Updates stay off while it is empty.
2. Create a signing key once, and keep a safe copy. Android only installs an update that has the same key as the installed app, so **if the key is lost, nobody can update**. Put its details in `keystore.properties`, which Git ignores:

   ```
   storeFile=revlog.jks
   storePassword=...
   keyAlias=...
   keyPassword=...
   ```
3. For each release, raise `versionCode` and `versionName` in `app/build.gradle.kts` and run `./gradlew assembleGithubRelease`.
4. Publish a GitHub release with a tag that matches the version, such as `v0.2.0`, and attach the APK. Drafts and pre-releases are ignored.

The app checks once a day on Wi-Fi, or when someone taps "Check for updates". It checks the file's size, checksum, app name and version before installing. Android asks for permission the first time. If RevLog is not open then, it asks once with a notification, and Settings can install it later. After that, updates on Android 12 and newer can install without asking. Google Play Protect may still stop a file it has not seen before and ask the phone's owner what to do. If they decline, the daily check leaves that version alone, and Settings can still install it.

## Privacy

Your data stays on your phone. There are no ads, trackers or analytics. The GitHub version uses the internet only to ask GitHub for updates, which you can turn off in Settings. The Play version does not ask for internet access.

If Android's own backup is turned on, Android may include RevLog's data, without bill photos, in your Google account backup. Backup files you save yourself are not encrypted.

## Licence

[GNU General Public License v3.0](LICENSE)
