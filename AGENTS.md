# Repository Guide

## Structure

- This is a single Android application module, `:app`; `MainActivity` owns the Compose UI and NFC
  reader lifecycle.
- EMV parsing and APDU exchange are in `app/src/main/java/com/example/cardreader/emv`; `EmvReader`
  intentionally stops before `GENERATE AC` and cryptogram exchange.
- `EmvJson` serializes reads and `HttpExport` posts them to the local dump server at
  `http://127.0.0.1:8000/emv`.

## Commands

- Use the checked-in Gradle wrapper (`./gradlew`), which is configured for a Java 21 daemon; do not
  rely on a separately installed Gradle version.
- Run host unit tests with `./gradlew :app:testDebugUnitTest`; target one test with
  `./gradlew :app:testDebugUnitTest --tests com.example.cardreader.emv.PanDataTest`.
- Run Android lint with `./gradlew :app:lintDebug` and build the debug APK with
  `./gradlew :app:assembleDebug`.
- Instrumentation tests require a connected Android device or emulator:
  `./gradlew :app:connectedDebugAndroidTest`.

## Card Dump Workflow

- To receive dumps while testing on a device, run `adb reverse tcp:8000 tcp:8000` and then
  `python3 tools/emv_dump_server.py` from the repository root.
- The server writes card data, including PAN-related fields, under the ignored `dumps/` directory;
  do not commit or expose those files.
- `:app:clean` is customized in the root build script and also deletes `dumps/`, so preserve or copy
  needed dumps before cleaning.
