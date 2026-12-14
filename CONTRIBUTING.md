# Contributing to Face Mouse

Thanks for taking the time to contribute. This project is a small, dependency-light Android app, so the rules are short.

## Ways to help

* **Real-device reports** — the most valuable thing you can send. Include your phone model, Android version, and the numbers the **Test** tab shows (mouth ratio when closed and when open, click count) because the threshold has to suit different camera distances.
* **Bug reports** — use the issue template; a screen recording or a logcat excerpt helps.
* **Pull requests** — bug fixes, English UI strings, accessibility-service edge cases, and documentation improvements are all welcome.
* **Translations** — `README.md` is English, `README.ko.md` is Korean; other languages are welcome as `README.<lang>.md`.

Please do **not** open a pull request that adds analytics, ads, crash reporting, or any new network permission. The “zero internet permission” property is the point of the app.

## Development setup

1. Install **JDK 17** and the **Android SDK** platform 36 (Android Studio Ladybug or newer works).
2. Clone and build:

   ```bash
   git clone https://github.com/netgamer/face-mouse.git
   cd face-mouse
   ./build-apk.sh test    # JVM unit tests (99 tests)
   ./build-apk.sh         # tests + debug APK
   ```

3. Open the folder in Android Studio, or use the Gradle wrapper directly (`./gradlew :assembleDebug`).

## Ground rules for code

* **Keep `core/` pure Java.** Everything in `app/src/main/java/com/netgamer/facemouse/core/` must stay free of Android APIs so it can be unit-tested on the JVM. New signal-processing or gesture logic belongs there, with tests.
* **Add tests with behaviour changes.** Filter, pipeline, and detector changes need a unit test that fails before the change. UI changes should keep the Robolectric render tests green — they write PNGs to `build/preview/` so you can look at the result.
* **No new runtime dependency** without an issue that explains why the platform or an existing dependency cannot do the job.
* **No secrets, ever.** Never commit a keystore, `local.properties`, or signing passwords. Signing is read from environment variables (see README).
* Style: 4 spaces, Java 8 language level, no wildcard imports. Code comments in the existing files are Korean; English comments in new code are fine.
* Run `./build-apk.sh test` before pushing; CI runs the same command.

## Commit and pull request flow

1. Fork, then create a branch: `git checkout -b fix/mouth-threshold-jitter`.
2. Keep commits focused; describe the *behaviour* that changes, not just the files.
3. Open the pull request against `main` and fill in the template.
4. CI must be green (unit tests + debug build). A maintainer will review, possibly asking for the device numbers above.

## Reporting security or privacy issues

If you find a way for the app to touch the network, read screen content, or leak camera data, please **do not** open a public issue first — contact the maintainer privately through GitHub ([@netgamer](https://github.com/netgamer)).

## License

By contributing you agree that your contribution is licensed under the [MIT License](LICENSE).
