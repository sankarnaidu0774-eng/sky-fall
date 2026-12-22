# JARVIS — full-stack build (Milestone 1)

This project is evolving into a voice-and-screen assistant for the Windows XPS 13, with an Android companion planned. This milestone uses a compact, floating-assistant-style console (not the earlier metrics dashboard) backed by a local Python service. It is inspired by desktop-agent workflows, while keeping Jarvis branding and its own layout. The server intentionally binds to `127.0.0.1` only; it is not yet a native global overlay, Android phone-control app, or network-pairing service.

## Install/update on Windows

Copy the updated project files to your existing Jarvis folder, replacing old files when asked. Keep `jarvis.py`, `app_server.py`, the `web` folder, and the setup/launcher `.bat` files together.

1. Double-click `Setup-Voice.bat` to install offline voice packages and download the English Vosk model (about 40 MB). Voice transcription stays on this PC.
2. Double-click `Setup-App.bat` to install screen-capture support.
3. Double-click `Run-App.bat`. It starts the local backend using your Ollama model `llama3.2` and opens the console at `http://127.0.0.1:8787`.

The app's microphone button listens for one request on the Windows computer. It does not listen continuously. The page's **Inspect screen** tool asks before taking a single screenshot. The screenshot is sent to the configured cloud vision provider only after you confirm.

To run from PowerShell instead of the batch file:

```powershell
cd "$env:USERPROFILE\Downloads\jarvis"
$env:JARVIS_MODEL_URL = "http://127.0.0.1:11434/v1/chat/completions"
$env:JARVIS_MODEL = "llama3.2"
py -3 app_server.py
```

### Add OpenAI and Google chat providers

The provider menu can switch between Ollama, OpenAI, Google Gemini, and a custom OpenAI-compatible API. Add the keys in PowerShell before starting the app; do not paste API keys into Jarvis chat. These variables last only for that PowerShell window:

```powershell
$env:OPENAI_API_KEY = "your-openai-key"
$env:OPENAI_MODEL = "your-supported-openai-model"
$env:GEMINI_API_KEY = "your-google-ai-key"
$env:GEMINI_MODEL = "your-supported-gemini-model"
$env:JARVIS_PROVIDER = "ollama"
py -3 app_server.py
```

Then select OpenAI or Google Gemini in the Jarvis provider menu. OpenAI and Google's OpenAI-compatible endpoint defaults are built in; you can override them with `JARVIS_OPENAI_URL` or `JARVIS_GOOGLE_URL`. Chat requests and conversation text go to the provider you select; provider API usage may incur charges. For a custom compatible service, set `JARVIS_MODEL_URL`, `JARVIS_MODEL`, and `JARVIS_API_KEY`.

## Optional cloud vision configuration

The current Ollama `llama3.2` model is used for local chat; the screen-reading feature needs a separate vision-capable model endpoint. Configure an OpenAI-compatible multimodal chat endpoint in the same PowerShell window before starting `app_server.py`:

```powershell
$env:JARVIS_VISION_URL = "https://YOUR-PROVIDER/v1/chat/completions"
$env:JARVIS_VISION_MODEL = "YOUR-VISION-MODEL"
$env:JARVIS_VISION_API_KEY = "YOUR-KEY"
py -3 app_server.py
```

Replace the example endpoint/model with values from your chosen provider. The key is read from the process environment and is not saved by Jarvis. **A confirmed screen inspection sends that one screenshot to this provider.** Close private windows first. If these variables are unset, screen inspection reports that it is not configured.

## What this milestone does

- Web frontend + Python local backend
- Provider selector for local Ollama, OpenAI API, Google Gemini API, or a custom OpenAI-compatible endpoint. The provider is selectable in the compact panel; API keys are read from environment variables and never sent to the browser.
- One-shot offline microphone transcription with Vosk, followed by a spoken reply on Windows
- Explicit, one-shot screenshot analysis with a configured cloud vision model and a consent prompt
- A few allowlisted direct commands inherited from the CLI: status, time/date, folder listing, and opening selected apps
- Model responses cannot execute shell commands; no general command runner is exposed

## Not implemented yet (next milestones)

- Native Android companion, authenticated device pairing, and Android screen/accessibility control
- Windows desktop automation (click/type/keyboard), action proposals, and an approval executor
- Continuous screen streaming or always-on microphone listening
- Calls/messages, system settings, shutdown/restart, GPU metrics, durable memory, and background service installation

The backend is loopback-only by design. Do not change it to listen on Wi-Fi until authenticated encrypted pairing is implemented. Android restricts access to secure fields, protected system screens, and some apps; an accessibility service cannot lawfully or technically control everything silently.

## Existing command-line mode

The standalone no-dashboard client remains available with `py -3 jarvis.py` or `Run-Jarvis.bat`.
