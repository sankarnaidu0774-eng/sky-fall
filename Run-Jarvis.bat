@echo off
setlocal
cd /d "%~dp0"
where py >nul 2>nul
if %errorlevel%==0 (
  py -3 jarvis.py
) else (
  python jarvis.py
)
echo.
echo Jarvis closed. Press any key to exit.
pause >nul
