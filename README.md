# ShadowPad 0.2.1 — Windows continuous-input fix

ShadowPad turns an Android tablet into a writing surface for a selected area of a Windows desktop. The Android app receives a live crop of the selected screen area and sends stylus/touch coordinates to the Windows bridge.

## What's new

- Windows bridge now uses `SendInput` for continuous absolute mouse movement and button transitions.
- Better compatibility with PDF Annotator and other desktop apps that expect a continuous mouse drag rather than cursor repositioning alone.
- Virtual-desktop coordinate mapping supports multi-monitor layouts.
- Existing Android-to-Windows WebSocket protocol and Android app remain compatible; no new APK is required for this Windows-only fix.

## Windows setup

1. Install Python 3.10+.
2. Open a terminal in `windows/` and install dependencies: `py -m pip install -r requirements.txt`.
3. Run `Run-ShadowPad.bat` (or build with `Build-Windows-EXE.bat`).
4. Pair the Android app using the displayed PC address and PIN.
5. Select the writing area, open the target PDF, and choose the Pen tool in PDF Annotator.

## Notes

- Keep the PDF page and zoom level still while writing. If the PDF view is scrolled or zoomed, reselect the writing rectangle.
- The bridge forwards mouse-button drawing input. It does not generate native Windows Pen/Pointer pressure data, so pressure-sensitive behavior is not provided.
- If the target application is running as Administrator, run ShadowPad at the same privilege level; Windows can block injected input across privilege boundaries.
- If a target app still drops strokes, test with a simple paint application and compare. This helps distinguish target-app input handling from network/input delivery.
