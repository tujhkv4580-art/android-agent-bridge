# Setup guide: Android Agent Bridge (no-SMS version)

This guide sets up the bridge so **your own** AI agent can read the screen and tap, type or scroll on **your own** Android phone, only inside apps you allow. Anything that books, cancels, pays or sends still needs your **Approve** in a notification on the phone.

> Security first: an accessibility service can see what is on the screen of the apps you allow. Keep the relay private (Tailscale only), keep banking, credit-card and messaging apps **out** of the allowlist, and use the kill switch whenever you are not using the bridge.

Hebrew version: [SETUP.he.md](SETUP.he.md)

## 1. Get the app

**Option A: download.** Download the APK from the [Releases](../../../releases) page and check its SHA-256 against the one in the release notes:

```sh
sha256sum android-agent-bridge-*.apk
```

The public APK is **generic**: it contains no server address, no secret and no allowed apps. You fill these in on the phone (step 5).

**Option B: build it yourself.** You need JDK 17 or newer and the Android SDK (platform 34, build-tools 34.x):

```sh
git clone https://github.com/tujhkv4580-art/android-agent-bridge.git
cd android-agent-bridge
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
```

Optional: to bake your own defaults into a private build, create a file **outside the repo** named `build.properties`:

```properties
commandsUrl=https://YOUR-SERVER.YOUR-TAILNET.ts.net/commands
webhookUrl=https://YOUR-SERVER.YOUR-TAILNET.ts.net/events
secret=YOUR-SECRET
allowedPackages=com.example.app1,com.example.app2
```

and build with `./gradlew assembleDebug -PbridgeProps=/path/to/build.properties`. Without this file all defaults are empty. Never commit `build.properties`, secrets or keystores (they are in `.gitignore`). An APK with baked-in defaults contains your secret: keep it private.

## 2. Create the secret

On the computer that will run the relay:

```sh
python3 -c 'import secrets; print(secrets.token_hex(32))' > secret.txt
chmod 600 secret.txt
```

Use the same secret in the relay and in the app. Do not share it or paste it into chats.

## 3. Run the relay

The relay listens on `127.0.0.1:8787` only:

```sh
export BRIDGE_SECRET="$(cat secret.txt)"
export BRIDGE_DIR="$HOME/bridge-data"
nohup python3 relay/bridge_relay.py serve > relay.log 2>&1 &
```

To keep it running, use a service manager (for example a systemd user service) that reads the secret from the protected file.

## 4. Expose it with Tailscale Serve (not Funnel)

Install Tailscale on the relay computer and on the phone, signed in to **your own** Tailscale account (your tailnet).

```sh
tailscale serve --bg --https=443 http://127.0.0.1:8787
tailscale serve status
```

- **Serve** makes the relay reachable over HTTPS **only for devices in your tailnet**.
- **Do not use `tailscale funnel`**: Funnel publishes the relay to the whole internet.
- Your URLs look like `https://YOUR-SERVER.YOUR-TAILNET.ts.net/commands` and `https://YOUR-SERVER.YOUR-TAILNET.ts.net/events`. Find the exact name with `tailscale status` or in the admin console.

Check from another device in your tailnet: an unsigned request must be refused with 401.

```sh
curl -s -o /dev/null -w '%{http_code}\n' https://YOUR-SERVER.YOUR-TAILNET.ts.net/commands   # expect 401
```

## 5. Install on a Samsung phone

