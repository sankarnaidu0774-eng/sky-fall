# Sky-Fall Android Client

Native Android companion app for **Sky-Fall**, built with **Kotlin**, **Jetpack Compose**, **Material 3**, and **OkHttp WebSocket** speaking `skyfall-protocol` v1.

## Features

- **Compact Popover-Inspired UI** with Sky-Fall's obsidian/blue/cyan brand theme
- **Voice Command Button** using Android's `RecognizerIntent` speech input
- **Mode Switcher**: `Dry-run` (preview only), `Confirm` (safety gate prompt), `Drive` (execute gestures)
- **Live Step Timeline** with Stop button and expandable Safety Gate confirmation card
- **WebSocket Brain Connection** to `sky-fall serve` (defaults to `ws://10.0.2.2:8765` on the Android Emulator)
- **Offline Demo Mode** out of the box when no brain server is connected
- **AccessibilityService** (`SkyFallAccessibilityService`) for reading visible UI elements and performing taps, scrolls, and text input

## Build the Debug APK

```bash
cd clients/android
gradle assembleDebug
```

The APK is written to:

```text
clients/android/app/build/outputs/apk/debug/app-debug.apk
```

Or open `clients/android` directly in **Android Studio**.

## Connect to the Sky-Fall Brain

1. On your desktop (Windows/macOS/Linux), run:
   ```bash
   sky-fall serve --provider fake:demo --decider local
   ```
2. In the Android app, tap the **Settings** icon:
   - **Android Emulator**: use `ws://10.0.2.2:8765`
   - **Physical Phone (same Wi-Fi)**: use `ws://<your-pc-ip>:8765`
3. Tap **Connect**.
4. Optionally tap **Enable Accessibility** to grant screen-reading and gesture permissions.
