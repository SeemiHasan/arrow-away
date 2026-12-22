# Arrow Away

A secure, offline Android puzzle game I built with Claude.

The board is full of tangled arrows. Tap one and it slides off the way it points, unless another arrow is in its path, in which case you lose a heart. Clear the board to win.

<p>
  <img src="docs/level-1.png" width="240" alt="Level 1: nine coloured arrows on a light board">
  <img src="docs/level-45.png" width="240" alt="Level 45: seventeen arrows in a diamond shape">
  <img src="docs/level-50-dark.png" width="240" alt="Level 50 in dark mode: twenty-two arrows in a heart shape">
</p>

## Why I made it

I wanted this game on my own phone, and I wanted to learn what building an app with an AI partner is like. I made it with [Claude](https://claude.com), Anthropic's AI model.

**Who did what:** the idea, the goals and the security requirement were mine. Claude wrote the code, the tests and this README, and chose details such as the number of levels and the look.

## What's inside

- **500 levels, no level files.** Each level is generated on the phone from its number, so level 37 is the same for everyone.
- **Every level can be solved.** The generator places arrows in the reverse of a winning order. Taking an arrow away can only open paths, so no legal move can leave you stuck.
- **Plain Java, no third-party code in the app.** The signed app is about 30 KB. JUnit and Robolectric are used for tests only.
- Hearts, hints, a level picker, saved progress, and light and dark themes.

| Where | What |
|---|---|
| [`engine/Levels.java`](app/src/main/java/app/arrowaway/engine/Levels.java) | Level generator |
| [`engine/Board.java`](app/src/main/java/app/arrowaway/engine/Board.java) | Rules of the game |
| [`BoardView.java`](app/src/main/java/app/arrowaway/BoardView.java) | Drawing, touch and animation |
| [`Progress.java`](app/src/main/java/app/arrowaway/Progress.java) | Saved progress |

## Security

The app was designed with the [OWASP MASVS](https://mas.owasp.org/MASVS/) mobile security standard in mind. It has not been independently audited.

| MASVS area | What the app does |
|---|---|
| Storage | Keeps progress in private app storage and turns off backup and device transfer |
| Network | Has no internet permission |
| Platform | Exposes only its launcher screen, ignores the data other apps send it, and ignores taps that pass through another app's overlay |
| Code | Targets a current Android version, checks saved data before using it, and pins the checksum of its build tool |
| Resilience | Release builds are shrunk and not debuggable. Root and tamper detection are left out, because the game holds nothing secret |
| Privacy | Asks for no permissions and collects nothing |

Storing no secrets and having no accounts means the cryptography and authentication areas don't apply.

## Build it

You need JDK 17 or newer and the Android SDK (platform 37).

```sh
./gradlew testDebugUnitTest   # rules, all 500 levels, and touch tests of the real screen
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

To sign a release build, put a `signing.properties` file in the project root with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Git ignores that file and keystores.

## License

[MIT](LICENSE)
