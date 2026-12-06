# ShadowPad 0.2.0

ShadowPad turns an Android tablet into a low-latency writing surface for the selected area of a Windows desktop (for example, the page currently open in PDF Annotator). The Android app receives a live crop of the selected Windows screen area and sends stylus/touch coordinates back to Windows.

## What's new in 0.2.0

- Left-drag in the Windows selection overlay to choose the writing rectangle.
- Right-drag inside the outlined rectangle to move it without changing its size.
- Separate **Move selected area** action for repositioning the rectangle.
- USB connection support through Android **USB tethering** (Wi-Fi still works).
- Network adapter addresses are listed separately, including USB/RNDIS adapters.
- JPEG frames are sent as WebSocket binary data instead of Base64 JSON.
- Screen capture and JPEG encoding run off the network event loop.
- Android keeps only the newest pending frame to avoid building a queue of stale images.
- Pen move samples are batched to reduce WebSocket message overhead.

## Windows setup

1. Install Python 3.10 or newer.
2. Open a terminal in `windows` and run `python -m pip install -r requirements.txt`.
3. Run `Run-ShadowPad.bat` (or `python shadowpad.py`).
4. Allow ShadowPad through Windows Firewall on private networks if prompted.
5. Note the six-digit pairing PIN and the listed PC IPv4 addresses.
6. Open PDF Annotator, open the PDF, and select its Pen tool.
7. In ShadowPad Desktop, choose **Select writing area** and left-drag a rectangle around the PDF page area.
8. To reposition the same rectangle, choose **Move selected area** and right-drag inside its outline.

## Android connection

1. Install `app-debug.apk` from the GitHub Actions artifact.
2. Connect the tablet and PC to the same Wi-Fi network, or use USB tethering below.
3. Enter the Windows PC IPv4 address and the six-digit PIN.
4. Tap **Connect**.

### USB tethering

1. Connect the Galaxy Tab A8 to the Windows PC using a USB data cable.
2. On the tablet, open **Settings → Connections → Mobile Hotspot and Tethering → USB tethering** and enable it. The exact wording can vary by Android version.
3. Wait for Windows to create a USB/RNDIS network adapter.
4. In the ShadowPad Desktop window, find the IPv4 address listed beside that USB/RNDIS adapter.
5. Enter that PC-side USB adapter address in the Android app, along with the pairing PIN.

If USB tethering is unavailable on the tablet or blocked by the cable/driver, use Wi-Fi. USB debugging is not required.

## Build APK in GitHub Actions

The workflow is `.github/workflows/android-apk.yml`. It installs JDK 17 and Gradle 8.9 in GitHub's hosted runner and runs `assembleDebug` from the `android` directory.

1. Push the project to GitHub.
2. Open the repository's **Actions** tab.
3. Select **Build ShadowPad APK** and run the workflow, or push a change under `android/`.
4. Open the successful run and download the `ShadowPad-APK` artifact.
5. Extract the downloaded artifact ZIP to get `app-debug.apk`.

## Important behavior and limitations

- ShadowPad forwards mouse-button drawing events to Windows. In PDF Annotator, select the Pen tool before writing. This produces strokes through the target application's normal pointer input path; whether the target application records them as editable pen annotations depends on its active tool and configuration.
- The YT02 is a capacitive stylus, so pressure and tilt are not available.
- Keep the PDF page and zoom level still while writing. If the PDF view is scrolled or zoomed, reselect the writing rectangle.
- The app is intended for a trusted local network. The six-digit PIN is pairing protection, not end-to-end encryption.

## Project layout

- `android/` — Android companion app (Java).
- `windows/` — Windows screen-capture and input bridge (Python).
- `.github/workflows/android-apk.yml` — cloud APK build.
