# ShadowPad

**Turn your Android tablet into a wireless drawing pad and screen annotation surface for Windows.**

<p align="center">
  <strong>made by sinner_shadow</strong>
</p>

ShadowPad is a Windows-to-Android screen interaction tool that lets you use an Android tablet as a touch and stylus input surface for a selected region of your Windows desktop.

It captures a specific area of your PC screen, streams that area to your Android tablet, and sends your touch or stylus movements back to Windows as mouse input.

Whether you want to annotate documents, write on presentations, explain something during an online class, or draw over content on your PC, ShadowPad provides a simple way to do it using a tablet.

---

## Table of Contents

- [How It Works](#how-it-works)
- [Features](#features)
- [Project Structure](#project-structure)
- [Requirements](#requirements)
- [Installation](#installation)
- [Connecting Android to Windows](#connecting-android-to-windows)
- [Selecting a Screen Area](#selecting-a-screen-area)
- [Keyboard and Mouse Shortcuts](#keyboard-and-mouse-shortcuts)
- [Image Quality](#image-quality)
- [Building from Source](#building-from-source)
- [Network and Security](#network-and-security)
- [Troubleshooting](#troubleshooting)
- [Limitations](#limitations)
- [Versions](#versions)
- [Credits](#credits)

---

## How It Works

ShadowPad consists of two applications:

### 1. ShadowPad Desktop (Windows)

The Windows application acts as the main bridge between the PC and the Android tablet.

It is responsible for:

- Capturing the selected screen region.
- Streaming screen frames to the Android application.
- Receiving touch and stylus coordinates.
- Translating tablet input into Windows mouse events.
- Managing the selected screen region.
- Listening for global keyboard and mouse shortcuts.
- Providing a pairing PIN for secure connection.

### 2. ShadowPad Android

The Android application connects to the Windows bridge over a local network.

It provides:

- A live view of the selected Windows screen region.
- A touch and stylus input surface.
- Real-time transmission of drawing coordinates.
- Automatic display updates when new screen frames arrive.

### Communication Flow

```text
       WINDOWS PC
  ┌───────────────────────┐
  │   ShadowPad Desktop   │
  │                       │
  │  Screen Capture       │
  │  Input Processing     │
  │  WebSocket Server     │
  └───────────┬───────────┘
              │
              │ WebSocket
              │ Port 8765
              │
       Wi-Fi / USB
              │
  ┌───────────▼───────────┐
  │   ShadowPad Android  │
  │                       │
  │  Live Screen View     │
  │  Touch / Stylus Input │
  └───────────────────────┘
```

The Windows application streams image frames to Android, while Android sends normalized input coordinates back to Windows.

---

## Features

### Screen Capture

- Select a custom rectangular region of your Windows desktop.
- Move an existing selection without creating a new one.
- Clear the current selection.
- Capture small screen regions.
- Stream updated frames to the Android device.

### Tablet Input

- Touch input support.
- Stylus input through Android touch events.
- Continuous drawing and movement.
- Mouse button down and up simulation.
- Coordinate mapping between the tablet display and selected Windows region.

### Global Shortcuts

ShadowPad supports configurable global shortcuts for two main actions:

- Select a new screen region.
- Show or move the existing screen region.

Supported shortcut types:

- Keyboard keys.
- Mouse Button 4.
- Mouse Button 5.

### Connection

- Six-digit pairing PIN.
- WebSocket communication.
- Wi-Fi connection.
- USB tethering connection.
- Automatic discovery of available PC network addresses in the Windows interface.

### Branding

- Custom ShadowPad application icon.
- Custom Windows application icon.
- `made by sinner_shadow` credit.

---

## Project Structure

The Android and Windows source packages are distributed separately.

### Android Source

```text
ShadowPad-Android/
│
├── .github/
│   └── workflows/
│       └── android-apk.yml
│
├── android/
│   ├── app/
│   │   ├── src/main/
│   │   │   ├── java/
│   │   │   ├── res/
│   │   │   └── AndroidManifest.xml
│   │   │
│   │   └── build.gradle
│   │
│   ├── build.gradle
│   ├── gradle.properties
│   └── settings.gradle
│
└── README.md
```

### Windows Source

```text
ShadowPad-Windows/
│
├── assets/
│   ├── shadowpad.ico
│   ├── shadowpad_icon.png
│   └── shadowpad_ui_icon.png
│
├── windows/
│   └── shadowpad.py
│
├── requirements.txt
├── Run-ShadowPad.bat
├── Build-Windows-EXE.bat
└── README-WINDOWS.md
```

---

## Requirements

### Windows

- Windows 10 or Windows 11.
- Python 3.10 or newer.
- Network connection between the PC and Android device.
- Windows Firewall permission for ShadowPad's network communication.

### Android

- Android 8.0 (API 26) or newer.
- Touchscreen.
- Stylus support is recommended for writing and drawing.

### Network

Both devices must be able to communicate with each other.

Supported connection methods:

- Same Wi-Fi network.
- Android USB tethering.

---

## Installation

### Windows Installation

1. Download the latest Windows source package.
2. Extract the ZIP file.
3. Open the extracted folder.
4. Run:

```bat
Run-ShadowPad.bat
```

The launcher installs the required Python packages and starts ShadowPad Desktop.

Alternatively, install the dependencies manually:

```bash
py -3 -m pip install -r requirements.txt
```

Then start the application:

```bash
py -3 windows/shadowpad.py
```

### Android Installation

You can build the Android application using Android Studio.

1. Download and extract the Android source package.
2. Open the project in Android Studio.
3. Allow Gradle to synchronize.
4. Build the APK.
5. Install the generated APK on your tablet.

The Android project uses:

- Android Gradle Plugin 8.7.3.
- Compile SDK 35.
- Minimum SDK 26.
- Java-WebSocket 1.5.7.

---

## Connecting Android to Windows

### Step 1 — Start ShadowPad Desktop

Run the Windows application.

The main interface displays:

- Available PC network addresses.
- WebSocket server port.
- Six-digit pairing PIN.
- Shortcut configuration.
- Screen-area controls.
- Connection and application logs.

### Step 2 — Open ShadowPad Android

Launch ShadowPad on your tablet.

### Step 3 — Enter Connection Details

Enter:

- The Windows PC's IP address.
- The six-digit pairing PIN displayed by ShadowPad Desktop.

The connection address uses port `8765`.

### Step 4 — Connect

Press **CONNECT**.

If the connection succeeds, the selected Windows screen region will be displayed on the tablet.

---

## Selecting a Screen Area

ShadowPad allows you to choose exactly which part of your Windows desktop is streamed to Android.

### Select a New Area

1. Open ShadowPad Desktop.
2. Press **Select new writing area**.
3. Drag across the screen to create a rectangular selection.
4. Release the mouse button to confirm.

The selected region becomes the tablet's active display and input area.

### Move an Existing Area

1. Press **Show / move current area**.
2. The previous selection appears again.
3. Drag it to the desired position.
4. Confirm the new position.

### Clear the Area

Use **Clear current area** to remove the active selection.

You must select a new region before using the tablet as an input surface again.

---

## Keyboard and Mouse Shortcuts

ShadowPad supports global shortcuts, allowing you to control screen selection without opening the main application window.

### Default Shortcuts

| Action | Default Shortcut |
|---|---|
| Select a new area | Mouse Button 5 |
| Show / move previous area | Mouse Button 4 |

### Assign a Keyboard Shortcut

1. Open ShadowPad Desktop.
2. Find the **Global Shortcuts** section.
3. Press **Record key** beside the desired action.
4. Press the keyboard key you want to assign.
5. Press **Save**.

Press `ESC` to cancel shortcut recording.

### Shortcut Behavior

- New-area shortcuts open the selection overlay.
- Move-area shortcuts reopen the previous selection.
- The main ShadowPad window remains minimized when shortcuts are used while it is minimized.
- The two actions should use different shortcuts.

---

## Image Quality

ShadowPad uses different image formats depending on the selected screen region.

### Small Screen Regions

Small captures use PNG encoding to preserve fine details, text edges, and drawing lines.

### Larger Screen Regions

Larger captures use JPEG encoding with:

- Quality: 92.
- 4:4:4 chroma subsampling.
- Maximum frame dimensions: 2560 × 1600.

The capture pipeline preserves native pixel detail for small regions instead of unnecessarily reducing their resolution.

**Important:** Selecting a physically small region does not create additional screen detail. If text is too small to read, select a larger region.

---

## Building from Source

### Build Windows Executable

Install Python 3.10+ first.

Run:

```bat
Build-Windows-EXE.bat
```

The build script installs the required dependencies and PyInstaller, then creates:

```text
dist/
└── ShadowPad-Desktop.exe
```

The generated executable includes the ShadowPad application icon.

### Build Android APK

Open the Android project in Android Studio and build the application.

You can also use the included GitHub Actions workflow to automate APK builds.

---

## Network and Security

ShadowPad uses a WebSocket server running on the Windows PC.

| Setting | Value |
|---|---|
| Protocol | WebSocket |
| Port | 8765 |
| Host | 0.0.0.0 |
| Authentication | Six-digit pairing PIN |

The Android application connects using:

```text
ws://PC_IP_ADDRESS:8765
```

The Windows application generates a random six-digit PIN when it starts.

### Firewall

If Android cannot connect:

1. Check that both devices are on the same network.
2. Allow ShadowPad or Python through Windows Firewall on the appropriate private network.
3. Verify that the displayed IP address belongs to the network interface being used.
4. Confirm that the PIN is correct.

**Security note:** The current connection uses `ws://` rather than encrypted `wss://`. The PIN is a basic pairing mechanism, not a replacement for encrypted transport. Use ShadowPad on a trusted local network and avoid exposing port 8765 directly to the internet.

---

## Troubleshooting

### Android Cannot Connect

Check:

- The PC and tablet can communicate over the selected network.
- The IP address is correct.
- The pairing PIN is correct.
- Windows Firewall allows the connection.
- ShadowPad Desktop is still running.

### Screen Is Not Updating

Check:

- A screen region has been selected.
- The Windows bridge is running.
- The Android connection is still active.

Try disconnecting and reconnecting.

### Pen or Touch Input Does Not Work

Check:

- The tablet is connected.
- A valid screen region is selected.
- ShadowPad Desktop is running.
- The target application is not running with higher privileges than ShadowPad.

If the target application runs as Administrator, run ShadowPad at the same privilege level.

### Keyboard Shortcuts Do Not Work

Check:

- A shortcut has been recorded.
- The shortcut configuration has been saved.
- The two shortcut actions do not use the same key.
- ShadowPad Desktop is still running.

### Mouse or Keyboard Hook Errors

If a global hook error occurs:

1. Close ShadowPad Desktop.
2. Check Task Manager for remaining ShadowPad or Python processes.
3. Start the latest version.
4. Do not continue using a build that interferes with normal mouse or keyboard operation.

---

## Limitations

ShadowPad is designed as a lightweight screen capture and mouse-input bridge.

Current limitations include:

- It simulates mouse input rather than providing native Windows Ink integration.
- Native pen pressure support is not implemented.
- Tilt and advanced stylus-specific features are not implemented.
- Image quality and latency depend on the network and PC performance.
- Very small selected regions cannot provide detail beyond their original screen pixels.
- The current WebSocket transport is not encrypted.

---

## Versions

| Component | Current Release |
|---|---|
| Android | 0.2.7 |
| Windows | 0.2.7 |

### Android 

- Custom application icon.
- Updated launcher resources.
- `made by sinner_shadow` branding.
- Existing WebSocket connection and input protocol retained.

### Windows 

- Custom application and executable icons.
- Updated branding.
- Global keyboard and mouse shortcut support.
- Screen-area selection and repositioning.
- Improved capture quality.
- 64-bit Windows hook pointer fixes.
- Keeps the main window minimized after shortcut-based area selection.

---

## Credits

**ShadowPad**

Created by **sinner_shadow**.

Thanks for using ShadowPad!

If you find a bug or have an idea for an improvement, feel free to open an issue or contribute to the project.

---

<p align="center">
  <strong>ShadowPad — Your tablet. Your screen. Your workspace.</strong>
  <br>
  made by sinner_shadow
</p>
