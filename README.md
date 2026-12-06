# ShadowPad 0.2.4 — Windows area/shortcut/quality update

This source bundle retains the Android app and GitHub Actions workflow. The Windows bridge has been updated:

- Record-key controls assign global keyboard shortcuts to new-area and move-area actions.
- Mouse Button 4/5 shortcuts remain supported.
- Tiny areas down to 8×8 pixels can be selected.
- Small captures use PNG; larger captures use JPEG quality 92 with 4:4:4 chroma and a 2560×1600 maximum frame bound.
- Android/WebSocket protocol remains unchanged; no new APK is required.

## Windows setup
1. Install Python 3.10+.
2. In `windows/`, run `py -m pip install -r requirements.txt`.
3. Run `Run-ShadowPad.bat` or build with `Build-Windows-EXE.bat`.
4. Pair the Android app using the displayed IP and PIN.

Small crops are sent at native pixel size; selecting a larger region is still necessary when the source itself contains too few pixels. The bridge does not provide native pen pressure/Windows Ink.
