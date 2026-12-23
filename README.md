# Arrow Away

A secure, offline Android puzzle game I built with Claude.

Arrows are tangled together on a flat board, or wrapped around a solid 3D shape you can turn with a finger. Tap one and it flies off the way it points, unless another arrow is in its path, in which case you lose a heart. Clear them all to win.

<p>
  <img src="docs/flat-level-1.png" width="200" alt="Flat level 1: eight arrows on a small board">
  <img src="docs/flat-level-45.png" width="200" alt="Flat level 45: forty tangled arrows in a diamond outline">
  <img src="docs/arch.png" width="200" alt="3D level 9: arrows on the faces of an arch, one of them flying off">
  <img src="docs/castle.png" width="200" alt="3D level 35: a castle covered in arrows, in dark mode">
</p>

## Why I made it

I wanted this game on my own phone, and I wanted to learn what building an app with an AI partner is like. I made it with [Claude](https://claude.com), Anthropic's AI model.

**Who did what:** the idea, the goals and the security requirement were mine. Claude wrote the code, the tests and this README, and chose details such as the number of levels and the look. Harder levels and the 3D mode were my idea too. The 3D mode is modelled on how arrow puzzles on Google Play work, with its own code, art, shapes and levels.

## What's inside

- **Two modes.** 500 flat levels, and 200 3D levels on twelve shapes: cube, tower, steps, cross, frame, pyramid, heart, house, arch, dog, castle and robot.
- **No level files.** Each level is generated on the phone from its number, so level 37 is the same for everyone.
- **Every level can be solved.** The generator places arrows in the reverse of a winning order. Taking an arrow away can only open paths, so no legal move can leave you stuck.
- **Hard on purpose.** The generator puts new arrows where they block others, then turns arrows end to end wherever that leaves fewer free moves and the board can still be cleared. Flat boards from level 30 on average more than 70 arrows, with about 25 of them waiting on each other in the longest chain.
- **3D without a 3D library.** The shapes are drawn on a plain Android canvas. Every face, and every bit of arrow lying on one, belongs to a block of a grid, so painting the blocks from far to near hides exactly what should be hidden, even while an arrow is flying past.
- **Plain Java, no third-party code in the app.** The signed app is about 40 KB. JUnit and Robolectric are used for tests only.
- Hearts, hints, pinch to zoom, a level picker, saved progress, and light and dark themes.

| Where | What |
|---|---|
| [`engine/Levels.java`](app/src/main/java/app/arrowaway/engine/Levels.java) | The list of levels |
| [`engine/Figure.java`](app/src/main/java/app/arrowaway/engine/Figure.java) | The 3D shapes |
| [`engine/SolidShape.java`](app/src/main/java/app/arrowaway/engine/SolidShape.java) | How arrows bend around a solid and leave it |
| [`engine/LevelBuilder.java`](app/src/main/java/app/arrowaway/engine/LevelBuilder.java) | Level generator |
| [`engine/Board.java`](app/src/main/java/app/arrowaway/engine/Board.java) | Rules of the game |
| [`PuzzleView.java`](app/src/main/java/app/arrowaway/PuzzleView.java) | Touch and animation |
| [`BoardView.java`](app/src/main/java/app/arrowaway/BoardView.java) | Drawing the flat board |
| [`FigureView.java`](app/src/main/java/app/arrowaway/FigureView.java) | Drawing the 3D shapes |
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
./gradlew testDebugUnitTest   # rules, all 700 levels, and touch tests of the real screen
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

To sign a release build, put a `signing.properties` file in the project root with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Git ignores that file and keystores.

## License

[MIT](LICENSE)
