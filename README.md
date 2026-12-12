# Android Agent Bridge

**Give your AI agent (for example a [Grok Bot](https://grok.com) routine) safe, narrow access to your own Android phone: a small accessibility action API (read screen, tap, type, scroll) that only works in apps you allow, with on-phone approval for anything that books, cancels, pays or sends.**

> Status: **v0.2.0-nosms.** SMS forwarding and call control were removed: the app has no SMS, phone or call permissions. The APK builds with Gradle, and the action API was tested end to end on a Samsung Galaxy phone (Android 14/15, One UI) over a private Tailscale network: `read_screen`, `open_app`, `read_screen`.
>
> **Setup guide:** [docs/SETUP.md](docs/SETUP.md) (English) · [docs/SETUP.he.md](docs/SETUP.he.md) (עברית). Download the APK from the [Releases](../../releases) page. Earlier checks: [docs/verification.md](docs/verification.md).

## Why

Agents are good at deciding *what* to do, but many everyday chores live only inside phone apps: an SMS with an appointment, a daily check-in button, an earlier appointment slot. This bridge lets the agent see and act, while the phone owner keeps hard control.

## How it works

```mermaid
flowchart LR
  subgraph Phone
    Svc[AccessibilityService] --> Gate{SafetyGate<br/>kill switch, app allowlist,<br/>sensitive-word check}
    Gate -->|state-changing| Ask[Approve or Deny<br/>notification]
    Gate --> Act[read screen, tap, type,<br/>scroll, back]
    Log[(Local action log)]
  end
  Svc -->|poll, HMAC verified| Relay[Command relay<br/>relay/bridge_relay.py]
  Bot[Grok Bot] -->|enqueue command or recipe| Relay
  Act -->|results| Hook
  Hook --> Bot
```

1. **No SMS access.** This version does not read or forward SMS and asks for no SMS permission.
2. **Action API.** While the accessibility service is enabled, the phone polls a commands URL. The response must carry a valid HMAC signature. Each command or recipe step runs only if it passes the safety gate. Results are POSTed back.
3. **Recipes.** Declarative JSON flows in [`recipes/`](recipes/), for example:
   - [`aliexpress-daily-coins.json`](recipes/aliexpress-daily-coins.json): a daily check-in that never buys or redeems.
   - [`maccabi-earlier-appointment-check.json`](recipes/maccabi-earlier-appointment-check.json): **look only**, so the bot can ask you in chat.
   - [`maccabi-swap-appointment.json`](recipes/maccabi-swap-appointment.json): runs only after you approve in chat, and needs a second Approve on the phone.
   - [`speedy-prepare-call.json`](recipes/speedy-prepare-call.json): opens Speedy (ספידי), types the approved company and reason, and **stops**. It never types an ID and never starts the call.
   - [`speedy-start-call.json`](recipes/speedy-start-call.json): taps start only after a second chat yes, and needs on-phone Approve. Speedy terms may forbid extra automation; see the skill notes.

   The bot fills in `{{placeholders}}` before it queues a recipe.

## Safety model (the important part)

| Layer | What it does |
|-------|--------------|
| Kill switch | On by default. While on, nothing is forwarded and no command runs. |
| App allowlist | The service reads or acts only when the foreground app's package is listed. |
| Human approval | A tap needs Approve in a notification when the recipe sets `confirm: true`, or when the target text matches a built-in English+Hebrew sensitive-word list (buy, pay, book, cancel, send, אישור, תשלום, ביטול, החלפת…). Typed submits need it too. No answer within 5 minutes means Deny. The bot cannot turn this off. |
| Signatures | Every request either way is signed with `HMAC-SHA256(secret, "<ts>.<body>")`, with a 5-minute clock skew limit. Command ids give replay protection. HTTPS only. |
| Privacy | OTP codes are masked in screen text. Password fields are sent as `[hidden]`. |
| Local log | `action-log.jsonl` records every command, approval and refusal. You can view it in the app. |
| Passive by design | The service never acts on screen events by itself. It only runs commands you queued. |

## Commands

```json
{"commands": [
  {"id": "c1", "action": "read_screen"},
  {"id": "c2", "action": "tap", "text": "Coins"},
  {"id": "c3", "action": "run_recipe", "recipe": { "name": "...", "steps": [ ... ] }}
]}
```

Actions: `open_app`, `read_screen`, `read_texts`, `tap` (`text` or `id`, `index`), `type` (`value`, `into_text`/`into_id`), `scroll` (`forward`/`backward`), `back`, `home`, `wait`, `wait_for`, `run_recipe`. (`answer_call` and `end_call` are disabled in this version and return `call_control_disabled`.) A step may set `optional`, `confirm` and `reason` (the text shown in the approval notification).

## Setup (sideload)

Full step-by-step guide, including Samsung settings and removal: [docs/SETUP.md](docs/SETUP.md) · [עברית](docs/SETUP.he.md).


1. Open the project in Android Studio (Hedgehog or newer) and let it create the Gradle wrapper. Then **Build > Build APK**.
2. Install the APK on the phone (USB `adb install` or copy the file). This app is **not on Google Play** and is not meant for it: Play restricts the Accessibility API to real accessibility tools.
3. On Android 13 or newer, sideloaded apps get **"restricted settings"**. Go to Settings > Apps > Agent Bridge > ⋮ > *Allow restricted settings*. Then enable **Accessibility > Installed apps > Agent Bridge**.
4. In the app, fill in the webhook URL, the shared secret (16+ chars), the allowed apps and, optionally, the commands URL. Grant permissions, then turn the kill switch **off**.
5. Run the relay where your bot can reach it: `BRIDGE_SECRET=... python3 relay/bridge_relay.py serve`. Put it behind an HTTPS tunnel and set the tunnel URL + `/commands` as the commands URL.
6. Wire it to Grok Bot: see [docs/grok-bot-routine.md](docs/grok-bot-routine.md).

On Samsung phones, also exclude the app from battery optimization (Settings > Battery > Background usage limits). Otherwise polling stops.

## Honest limits and risks

- **App terms of service.** Automating AliExpress, health-fund apps and similar apps may break their terms and can get an account flagged. Use low frequency, look-only recipes where you can, and your own account only.
- **Fragile by nature.** Recipes depend on button texts, which change with app updates and language. Build them interactively with `read_screen`.
- **Sensitive data.** A screen read can include health or financial data. Keep the webhook and relay private.
- **Calls.** Android does not let third-party apps capture call audio. See [docs/samsung-calls.md](docs/samsung-calls.md) for what is and is not possible with Samsung's in-call AI features (short version: no public API, and no Hebrew yet).
- **Secrets** are stored in app-private SharedPreferences. Moving them to the Android Keystore is on the roadmap.

## Repository map

```
app/            Kotlin app (no third-party dependencies)
relay/          Python stdlib relay + HMAC helper + tests
recipes/        Example JSON flows
docs/           Grok Bot wiring, Samsung calls research, verification notes
```

Related: [grok-personal-automations](https://github.com/tujhkv4580-art/grok-personal-automations) and [hebrew-agent-toolkit](https://github.com/tujhkv4580-art/hebrew-agent-toolkit). This repo uses the same OTP masking rules.

## License

MIT.

---

## עברית

**גשר בין סוכן AI לטלפון אנדרואיד שלך:**
- **בלי SMS:** בגרסה הזו אין גישה להודעות SMS ואין הרשאת SMS.
- **פעולות במסך:** דרך מצב נגישות, הסוכן יכול לקרוא את המסך וללחוץ, להקליד ולגלול. זה עובד רק באפליקציות שאישרת.
- **אישור בטלפון:** כל פעולה שמשנה משהו (קביעה, ביטול, תשלום, שליחה) מחכה ללחיצה שלך על "אשר" בהתראה בטלפון.
- **כיבוי מלא:** מתג כיבוי עוצר הכל.
- **מתכונים:** יש מתכונים לדוגמה: איסוף מטבעות יומי באלי אקספרס, בדיקת תור מוקדם במכבי (רק צפייה, ואז הבוט שואל אותך), והכנת שיחה בספידי בלי להתחיל אותה.
- **שימו לב:** האפליקציה מותקנת ידנית (לא מגוגל פליי).
- **הוראות התקנה והסרה:** [docs/SETUP.he.md](docs/SETUP.he.md)
