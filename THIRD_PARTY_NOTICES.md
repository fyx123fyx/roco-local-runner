# Third-party notices

RocoLocal does not distribute game SWF files, maps, audio, images, cookies or account data. The official Roco website and its assets remain the property of their respective rights holders.

## Ruffle 0.7.1

- Project: <https://github.com/ruffle-rs/ruffle>
- Release: <https://github.com/ruffle-rs/ruffle/releases/tag/v0.7.1>
- License: MIT OR Apache-2.0
- Bundled files: unmodified official self-hosted `ruffle.js`, core JavaScript chunks and WebAssembly files under `app/src/main/assets/ruffle/`.
- License texts are kept beside the bundled files as `LICENSE_MIT` and `LICENSE_APACHE`.

## OkHttp 4.12.0

- Project: <https://square.github.io/okhttp/>
- License: Apache License 2.0
- Copyright: Square, Inc.
- Used for scoped official HTML/resource adaptation. See `app/src/main/java/com/rocolocal/app/RuffleRequestInterceptor.kt`.

## Android Gradle Plugin, Kotlin and Gradle wrapper

- Android Gradle Plugin: <https://developer.android.com/build>
- Kotlin: <https://kotlinlang.org/>
- Gradle: <https://gradle.org/>
- These are build-time tools and are not modified or redistributed as application code. The Gradle wrapper JAR is included under its Apache-2.0 license for reproducible builds.

## External reference, not bundled

The repository links to the separate public project `coderleexl/roco-app` (“时光匣”) for comparison only. Its source, APK, branding and assets are not copied into this repository. Time Casket is not included in any RocoLocal release artifact.
