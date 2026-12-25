# Build XCG-Lounge TV

The Android client uses Java and a Bash build script. Run the commands below from the repository root on Linux x86-64 with JDK 17 or 21, Bash, curl, zip and unzip.

## Build a local APK

```bash
./build.sh
```

The first build downloads the Android 35 platform and build tools, WebRTC and ZXing into `tools/`. It compiles the app, packages the native libraries and verifies the APK signature. The output is `build/XCG-Lounge-TV-0.6.0.apk`.

The script creates a local test key in `tools/`. Keep it private. A build signed with a different key cannot update an installed release in place. To use an existing keystore, set `SIGNING_KEY` and supply `KEY_PASS` through your environment. Keep the default tool paths for the test suite.

## Run the tests

```bash
./tests/run.sh
```

The Java and Robolectric tests also require Python 3 and internet access. They download test dependencies and request live catalog data and artwork. Changes to the store or network availability may affect the results. The UI tests save captures in `tools/screens/`.

For a separate local WebRTC loopback test, install Playwright for Node.js and point `CHROME` to a Chromium executable.

```bash
CHROME=/usr/bin/chromium node tests/local-peer.js
```

## Project layout

- `AndroidManifest.xml` defines the package, launcher and permissions.
- `src/tv/aurora/` contains the TV interface, Xbox services, controller input, streaming and decoders.
- `res/` contains Android launcher artwork.
- `assets/` includes the WebRTC player, localization files, catalog data and third-party notices.
- `tests/` contains API, protocol, UI and WebRTC tests.

See [third-party notices](assets/NOTICE.txt) and the [AGPL v3 license](LICENSE).
