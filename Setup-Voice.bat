@echo off
setlocal
cd /d "%~dp0"
echo Installing offline voice recognition dependencies...
py -3 -m pip install vosk sounddevice
if errorlevel 1 (
  echo.
  echo Package installation failed. Check that this Python version is supported by pip packages.
  pause
  exit /b 1
)
echo.
py -3 setup_voice.py
if errorlevel 1 (
  echo.
  echo Voice model setup failed. Check your internet connection and try again.
  pause
  exit /b 1
)
echo.
echo Offline voice input is ready. Start Jarvis and type /listen to speak one request.
pause
