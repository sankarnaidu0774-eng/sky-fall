"""JARVIS command-line assistant: local utility commands plus optional model chat.

This program deliberately has no dashboard and never executes model-generated shell commands.
"""

from __future__ import annotations

import json
import os
import platform
import queue
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request
import webbrowser
from datetime import datetime
from pathlib import Path

DEFAULT_PROVIDER = os.environ.get("JARVIS_PROVIDER", "ollama").strip().lower()
HISTORY: list[dict[str, str]] = []
VOICE_MODEL_DIR = Path(__file__).resolve().parent / "models" / "vosk-model-small-en-us-0.15"
SYSTEM_PROMPT = (
    "You are Jarvis, a concise personal assistant. You can answer questions, but you cannot see or "
    "control the user's devices. Do not claim to have performed an action. The user can use the "
    "built-in /help commands for local actions. Never ask for passwords, API secrets, or financial credentials."
)

# Allowlisted app launch targets only. No user input is interpolated into a shell command.
WINDOWS_APPS = {
    "notepad": ["notepad.exe"],
    "calculator": ["calc.exe"],
    "files": ["explorer.exe"],
    "explorer": ["explorer.exe"],
    "vscode": ["code"],
    "code": ["code"],
    "paint": ["mspaint.exe"],
    "terminal": ["wt.exe"],
    "cmd": ["cmd.exe"],
    "powershell": ["powershell.exe"],
    "taskmanager": ["taskmgr.exe"],
    "tasks": ["taskmgr.exe"],
    "snip": ["snippingtool.exe"],
    "chrome": ["chrome.exe"],
    "edge": ["msedge.exe"],
    "wordpad": ["write.exe"],
}
WINDOWS_URIS = {
    "settings": "ms-settings:",
    "wifi": "ms-settings:network-wifi",
    "bluetooth": "ms-settings:bluetooth",
    "display": "ms-settings:display",
    "sound": "ms-settings:sound",
}
WEB_SHORTCUTS = {
    "youtube": "https://www.youtube.com",
    "github": "https://github.com",
    "gmail": "https://mail.google.com",
    "google": "https://www.google.com",
}
# Windows virtual key codes for media/volume/desktop actions (no external packages).
VK_CODES = {
    "volume_mute": 0xAD,
    "volume_down": 0xAE,
    "volume_up": 0xAF,
    "next_track": 0xB0,
    "prev_track": 0xB1,
    "play_pause": 0xB3,
}
MAC_APPS = {"textedit": ["open", "-a", "TextEdit"], "files": ["open", "~"], "calculator": ["open", "-a", "Calculator"]}
LINUX_APPS = {"files": ["xdg-open", str(Path.home())], "calculator": ["gnome-calculator"]}


def say(text: str) -> None:
    print(f"\nJARVIS: {text}\n")


def system_status() -> str:
    lines = [f"OS: {platform.platform()}", f"Python: {platform.python_version()}"]
    try:
        import psutil  # Optional: install with `py -m pip install psutil` on Windows.

        lines += [
            f"CPU usage: {psutil.cpu_percent(interval=0.4):.0f}%",
            f"Memory usage: {psutil.virtual_memory().percent:.0f}%",
            f"Disk usage: {psutil.disk_usage(str(Path.home().anchor or '/')).percent:.0f}%",
        ]
    except ImportError:
        lines.append("Live CPU/memory/disk metrics: install optional package psutil to enable.")
    except Exception as exc:  # Keep status useful on unusual systems.
        lines.append(f"Some live metrics are unavailable: {exc}")
    lines.append("GPU metrics: not available in this starter build.")
    return "\n".join(lines)


def list_files(raw_path: str = "") -> str:
    target = Path(raw_path).expanduser() if raw_path else Path.home()
    try:
        target = target.resolve(strict=True)
        if not target.is_dir():
            return f"Not a folder: {target}"
        all_entries = list(target.iterdir())
        entries = sorted(all_entries, key=lambda p: (not p.is_dir(), p.name.casefold()))[:80]
        lines = [f"Folder: {target}"]
        lines.extend(("[DIR] " if p.is_dir() else "      ") + p.name for p in entries)
        if len(all_entries) > 80:
            lines.append("… (showing first 80 entries)")
        return "\n".join(lines)
    except (OSError, RuntimeError) as exc:
        return f"Could not list that folder: {exc}"


