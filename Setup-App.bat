@echo off
setlocal
cd /d "%~dp0"
echo Installing screen-capture support for Jarvis...
py -3 -m pip install -r requirements-app.txt
if errorlevel 1 (
  echo Setup failed. You can still use chat and voice; screen inspection needs these packages.
  pause
  exit /b 1
)
echo Setup complete.
pause
