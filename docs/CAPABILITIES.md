# VJ capability roadmap and verification matrix

Research benchmarks, accessed December 21, 2026:
- GPT-6 Astra: https://openai.com/index/gpt-6-astra/
- GPT-6.3 Astra: https://developers.openai.com/api/docs/models/gpt-6.3-astra
- Skydive: https://openai.com/index/meet-skydive/
- ChatGPT tools: https://help.openai.com/en/articles/9260256-chatgpt-capabilities-overview
- Android accessibility: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService

VJ is an independent implementation of useful capabilities, not a clone or a frontier model. OpenAI's own models, training weights and real-time desktop control are not included. Android restricts what one app can do in another. Use standard Android APIs, authorized sessions, and suitable free/local models where possible.

| Capability | Current implementation | Next verification / development |
|---|---|---|
| Conversation, coding, translation | Model-connected chat, local conversation history. Model quality depends on selected backend. | Real inference testing, multilingual QA, code sandbox (not implemented). |
| Persistent reasoning and actions | Explicit command parser, bounded cart state machine, model-suggested allowlisted commands, confirmation. | General structured tool planner, retries, task checkpointing. |
| Voice | Android speech recognizer handoff, transcript, optional TTS. | Device mic tests, interruption-aware low-latency streaming; no continuous live mode yet. |
| Photos and camera | Gallery attachment, still camera thumbnail, model image payload. | On-device vision tests, real-time live camera not implemented. |
| Screen understanding | Explicit opt-in, visible Zomato-only accessibility session; data stays local. | Physical Zomato test; extend safe app-specific adapters; live camera/screen overlay annotations not implemented. |
| Tap, type, scroll | Bounded Zomato node actions, exact restaurant and item matches, add once and verify cart signal. | UI can vary; stop on ambiguous controls and customization. No checkout or payment. |
| Memory | Local explicit preference save/show/forget, conversation history. | Retrieval/semantic memory and permission review. |
| Research | Wikipedia-backed linked article extracts; browser query. | Multi-source web retrieval, primary-source validation, cited synthesis. |
| Office/PDF | Bounded OOXML text extraction for DOCX, XLSX, PPTX; PDF first page image only; text/image uploads. | Basic editable DOCX and PDF exports added; full PDF extraction/OCR and spreadsheet/presentation creation remain. |
| Image generation/editing | Optional OpenAI-compatible image endpoints; generated image preview and PNG export. | Needs a compatible local or authorized remote model and real-provider validation. |
| Audio/video understanding | Optional audio transcription endpoint; four sampled video frames as a contact sheet. | Real-provider tests; full video/audio understanding and streaming are not implemented. |
| Data analysis and creation | Text, basic editable Word and paginated PDF export. | Sandboxed computation, spreadsheet and presentation creation. |
| Phone actions | Open app, browser search, alarms, timers, reminders. | Android emulator checks and real-device verification. |
| Testing | JVM command and simulated cart tests; Android instrumentation workflow. | Require green emulator tests before providing an installation build. Nano inference and live Zomato remain real-device gates. |

## 1.3 privacy gate

Separate offline APK strips Internet permission, denies model endpoints and direct research, uses encrypted Keystore-backed local storage, disables backup and protects the chat window. Standard flavor prompts before each remote inference request; history and memory are not included by default. Emulator checks verify encryption, migration, data deletion, backup and screen flags, absence of Internet permission in offline flavor, and remote consent. Real Nano inference and phone compatibility remain unverified. External apps may independently use their own networks.

## 1.4 diagnostics and reduced-permission starter

Encrypted local test reports retain up to 300 structured events, exclude raw personal data, and can be reviewed, exported, paused or cleared manually. A new starter manifest removes the AccessibilityService and microphone permission in addition to Internet permission; automatic cart tasks are disabled. This is reduced functionality, not a bypass of Play Protect or a claim of Play approval. Only starter installation artifacts are published in CI.
