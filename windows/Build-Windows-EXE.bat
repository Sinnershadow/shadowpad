@echo off
cd /d "%~dp0"
py -3 -m pip install -r requirements.txt pyinstaller
py -3 -m PyInstaller --noconfirm --onefile --windowed --name ShadowPad-Desktop --icon "assets\shadowpad.ico" --add-data "assets\shadowpad_ui_icon.png;assets" windows\shadowpad.py
echo Built: dist\ShadowPad-Desktop.exe
pause
