@echo off
setlocal
cd /d "%~dp0"
title Building Starfetch

rem --> Find Python <--
set "PY="
for %%V in (3.13 3.12 3.11 3.10) do (
	if not defined PY py -%%V --version >nul 2>nul && set "PY=py -%%V"
)
if not defined PY python --version >nul 2>nul && set "PY=python"
if not defined PY (
	echo Python 3.10 to 3.13 is needed. Get it from https://www.python.org/downloads/
	echo Tick "Add python.exe to PATH" during setup, then run this again.
	pause
	exit /b 1
)

rem --> Build environment <--
if not exist ".venv\Scripts\python.exe" (
	echo Creating a private build environment...
	%PY% -m venv .venv || goto Fail
)

set "VPY=.venv\Scripts\python.exe"
"%VPY%" -m pip install --upgrade pip >nul
"%VPY%" -m pip install --upgrade -r requirements.txt pyinstaller || goto Fail

rem --> Build <--
"%VPY%" -m PyInstaller --noconfirm --clean --onefile --windowed ^
	--name Starfetch ^
	--icon assets\icon.ico ^
	--add-data "ui;ui" ^
	--collect-data yt_dlp_ejs ^
	--collect-submodules gallery_dl ^
	--collect-data imageio_ffmpeg ^
	--collect-data certifi ^
	--hidden-import app ^
	--hidden-import sqlite3 --hidden-import csv --hidden-import hashlib --hidden-import html.parser ^
	--hidden-import xml.etree.ElementTree --hidden-import concurrent.futures --hidden-import winreg ^
	launcher.py || goto Fail

echo.
echo Done! Your app is at: %cd%\dist\Starfetch.exe
echo You can move that .exe anywhere, pin it to Start, or make a desktop shortcut.
explorer dist
pause
exit /b 0

:Fail
echo.
echo Build failed. Scroll up to see the error.
pause
exit /b 1
