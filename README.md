# Ebru Marbling Studio (浮水染纸工坊)

An offline-ready interactive Turkish marbling (Ebru) studio packaged for Android phones and tablets.

## Features

- **100% offline**: Local stylesheet (`www/styles.css`) and bundled WebView assets via `WebViewAssetLoader` — no CDN or internet connection required.
- **Native Gallery export**: Tapping **导出** saves full-resolution watermark-free PNGs directly to `Pictures/EbruMarbling` via Android `MediaStore` (no storage permission needed on Android 10+).
- **Phone & tablet friendly**: Responsive portrait/landscape layout, edge-to-edge safe-area padding, and rotation without losing canvas artwork.

## Download the APK (GitHub Actions)

1. Push this branch to `main` (or trigger **Build Android APK** manually from the **Actions** tab on GitHub).
2. Open the completed workflow run and download the **`ebru-marbling-studio-apk`** artifact.
3. Unzip it and install `ebru-marbling-studio.apk` on your Android phone or tablet (enable *Install unknown apps* when prompted).

> **Note:** Pushing a tag such as `v1.0.0` also attaches `ebru-marbling-studio.apk` directly to a GitHub Release.
> Each fresh debug build uses a runner-generated debug keystore; if Android reports a signature conflict when updating an existing debug install, uninstall the old app first (or configure a persistent signing keystore in CI).

## Local build (optional)

If you have JDK 17, Gradle 8.9, and Android SDK 35 installed locally:

```bash
gradle -p android assembleDebug
```

The APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`.
