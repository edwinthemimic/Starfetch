@echo off
setlocal
cd /d "%~dp0"

rem --> Find Python <--
set "PY="
for %%V in (3.13 3.12 3.11 3.10) do (
	if not defined PY py -%%V --version >nul 2>nul && set "PY=py -%%V"
)
if not defined PY python --version >nul 2>nul && set "PY=python"
if not defined PY (
	echo Python 3.10 to 3.13 is needed. Get it from https://www.python.org/downloads/
	pause
	exit /b 1
)

rem --> First run setup <--
if not exist ".venv\Scripts\pythonw.exe" (
	echo First run: setting things up, this takes a minute...
	%PY% -m venv .venv || goto Fail
	".venv\Scripts\python.exe" -m pip install --upgrade pip >nul
	".venv\Scripts\python.exe" -m pip install -r requirements.txt || goto Fail
)

rem --> Main <--
start "" ".venv\Scripts\pythonw.exe" launcher.py
exit /b 0

:Fail
echo Setup failed. Scroll up to see the error.
pause
exit /b 1
