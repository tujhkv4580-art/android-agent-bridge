# Samsung in-call AI (Live Translate, Text call, Call screening) and agents

Research date: **5 December 2026**. Target device: Samsung Galaxy phones (One UI).

## What exists

| Feature | What it does | Languages (Samsung sources) |
|---------|--------------|------------------------------|
| **Live Translate** (Call assist) | Two-way on-device translation during a call in the Samsung Phone app, and in some third-party apps (WhatsApp, Telegram, Signal, Meet…). Shows a transcript on screen. | 22 languages. **Hebrew is not included.** |
| **Bixby Text call** | Bixby answers with a synthetic voice and shows the caller's words as text. You type a reply and Bixby reads it aloud. | Korean, English, French, German, Italian, Spanish (more on some builds). **No Hebrew.** |
| **Call screening** | AI screens unknown callers with a live transcription (One UI 8.5+, Android 16). | 13 languages. **No Hebrew.** |

Sources:
- Samsung US, Live translate: https://www.samsung.com/us/support/answer/ANS10000935/
- Samsung Israel Galaxy AI FAQ (language lists, July 2026): https://www.samsung.com/il/galaxy-ai/
- Samsung community moderator (Feb 2026): "there is no scheduled date for adding Hebrew to AI Live Translate": https://community.samsung.com/il/conversations/74aa2e/Urgent-Request-Hebrew-Support-for-Galaxy-AI-Live-Translate/r2_21547347
- Samsung US, Text call: https://www.samsung.com/us/support/answer/ANS10003690/
- Samsung US, Call screening: https://www.samsung.com/us/support/answer/ANS10010345/
- Third-party app support: https://www.androidauthority.com/samsung-live-translate-supported-apps-3465976/

## Is there an API?

**No public one that we could find.** Samsung documents these as user features toggled under Settings > Galaxy AI > Call assist, or Phone > Settings. No developer API, intent or Bixby Routines action exposes the transcript or lets an app send a reply. Samsung's developer portal does not list a Live Translate SDK. Modes & Routines can open apps and change some settings, but we found no documented action that starts Live Translate or Text call. Treat any claim of an "official connector" as unverified.

Android itself also blocks third-party apps from recording call audio. So a bot cannot "listen" to a normal cellular call except through what the system UI shows on screen.

## What is realistic

The only practical path without external services is **screen-level**, through this bridge's accessibility service:

1. **The user** starts or answers the call and turns on Text call or Live Translate. This bridge can call `answer_call`, but only after on-phone approval.
2. The recipe [`samsung-text-call-relay.json`](../recipes/samsung-text-call-relay.json) runs `read_texts` to read the transcript bubbles on screen and send them to the bot.
3. The bot suggests a reply. Typing it into the Text call box and tapping *Send* needs Approve on the phone, every time.

Limits:
- Works only in **supported languages**, so for now English (and the others above), **not Hebrew calls**.
- Polling is every 10+ seconds, which is too slow for a natural conversation. This is an assistant for *you*, not an autonomous caller.
- The in-call UI package and view ids change between One UI versions. **Untested on a device.**
- Consent: transcribing a call can require the other side's consent. Text call and Call screening announce themselves to the caller.

## For Hebrew calls

Use a voice agent that is built for calls instead: the guarded Twilio + Grok Voice bridge in [grok-personal-automations/israel-phone-bridge](https://github.com/tujhkv4580-art/grok-personal-automations/tree/main/israel-phone-bridge). It needs Twilio (an external service), and Hebrew quality must be tested in a simulated call first.

If Samsung adds Hebrew to Live Translate or Text call, the screen-level recipe above should work without code changes. Only the button texts would need checking.