def open_app(name: str) -> str:
    key = name.strip().lower()
    if key in ("browser", "web browser", "internet"):
        webbrowser.open("https://www.google.com")
        return "Opened your default browser."
    if key in WEB_SHORTCUTS:
        webbrowser.open(WEB_SHORTCUTS[key])
        return f"Opened {key}."
    if os.name == "nt" and key in WINDOWS_URIS:
        try:
            os.startfile(WINDOWS_URIS[key])  # type: ignore[attr-defined]
            return f"Opened Windows {key} settings."
        except OSError as exc:
            return f"Could not open {key} settings: {exc}"
    table = WINDOWS_APPS if os.name == "nt" else MAC_APPS if sys.platform == "darwin" else LINUX_APPS
    command = table.get(key)
    if command is None:
        allowed = ", ".join(sorted(set(table) | set(WEB_SHORTCUTS) | {"browser"} | (set(WINDOWS_URIS) if os.name == "nt" else set())))
        return f"I can only launch allowlisted apps right now: {allowed}."
    try:
        if os.name == "nt":
            subprocess.Popen(command, shell=False, close_fds=True)
        else:
            subprocess.Popen(command, shell=False, close_fds=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        return f"Opened {key}."
    except (OSError, FileNotFoundError) as exc:
        return f"Could not open {key}: {exc}. It may not be installed or on PATH."


def _windows_tap_vk(vk_code: int, times: int = 1) -> None:
    import ctypes

    user32 = ctypes.windll.user32  # type: ignore[attr-defined]
    keyeventf_keyup = 0x0002
    for _ in range(max(1, min(20, times))):
        user32.keybd_event(vk_code, 0, 0, 0)
        user32.keybd_event(vk_code, 0, keyeventf_keyup, 0)


def media_action(action: str, times: int = 1) -> str:
    if os.name != "nt":
        return "Volume and media controls are currently implemented for Windows only."
    vk = VK_CODES.get(action)
    if vk is None:
        return f"Unknown media action: {action}"
    try:
        _windows_tap_vk(vk, times=times)
        return f"Done: {action.replace('_', ' ')}."
    except Exception as exc:
        return f"Media control failed: {exc}"


def lock_screen() -> str:
    if os.name != "nt":
        return "Lock screen is currently implemented for Windows only."
    try:
        import ctypes

        ctypes.windll.user32.LockWorkStation()  # type: ignore[attr-defined]
        return "Locked Windows."
    except Exception as exc:
        return f"Could not lock Windows: {exc}"


def show_desktop() -> str:
    if os.name != "nt":
        return "Show desktop is currently implemented for Windows only."
    try:
        import ctypes

        user32 = ctypes.windll.user32  # type: ignore[attr-defined]
        vk_lwin, vk_d, keyeventf_keyup = 0x5B, 0x44, 0x0002
        user32.keybd_event(vk_lwin, 0, 0, 0)
        user32.keybd_event(vk_d, 0, 0, 0)
        user32.keybd_event(vk_d, 0, keyeventf_keyup, 0)
        user32.keybd_event(vk_lwin, 0, keyeventf_keyup, 0)
        return "Toggled desktop view (Win+D)."
    except Exception as exc:
        return f"Could not toggle desktop: {exc}"


def take_screenshot() -> str:
    try:
        import mss
        from PIL import Image
    except ImportError:
        return "Screenshot needs mss and Pillow. Run Setup-App.bat first."
    out_dir = Path.home() / "Pictures" / "Jarvis"
    out_dir.mkdir(parents=True, exist_ok=True)
    out_path = out_dir / f"jarvis-{datetime.now().strftime('%Y%m%d-%H%M%S')}.png"
    try:
        with mss.mss() as capture:
            raw = capture.grab(capture.monitors[1])
            image = Image.frombytes("RGB", raw.size, raw.rgb)
        image.save(out_path, format="PNG")
        return f"Saved screenshot to {out_path}"
    except Exception as exc:
        return f"Screenshot failed: {exc}"


def read_clipboard() -> str:
    if os.name != "nt":
        return "Clipboard read is currently implemented for Windows only."
    try:
        proc = subprocess.run(
            ["powershell.exe", "-NoProfile", "-NonInteractive", "-Command", "Get-Clipboard"],
            capture_output=True,
            text=True,
            timeout=10,
            check=True,
        )
        content = proc.stdout.strip()
        if not content:
            return "Clipboard is empty."
        return f"Clipboard:\n{content[:2000]}"
    except (OSError, subprocess.SubprocessError) as exc:
        return f"Could not read clipboard: {exc}"


def list_running_apps() -> str:
    if os.name != "nt":
        return "Running apps list is currently implemented for Windows only."
    try:
        proc = subprocess.run(
            ["tasklist", "/FI", "STATUS eq running", "/FO", "CSV", "/NH"],
            capture_output=True,
            text=True,
            timeout=10,
            check=True,
        )
        names: list[str] = []
        seen: set[str] = set()
        for line in proc.stdout.splitlines():
            parts = line.split('","')
            if parts:
                name = parts[0].strip('"')
                if name and name.lower() not in seen:
                    seen.add(name.lower())
                    names.append(name)
        return "Running processes (top 40):\n" + ", ".join(names[:40])
    except (OSError, subprocess.SubprocessError) as exc:
        return f"Could not list running apps: {exc}"


def web_search(query: str, site: str = "google") -> str:
    from urllib.parse import quote_plus

    q = query.strip()
    if not q:
        return f"Usage: /{site} <search text>"
    encoded = quote_plus(q)
    url = f"https://www.youtube.com/results?search_query={encoded}" if site == "youtube" else f"https://www.google.com/search?q={encoded}"
    webbrowser.open(url)
    return f"Opened {site.title()} search for: {q}"


def speak_locally(text: str) -> str:
    if os.name != "nt":
        return "Local built-in speech output is currently implemented for Windows only."
    # Pass the speech text through base64 data, not shell quoting, and invoke PowerShell without a shell.
    import base64

    encoded_text = base64.b64encode(text.encode("utf-8")).decode("ascii")
    script = (
        "Add-Type -AssemblyName System.Speech; "
        f"$t=[Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('{encoded_text}')); "
        "$v=New-Object System.Speech.Synthesis.SpeechSynthesizer; $v.Speak($t); $v.Dispose()"
    )
    encoded_script = base64.b64encode(script.encode("utf-16le")).decode("ascii")
    try:
        subprocess.run(
            ["powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded_script],
            check=True,
            timeout=120,
        )
        return "Spoken locally using Windows text-to-speech."
    except (OSError, subprocess.SubprocessError) as exc:
        return f"Windows speech output failed: {exc}"


def listen_once(cancel_event=None) -> str:
    """Listen for one English phrase using a local Vosk model; audio never leaves the PC."""
    try:
        import sounddevice as sd
        from vosk import KaldiRecognizer, Model, SetLogLevel
    except ImportError as exc:
        raise RuntimeError("Voice packages are missing. Run Setup-Voice.bat first.") from exc
    if not VOICE_MODEL_DIR.is_dir():
        raise RuntimeError("Offline speech model is missing. Run Setup-Voice.bat first.")

    SetLogLevel(-1)
    model = Model(str(VOICE_MODEL_DIR))
    device = sd.query_devices(kind="input")
    sample_rate = int(device["default_samplerate"])
    recognizer = KaldiRecognizer(model, sample_rate)
    audio_queue: queue.Queue[bytes] = queue.Queue()

    def on_audio(indata, _frames, _timing, status):
        del _frames, _timing
        if status:
            pass  # Device overflow warnings do not contain user audio.
        audio_queue.put(bytes(indata))

    print("Listening once… speak a short command in English. Audio stays on this computer.")
    started = time.monotonic()
    with sd.RawInputStream(samplerate=sample_rate, blocksize=8000, dtype="int16", channels=1, callback=on_audio):
        while time.monotonic() - started < 25 and not (cancel_event and cancel_event.is_set()):
            try:
                chunk = audio_queue.get(timeout=0.5)
            except queue.Empty:
                continue
            if recognizer.AcceptWaveform(chunk):
                phrase = json.loads(recognizer.Result()).get("text", "").strip()
                if phrase:
                    return phrase
    if cancel_event and cancel_event.is_set():
        raise RuntimeError("Listening stopped.")
    phrase = json.loads(recognizer.FinalResult()).get("text", "").strip()
    if not phrase:
        raise RuntimeError("I didn't catch speech. Try /listen again and speak clearly.")
    return phrase


def model_config(provider: str | None = None) -> dict[str, str | bool]:
    """Resolve supported chat providers without exposing API keys to the browser."""
    selected = (provider or DEFAULT_PROVIDER).strip().lower()
    if selected not in {"ollama", "openai", "google", "custom"}:
        raise ValueError("Choose Ollama, OpenAI, Google, or Custom provider.")
    same_as_default = selected == DEFAULT_PROVIDER
    endpoint_env = {
        "ollama": "JARVIS_OLLAMA_URL",
        "openai": "JARVIS_OPENAI_URL",
        "google": "JARVIS_GOOGLE_URL",
        "custom": "JARVIS_MODEL_URL",
    }[selected]
    default_urls = {
        "ollama": "http://127.0.0.1:11434/v1/chat/completions",
        "openai": "https://api.openai.com/v1/chat/completions",
        "google": "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
        "custom": "",
    }
    model_env = {
        "ollama": "OLLAMA_MODEL",
        "openai": "OPENAI_MODEL",
        "google": "GEMINI_MODEL",
        "custom": "JARVIS_MODEL",
    }[selected]
    default_models = {"ollama": "llama3.2", "openai": "gpt-4o-mini", "google": "gemini-2.5-flash", "custom": ""}
    key_envs = {
        "ollama": ("OLLAMA_API_KEY",),
        "openai": ("OPENAI_API_KEY", "JARVIS_OPENAI_API_KEY"),
        "google": ("GEMINI_API_KEY", "GOOGLE_API_KEY", "JARVIS_GOOGLE_API_KEY"),
        "custom": (),
    }[selected]
    url = os.environ.get(endpoint_env, "").strip() or default_urls[selected]
    model = os.environ.get(model_env, "").strip()
    if not model and same_as_default:
        model = os.environ.get("JARVIS_MODEL", "").strip()
    model = model or default_models[selected]
    key = next((os.environ.get(name, "").strip() for name in key_envs if os.environ.get(name, "").strip()), "")
    if not key and same_as_default:
        key = os.environ.get("JARVIS_API_KEY", "").strip()
    if selected == "custom" and not key:
        key = os.environ.get("JARVIS_API_KEY", "").strip()
    if selected in {"openai", "google"} and not key:
        key = os.environ.get("JARVIS_API_KEY", "").strip() if same_as_default else ""
    return {"provider": selected, "url": url, "model": model, "key": key, "key_required": selected != "ollama"}


def ask_model(text: str, provider: str | None = None) -> str:
    try:
        config = model_config(provider)
    except ValueError as exc:
        return str(exc)
    if not config["url"] or not config["model"]:
        return "Configure an OpenAI-compatible chat endpoint and model in the environment."
    if config["key_required"] and not config["key"]:
        return f"Add the API key for {config['provider']} in this Windows session, then restart Jarvis. Keys are never saved by this app."
    HISTORY.append({"role": "user", "content": text[:8000]})
    payload = {
        "model": config["model"],
        "messages": [{"role": "system", "content": SYSTEM_PROMPT}, *HISTORY[-20:]],
        "temperature": 0.4,
    }
    headers = {"Content-Type": "application/json"}
    if config["key"]:
        headers["Authorization"] = "Bearer " + str(config["key"])
    req = urllib.request.Request(str(config["url"]), data=json.dumps(payload).encode(), headers=headers, method="POST")
    try:
        with urllib.request.urlopen(req, timeout=90) as response:
            data = json.loads(response.read().decode("utf-8"))
        answer = str(data["choices"][0]["message"]["content"]).strip()
        HISTORY.append({"role": "assistant", "content": answer})
        return answer
    except (urllib.error.URLError, TimeoutError, KeyError, IndexError, json.JSONDecodeError) as exc:
        HISTORY.pop()
        return f"I couldn't reach the configured {config['provider']} model: {exc}"


def help_text() -> str:
    return """Built-in commands (no dashboard):
  /status                 Show this computer's OS and optional live resource metrics
  /time                   Show local date and time
  /files [folder]         List a folder (defaults to your home folder; read-only)
  /open <app|site>        Launch allowlisted apps (notepad, paint, chrome, edge, terminal, settings, youtube, ...)
  /search <query>         Open Google search in your default browser
  /youtube <query>        Search YouTube in your default browser
  /volume up|down         Adjust Windows system volume
  /mute                   Mute or unmute Windows audio
  /play | /next | /prev   Media playback controls (Windows)
  /screenshot             Save a PNG screenshot to Pictures\\Jarvis
  /desktop                Toggle desktop view (Win+D, Windows)
  /lock                   Lock the Windows screen
  /clipboard              Show current clipboard text (read-only, Windows)
  /apps                   List running Windows processes (read-only)
  /say text               Speak text locally with Windows TTS
  /listen                 Listen once using the offline English speech model
  /clear                  Clear chat context
  /help                   Show this list
  /quit                   Exit Jarvis

Normal text is sent to your configured AI model. Model output cannot execute commands.
Phone control is not yet implemented; it requires a separately installed Android companion app."""


def handle_command(text: str) -> str | None:
    text = re.sub(r"^(?:hey\s+)?jarvis[\s,:-]*", "", text.strip(), flags=re.IGNORECASE)
    lowered = text.strip().lower()
    if lowered in ("/quit", "/exit", "quit", "exit"):
        return "__QUIT__"
    if lowered == "/help":
        return help_text()
    if lowered == "/status" or lowered in ("system status", "computer status", "show system status"):
        return system_status()
    if lowered == "/time" or lowered in ("what time is it", "what's the time", "what is the date"):
        return datetime.now().astimezone().strftime("Local time: %A, %d %B %Y, %I:%M %p %Z")
    if lowered == "/clear":
        HISTORY.clear()
        return "Chat context cleared."
    if lowered == "/files" or lowered == "list files":
        return list_files()
    if lowered.startswith("/files "):
        return list_files(text[7:].strip().strip('"'))
    if lowered.startswith("/open "):
        return open_app(text[6:].strip())
    all_openable = set(WINDOWS_APPS) | set(MAC_APPS) | set(LINUX_APPS) | set(WINDOWS_URIS) | set(WEB_SHORTCUTS)
    if lowered.startswith("open ") and lowered[5:] in all_openable:
        return open_app(text[5:].strip())
    if lowered in ("open browser", "open my browser"):
        return open_app("browser")
    if lowered.startswith("/search "):
        return web_search(text[8:], "google")
    if lowered.startswith(("search for ", "google ")):
        prefix = 11 if lowered.startswith("search for ") else 7
        return web_search(text[prefix:], "google")
    if lowered.startswith("/youtube "):
        return web_search(text[9:], "youtube")
    if lowered in ("/volume up", "volume up", "increase volume", "louder"):
        return media_action("volume_up", times=5)
    if lowered in ("/volume down", "volume down", "decrease volume", "quieter"):
        return media_action("volume_down", times=5)
    if lowered in ("/mute", "mute", "unmute", "toggle mute"):
        return media_action("volume_mute")
    if lowered in ("/play", "/pause", "play pause", "pause music", "resume music"):
        return media_action("play_pause")
    if lowered in ("/next", "next song", "next track"):
        return media_action("next_track")
    if lowered in ("/prev", "/previous", "previous song", "previous track"):
        return media_action("prev_track")
    if lowered in ("/screenshot", "take screenshot", "take a screenshot"):
        return take_screenshot()
    if lowered in ("/desktop", "show desktop", "minimize all"):
        return show_desktop()
    if lowered in ("/lock", "lock screen", "lock pc", "lock computer"):
        return lock_screen()
    if lowered in ("/clipboard", "read clipboard", "show clipboard"):
        return read_clipboard()
    if lowered in ("/apps", "running apps", "list apps"):
        return list_running_apps()
    if lowered.startswith("/say "):
        return speak_locally(text[5:].strip())
    if lowered == "/say":
        return "Usage: /say text you want spoken"
    return None


def main() -> None:
    print("\nJARVIS · COMMAND MODE")
    print("No dashboard. Type /help for commands, /listen for one offline voice request, or /quit to exit.")
    print("This starter does not control your phone or execute arbitrary commands.\n")
    while True:
        try:
            text = input("You: ").strip()
        except (EOFError, KeyboardInterrupt):
            print("\nJARVIS: Goodbye.")
            break
        if not text:
            continue
        if text.lower() == "/listen":
            try:
                heard = listen_once()
            except Exception as exc:
                say(f"Voice input error: {exc}")
                continue
            print(f"Heard: {heard}")
            if heard.strip().lower() in ("stop", "cancel", "never mind"):
                say("Okay, cancelled.")
                continue
            result = handle_command(heard)
            if result == "__QUIT__":
                say("Goodbye.")
                break
            if result is None:
                result = ask_model(heard)
            say(result)
            speech_result = speak_locally(result)
            if not speech_result.startswith("Spoken locally"):
                say(speech_result)
            continue
        result = handle_command(text)
        if result == "__QUIT__":
            say("Goodbye.")
            break
        if result is not None:
            say(result)
            continue
        say(ask_model(text))


if __name__ == "__main__":
    main()
