# PartyBox

Android-hosted local party-game hub for a TV browser and phones used as controllers.

## Initial implementation
- Android app hosts an HTTP TV lobby on port 8080 and a WebSocket room on port 8081.
- TV opens the host URL; phones join the same local network and use the controller page.
- The host phone also provides a basic controller.
- Intended for phone hotspot / same-Wi-Fi LAN; no cloud account is required.

## Build
Open in Android Studio with JDK 17, or run `gradle assembleDebug`.
GitHub Actions builds a debug APK and uploads it as a workflow artifact.

## Current limitations
This is the host/controller foundation, not a finished catalogue of licensed games. No commercial PadConsole/AirConsole game files are copied. Game packs must have redistribution rights and be bundled before being advertised as included. Samsung Tizen browser compatibility and real multi-device play still require testing on the target TV and phones.
