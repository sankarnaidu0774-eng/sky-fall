# JARVIS full-stack architecture (Milestone 1)

```text
Windows browser console
      │ loopback HTTP (127.0.0.1 only)
       ▼
Python app_server.py ── chat → provider adapter (Ollama, OpenAI, Google Gemini, or custom)
      ├── listen button → Vosk speech-to-text (local mic, local model)
      │                    └── response → Windows SAPI TTS
      ├── inspect screen → one screenshot after explicit consent → configured cloud vision model
      └── allowlisted local commands (read status/time/files; open known apps)

Next: Windows screen/action agent → typed action proposal → user confirmation → executor
Next: Android companion → authenticated encrypted pairing → user-granted accessibility/capture
```

The backend does not accept arbitrary shell commands. Chat text is passed to the configured chat model but is never interpreted as executable code. Screen capture is an explicit, one-shot operation; the image is transmitted only after consent. The default service binds to loopback and has no network pairing yet.

Actions should be modeled as a small schema, validated locally, presented to the user, and executed only after confirmation. Sensitive operations (messages, deletion, payments, credentials, account/settings changes) must always require confirmation. The model must never receive authority to bypass this gate.
