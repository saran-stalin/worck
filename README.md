<p align="center"><img src="docs/logo.png" width="120" alt="Worck logo"></p>

<h1 align="center">Worck</h1>

<p align="center">A free Android work tracker for video editors and designers.<br>Start a task, press End, and know where your day went.</p>

<p align="center"><a href="../../releases/latest/download/Worck.apk"><b>Download for Android</b></a> · <a href="docs/Worck-Guide.pdf"><b>Read the guide</b></a> · <a href="https://www.instagram.com/ssharan.27"><b>Instagram</b></a></p>

<p align="center">
  <img src="docs/screenshots/today.png" width="24%" alt="Today: hours logged and a weekly chart">
  <img src="docs/screenshots/track-a-task.png" width="24%" alt="A running task with an End button">
  <img src="docs/screenshots/upcoming.png" width="24%" alt="Upcoming shoots and edits">
  <img src="docs/screenshots/reports.png" width="24%" alt="Hours per client and per app">
</p>

## Features

- **One-tap tracking.** Save a task to start it, press End to log the time.
- **Client corrections.** Every round of changes is numbered and its hours are counted.
- **A daily limit.** Cross your working hours and the bar on the chart breaks.
- **Shoot reminders.** Alerts 1 week, 2 days and 1 day before, until you confirm.
- **Reports.** Hours per client and per app, by week or month, with CSV sharing.
- **Tanglish greetings and editor jokes.** The dark ones can be turned off.
- **Optional Google Sheet sync.** Your own sheet and your own script.

## Install

1. Download [Worck.apk](../../releases/latest/download/Worck.apk) on a phone with Android 8 or newer.
2. Open the file. If Android asks, allow your browser to install apps.
3. Tap **Install**, then turn that permission off again.

Android warns about apps from outside the Play Store. The [guide](docs/Worck-Guide.pdf) explains each warning, and when to stop.

To update, install the new version over the old one. Uninstalling deletes your log unless you connected a Google Sheet.

## Privacy

- No account, no ads and no tracking.
- Your work stays on your phone unless you connect your own Google Sheet.
- Internet access is used only for that sheet.

## Check your download

SHA-256 of `Worck.apk` version 1.0:

```text
7112704e5afd2e600f40e94de9e63589e499f23a2042598653a122bb05cf55e7
```

## Build it yourself

Worck is written in Kotlin with Jetpack Compose. You need JDK 17 or newer, the Android SDK (API 35) and Gradle 8.10.

```bash
gradle assembleDebug
gradle testDebugUnitTest
```

Release builds are unsigned unless you add your own key in `signing/`. A build signed with a different key cannot update the official app.

| Path | What it holds |
| --- | --- |
| `app/src/main/java/com/worck/app` | The app |
| `app/src/main/res/raw/sheet_script.js` | The Google Sheet script. The app adds a private key on each phone |
| `app/src/test` | Screen, alert and sync tests |

## Help

[Open an issue](../../issues) with your phone model, Android version and what happened. Never post your sheet script, private link or key.

## License

Copyright © 2026 @ssharan.27. The code is public so you can read and check it. Please ask before you reuse or redistribute it.

## Credits

Made by [@ssharan.27](https://www.instagram.com/ssharan.27), built with Claude. Titles use [Montserrat](https://github.com/JulietaUla/Montserrat), under the [SIL Open Font License](licenses/Montserrat-OFL.txt).

Worck is not connected with Google, Adobe, Anthropic, OpenAI or the other companies whose apps it mentions.