1. **Tailscale:** connect the Tailscale app on the phone. Then Settings > Connections > More connection settings > VPN > ⚙ next to Tailscale > turn on **Always-on VPN**. Set Tailscale's battery usage to **Unrestricted** (Settings > Apps > Tailscale > Battery).
2. **Auto Blocker:** if Settings > Security and privacy > **Auto Blocker** is on, turn it off for the installation only.
3. **Play Protect:** Google Play Protect may block apps that use accessibility and are installed outside Google Play. If it blocks the install: open the Play Store > your profile icon > **Play Protect** > ⚙ > turn off **Scan apps with Play Protect**, install the APK, then **turn scanning back on**.
4. Copy the APK to the phone privately (for example over USB or your own cloud storage), open it, allow **Install unknown apps** for the app that opened it, and tap **Install**.
5. **Allow restricted settings:** Settings > Apps > Agent Bridge > ⋮ (top corner) > **Allow restricted settings**, and confirm.
6. **Accessibility:** Settings > Accessibility > Installed apps > **Agent Bridge (AI actions)** > On > Allow.
7. **Notifications:** Settings > Apps > Agent Bridge > Notifications > Allow (or tap **Grant notification permission** in the app). Approvals arrive as notifications.
8. **Battery:** Settings > Apps > Agent Bridge > Battery > **Unrestricted**. Also Settings > Battery > Background usage limits > add Agent Bridge and Tailscale to **Never sleeping apps**.
9. **Configure the app:** open **Agent Bridge** and fill in:
   - Webhook URL: `https://YOUR-SERVER.YOUR-TAILNET.ts.net/events`
   - Shared HMAC secret: your secret from step 2
   - Commands URL: `https://YOUR-SERVER.YOUR-TAILNET.ts.net/commands`
   - Allowed apps: the package names you choose, comma separated (for example `com.android.settings`). Leave out banking, credit-card and messaging apps.
   - **Untick the KILL SWITCH**, then tap **Save**.

## 6. Test with read_screen

Queue a command on the relay computer:

```sh
export BRIDGE_SECRET="$(cat secret.txt)"; export BRIDGE_DIR="$HOME/bridge-data"
echo '{"action":"read_screen"}' | python3 relay/bridge_relay.py enqueue /dev/stdin
```

Open an allowed app on the phone, wait for the next poll (30 seconds by default), then:

```sh
python3 relay/bridge_relay.py events -n 5
```

You should see a `command.result` with the screen contents. One-time codes are masked and password fields appear as `[hidden]`.

To open an app first:

```json
{"action": "run_recipe", "recipe": {"name": "open-and-read", "steps": [
  {"action": "open_app", "package": "com.example.app", "settle_ms": 8000},
  {"action": "read_screen"}
]}}
```

> **Note:** wait about **8 seconds** after `open_app` (use `"settle_ms": 8000`) before reading or tapping. Apps, especially large ones, need time to load; reading too early returns the previous screen or an empty one.

## 7. Full removal / revoke access

1. **Kill switch:** open Agent Bridge, tick **KILL SWITCH: stop everything** and tap **Save**. Nothing runs after this.
2. **Disable accessibility:** Settings > Accessibility > Installed apps > Agent Bridge (AI actions) > Off.
3. **Uninstall:** Settings > Apps > Agent Bridge > Uninstall. This also deletes the app's saved settings and secret.
4. **Stop publishing the relay:** on the relay computer run `tailscale serve reset` (or `tailscale serve --https=443 off`), then check with `tailscale serve status`.
5. **Stop the relay:** stop the relay process (for example `pkill -f "bridge_relay.py serve"`) and disable its service if you created one.
6. **Rotate or delete the secret:** delete `secret.txt` and the relay data folder, or generate a new secret and update the relay and the app if you keep using it.
7. **Remove the server device from Tailscale:** in the [Tailscale admin console](https://login.tailscale.com/admin/machines), open the relay computer's menu and choose **Remove**. Optionally log out and uninstall Tailscale on that computer and on the phone.
8. **Optional:** delete the Tailscale account itself if you no longer need it (admin console > Settings).

## 8. Optional: Tailnet Lock

[Tailnet Lock](https://tailscale.com/kb/1226/tailnet-lock) makes sure that only devices you signed with your own signing keys can join your tailnet. Even if someone got into your Tailscale account, they could not add a device and reach the relay. Enable it from the admin console or with `tailscale lock`, and keep the disablement secrets safe. It is optional; the HMAC signature and the tailnet-only Serve already protect the relay.
