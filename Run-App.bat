@echo off
setlocal
cd /d "%~dp0"
set JARVIS_PROVIDER=ollama
set OLLAMA_MODEL=llama3.2
start "Jarvis Local Console" http://127.0.0.1:8787
py -3 app_server.py
