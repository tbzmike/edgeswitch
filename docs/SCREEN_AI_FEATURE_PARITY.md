# Screen AI feature parity roadmap

Reference: Arc for Android's [official product overview](https://arcassistant.app/android/) and [Google Play feature list](https://play.google.com/store/apps/details?id=com.rethink.arc). This is an original EdgeSwitch implementation of comparable capabilities, not a copy of Arc's code, artwork, brand or community content.

## User experience
- Use the existing EdgeSwitch panel (all modes); on explicit Screen AI invocation, capture the current permitted foreground app only. Android's own accessibility authorization is required. Keep an optional reviewed text editor, not a mandatory copy/paste step.
- Offer summary, writer/grammar/reply/post, screen chat, read aloud, extract, save content, flashcards, and custom action tools from one action-first native screen.
- Keep offline text-to-speech, local extraction, and the private library. Cloud features use the existing limited free backend; always show the reviewed request before upload. No background screen collection or model work.
- Explicitly selected local Info Vault entries can personalize writing, never automatically included.
- Original starter actions, user-created reusable prompts and opt-in JSON import/export. Any future community library requires a moderated service, provenance, privacy review, and explicit installation.

## Remaining parity milestones (not yet shipped)
- Screen-image capture and local OCR under explicit screen capture authorization; optional visual AI with exact preview and separately verified provider support. Preserve secure windows and sensitive app exclusions.
- Contextual writer: separately authorize capture of a safe focused edit field and the surrounding permitted screen; revalidate the exact field before the user explicitly inserts a reviewed draft. Never send/publish or alter another field automatically.
- Improve structured extraction for contacts, calendar, reminders, maps and meeting links by offering Android's standard confirmation flows. OTP/passwords remain protected rather than uploaded or persisted.
- Explicitly saved and resumable chat/summary history, categories, optional source metadata, reading queue, and flashcard study progress. No raw screen data persisted unless user explicitly saves.
- Optional language, speed and pitch controls, user-started audio playback with notification Stop and release idle resources.
- Call recording analysis via user-selected audio files only, after consent and provider configuration; no intercepting calls or automatic surveillance. Optional later user-enabled processing of authorized recordings, not live call recording.
- Optional safe backup/export, and community sharing with explicit user approval. No paid plan activated without approval.
- Android 11–13 support requires a separately authorized system screen-capture route with reliable protection of secure content; do not misstate current Android 14+ text reading support.

Every milestone must be versioned and verified in real Android emulators before release. Physical devices remain separate.
## Implementation research

- For OCR on FOSS/non-Google ROMs, prefer a source-buildable Apache-licensed Tesseract4Android/Leptonica and a pinned language model, or ONNX-compatible RapidOCR model with verified upstream licenses. Never depend on an always-running service or mandatory Play Services download. [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android), [RapidOCR](https://github.com/rapidai/rapidocr). User requests optional dormant resource usage; load and release on explicit OCR only.
- For cloud visual analysis, the existing Groq provider has documented Qwen3.8 27B image+text inference. Use only a separately verified image endpoint and exact reviewed image preview; quota guard must reserve per-request image tokens before network use and reject oversized/sensitive captures. [Official vision docs](https://console.groq.com/docs/vision).
- For user-selected existing audio recordings, Groq documents Whisper models and multipart transcription. Keep explicit audio selection, duration/size limits, shared free speech quota with server-side hard stops, and opt-in transcript analysis. Do not intercept live calls or start background recording. [Official speech-to-text docs](https://console.groq.com/docs/speech-to-text).
- Local chat persistence is implemented behind explicit save in the action-first prepatch; verify and document before claiming feature parity.
