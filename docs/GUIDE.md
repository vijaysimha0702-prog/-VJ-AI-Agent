# VJ Guide Local for 64-bit Android 14 and newer

VJ Guide is a private Android assistant. The interaction design follows the [Skydive demonstration](https://openai.com/index/meet-skydive/) and [desktop controls](https://help.openai.com/en/articles/20001745-using-skydive-on-mac-and-windows). VJ runs its own Android code. It has no access to Skydive, GPT model weights, ChatGPT account history, or a ChatGPT subscription.

## Screenshots in Guide Local

Beta 6 allows screenshots in chat and Screen Guide. Use the normal Android screenshot shortcut. **Menu → Block screenshots** protects these windows again. Select **Menu → Allow screenshots** to turn capture back on. VJ remembers the choice on your phone. It requests that Android hide the app preview in Recents with either setting.

When screenshots are enabled, a device recording or screen share can also show VJ, including your conversation, notes or a shared screen preview. Android saves screenshots outside VJ. They may sync through your photo app. Deleting VJ data does not remove screenshots. VJ does not take or upload screenshots automatically. This setting only affects VJ's own windows.

## Screen Guide in beta 6

Enter an app command in Screen or Chat. For example, type or say **Open Zomato and place an order for Chicken Biryani from Paradise**. The button changes to **Review**. The arrow and keyboard Send work too. During an active share, **Continue** ends sharing before opening the search review. **Cancel** leaves sharing active. With a name entered, **Search** requests a Zomato search. With both fields empty, **Open Zomato** opens the app. You still select the branch, add the dish, place the order and pay yourself.

For a literal screen label, use **Find** first, for example **Find Open Zomato**. Text selected in **Labels** stays a label even if it sounds like an instruction. Zomato review leaves any existing chat draft untouched.

## What changed in beta 5

- Tap **Voice → Turn on**. For 15 minutes you can pull down notifications and tap **Speak to VJ** for another command from any app. Each tap brings VJ to the foreground. The mic is off between commands. Swipe the notification away or use **Voice → Turn off**. The shortcut does not control the other app.
- Say **Open Wi-Fi settings** to open a panel. Say **Open YouTube and search for Java** or **Open Maps and search for Hyderabad** and confirm the search. Use **Ask VJ** before a question for local AI. Existing drafts and attachments always need review.
- A reviewed plan accepts **Run step**, **Done**, **Pause**, **Resume**, **Retry** and **Stop**. Done records your confirmation of the result.
- In **Screen**, say **Find Battery**. Tap Start and share one app if you have not started a session. During a session, say **Find Storage** to search the preview. **Labels** lists text detected locally. No mic or screen text goes in automatic logs. These controls do not tap other apps.
- Say **Zomato search for Paradise**. Review the name and choose **Search**. VJ asks the installed Zomato app for an Android search action. If unavailable, an explicit choice lets you copy the query to the system clipboard and open Zomato. Paste it yourself. Other clipboard users may have access. Review the dish, then tap Add yourself. No order or payment is placed.
- New log entries identify the app version and distinguish missing text from an unreadable frame, duplicate matches and a unique match. Historical entries lack a per-event version.

## Using the app

1. Open **VJ Guide Local**. Type in the blue bar or tap the microphone. Recognized navigation can open an app immediately. For other dictation, review the draft and press the up arrow. VJ never runs partial dictation.
2. Try **What time is it then open Camera**. Review both commands and tap **Start plan**. Tap **Run step** and check the result before pressing **Done**. The square button stops VJ. It cannot reverse a previous action in another app.
3. For a screen hint, type **Point to Battery** or select **Screen**. Choose **Start** and grant Android permission to share one app. Use a non-sensitive screen such as Settings. Return via the notification to see the last sampled frame. The preview is a snapshot. The underlying screen may have changed.
4. **Float** opens a small movable status window on supported phones. Android controls its size and position. Use the notification if floating mode is unavailable. The status shows a region only. The private screen image stays in the full preview.
5. **Logs** opens local diagnostics. Check **View / export report** before manually saving a copy. Automatic events omit content. Manual notes and device information appear in the unencrypted export. Keep it private.
6. Use **Menu → Add Quick Settings tile** to request a shortcut. Use **Menu → Settings → Delete all local private data** to reset the vault. Leave earlier VJ apps installed to preserve their data. The new app has a separate vault. [Installation and updates](SIGNING.md).

## Feature comparison

| # | Capability | VJ implementation and limits |
|---|---|---|
| 1 | Launch during work | Launcher and optional Android Quick Settings tile. Opening VJ grants no microphone or sharing permission. |
| 2 | Floating command bar | The blue top bar minimizes and expands. Drag the small VJ handle sideways. Voice, typing and the black Stop control share the bar. |
| 3 | Voice and text | English, Telugu or Hindi on-device dictation where Android supports them. The local phone command vocabulary is English. Tap Mute to end listening. Ctrl+D also toggles dictation in chat on a hardware keyboard. |
| 4 | Response cards and colors | Choose **Menu → Answer colors** or type **black background**, **white background**, **yellow text**, or **blue text**. |
| 5 | Personal instructions | **Menu → Custom instructions** applies encrypted local reply preferences when on-device AI is available. |
| 6 | Phone tools | Local time, installed app launch, browser and YouTube search, map queries, Wi-Fi and other Settings panels, Clock alarms and timers, local reminders. Other apps handle their own network activity. |
| 7 | Multi-step work | Join two to six supported commands with **then**. Review each step. Pause, resume, retry, stop or edit a pending step. A failed launch or cancelled reminder cannot advance to Done. |
| 8 | Change instructions | Tap Edit before running a step or type **Change step to Open Wi-Fi settings**. Change a screen label with **Find** during a share. |
| 9 | Review consequential actions | **Dial 1234567890**, **Draft a message Running late**, and **Create a calendar event for Review** ask before opening another app. The user completes any call, send or save. |
| 10 | Screen awareness | Android MediaProjection, bundled Latin OCR and local label matching. Android protects some windows. No password screens, payment pages or personal details should be shared. |
| 11 | Pointing | A unique label gets a box, arrow and approximate position. Missing or duplicate labels produce guidance. The pointer is drawn on the private preview. |
| 12 | Drawing and notes | Trace on the preview, type a temporary Note, restore Pointer or Clear all markings. The preview and notes are transient. |
| 13 | Screen questions | Ask uses recognized text with supported on-device Gemini Nano. It cannot invoke tools from a screen answer. No online fallback. |
| 14 | Speed | Deliberate, Balanced and Fast change the minimum screen reading interval. Device load and screen changes affect actual speed. |
| 15 | Session limits | Screen sharing uses a visible countdown, pauses halfway and stops after two minutes. Pause drops the frame and detaches the capture surface. |
| 16 | Stop and take over | The black square, Escape in the foreground, and capture notification controls stop work. Late chat output after Stop is discarded. The operating system or AI runtime may finish work already submitted. |
| 17 | Shopping guidance | Try **Open Zomato and search for restaurant Paradise and add Chicken Biryani to cart**. Use **Guide me** to track the restaurant, then the dish on a shared Zomato screen. The user searches, picks the branch and taps Add. VJ Guide cannot add, pay or order. |
| 18 | Diagnostics and feedback | Encrypted local events, error codes, elapsed time, user-added notes, preview and manual export. Reports never upload automatically. |
| 19 | General desktop control | Unavailable. There is no global input injection, autonomous click or typing across arbitrary apps, or assistant takeover of the keyboard. |
| 20 | Streaming model and safety | VJ uses sampled OCR, local voice and command checks. Continuous audio/video inference, proprietary monitors, desktop speed tiers and performance claims are outside this build. |

## Verification boundaries

Use the GitHub Actions run corresponding to the exact commit. The **Test guide** job builds and installs the APK on an Android 14 emulator. The instrumentation distinguishes actual foreground transitions and scheduled alarms, intercepted intents, synthetic OCR fixtures, simulated permission results, and a fake on-device model. CI screen sharing uses only the empty emulator with no accounts. The local JVM cart workflow suite uses synthetic screens. No test places a real order.

A physical Samsung device is required to verify vendor permissions, model readiness, dictation quality, shortcuts, Play Protect acceptance and compatibility with installed third-party applications. Leave Play Protect enabled. Stop installation if it warns. A debug APK is for evaluation and is not a store-signed production release.

### Spoken navigation

Tap the microphone once and say “Open Wi-Fi settings” or “Open Zomato”. The final speech result can open an app, show a settings screen, or bring up a review. Other dictation stays in the editor. The mic stops when the command ends or VJ leaves the foreground. Use **Voice navigation** for information about Google's separate Voice Access shortcut for cross-app commands. It requires its own permission and has its own privacy settings. Guide Local itself cannot tap another app.

### Optional VJ Agent Private test

The separate offline release keeps the original Android ID com.vj.agent.offline. Keep Play Protect on. Stop if installation or access is blocked by the system. No installation or accessibility consent is needed to continue using Guide Local.

1. In VJ Agent Private, tap the mic and say “Zomato, add Chicken Biryani from Paradise to cart”. Replace both names with the exact ones on the menu. You can also open **Zomato cart** and type both names.
2. Check the fields. If **Check setup** appears, read the permission explanation. The optional VJ Cart Assistant uses Android Accessibility, which is a sensitive permission. Only enable it if you trust this build. Return and review both fields again. Enabling the service starts no shopping task.
3. Choose **Find and add one**. Keep the phone unlocked and Zomato in front. Use **Pause** or **Stop VJ** at any point. The task ends after 90 seconds or if it detects a different app. To revoke access, disable VJ Cart Assistant in Android Accessibility. VJ has no Internet permission. Zomato uses its own network and account.
4. Check the item in Zomato yourself. The task attempts one Add, never orders or pays. It stops when the restaurant, dish, or controls are unclear, or when a sensitive step is detected. Logged metadata is local. **Logs** shows diagnostic stages. Review the contents before sharing a test report. No recording, transcript, or screen text is automatically included in the log. A spoken app command can appear in encrypted chat history.

The Android test uses a disposable instrumented menu with real Android controls. It does not sign into Zomato or establish that a particular live menu layout is supported. Voice routing tests use simulated speech results. A real phone is required to test the microphone, language packs, Play Protect, and real Zomato compatibility.
