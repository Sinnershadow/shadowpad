# ShadowPad

Android companion app and Windows host for a Wi-Fi zoom-to-write pad.

## Cloud APK build (no Android SDK required on your PC)

This repository includes a GitHub Actions workflow at `.github/workflows/android-apk.yml`.

1. Upload the contents of this folder to the root of your GitHub repository (not the enclosing `ShadowPad` folder).
2. Open the repository's **Actions** tab.
3. Select **Build ShadowPad APK**.
4. Click **Run workflow** and confirm **Run workflow**.
5. Open the completed run and download **ShadowPad-APK** under **Artifacts**.

The artifact contains `app-debug.apk`, which can be installed on the Galaxy Tab A8 after allowing installation from the browser/file manager when Android asks.

## Android project

The Android Gradle project is in `android/`. It uses Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17, compile SDK 35, and min SDK 26.

## Important current limitations

This is an early prototype. The Android app receives a preview frame and sends normalized touch coordinates. The Windows host must be running on the same Wi-Fi network. Compatibility with the PDF Annotator application's actual pen/annotation tool still needs testing; this prototype should not be treated as a verified PDF annotation integration yet.
