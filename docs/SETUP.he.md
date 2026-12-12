<div dir="rtl" align="right">

# מדריך התקנה: Android Agent Bridge (גרסה בלי SMS)

המדריך מסביר איך להגדיר את הגשר כך שסוכן ה-AI **שלך** יוכל לקרוא את המסך וללחוץ, להקליד ולגלול בטלפון האנדרואיד **שלך**, ורק בתוך אפליקציות שאישרת. כל פעולה שקובעת, מבטלת, משלמת או שולחת עדיין מחכה ללחיצה שלך על **אשר** בהתראה בטלפון.

> אבטחה קודם: שירות נגישות יכול לראות מה מופיע על המסך באפליקציות שאישרת. השאר את השרת פרטי (רק דרך Tailscale), **אל תכניס** לרשימת האפליקציות המותרות אפליקציות של בנק, אשראי או הודעות, והפעל את מתג הכיבוי בכל פעם שאינך משתמש בגשר.

גרסה באנגלית: [SETUP.md](SETUP.md)

## 1. השגת האפליקציה

**אפשרות א': הורדה.** הורד את קובץ ה-APK מדף ה-[Releases](../../../releases) ובדוק שה-SHA-256 שלו תואם למה שכתוב בהערות הגרסה:

```sh
sha256sum android-agent-bridge-*.apk
```

ה-APK הציבורי הוא **כללי**: אין בו כתובת שרת, סוד או אפליקציות מותרות. את אלה ממלאים בטלפון (שלב 5).

**אפשרות ב': בנייה עצמית.** צריך JDK 17 ומעלה ואת Android SDK (platform 34, build-tools 34.x):

```sh
git clone https://github.com/tujhkv4580-art/android-agent-bridge.git
cd android-agent-bridge
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
```

רשות: כדי להטמיע ברירות מחדל משלך בבנייה פרטית, צור **מחוץ לריפו** קובץ בשם `build.properties`:

```properties
commandsUrl=https://YOUR-SERVER.YOUR-TAILNET.ts.net/commands
webhookUrl=https://YOUR-SERVER.YOUR-TAILNET.ts.net/events
secret=YOUR-SECRET
allowedPackages=com.example.app1,com.example.app2
```

ובנה עם `./gradlew assembleDebug -PbridgeProps=/path/to/build.properties`. בלי הקובץ הזה כל ברירות המחדל ריקות. לעולם אל תעלה לריפו את `build.properties`, סודות או keystores (הם כבר ב-`.gitignore`). APK עם ברירות מחדל מוטמעות מכיל את הסוד שלך: שמור אותו פרטי.

## 2. יצירת הסוד

במחשב שיריץ את השרת (relay):

```sh
python3 -c 'import secrets; print(secrets.token_hex(32))' > secret.txt
chmod 600 secret.txt
```

השתמש באותו סוד בשרת ובאפליקציה. אל תשתף אותו ואל תדביק אותו בצ'אטים.

## 3. הפעלת השרת (relay)

השרת מאזין רק ב-`127.0.0.1:8787`:

```sh
export BRIDGE_SECRET="$(cat secret.txt)"
export BRIDGE_DIR="$HOME/bridge-data"
nohup python3 relay/bridge_relay.py serve > relay.log 2>&1 &
```

כדי שימשיך לרוץ, השתמש במנהל שירותים (למשל systemd user service) שקורא את הסוד מהקובץ המוגן.

## 4. חשיפה עם Tailscale Serve (ולא Funnel)

התקן את Tailscale במחשב השרת ובטלפון, והתחבר עם חשבון ה-Tailscale **שלך** (ה-tailnet שלך).

```sh
tailscale serve --bg --https=443 http://127.0.0.1:8787
tailscale serve status
```

- **Serve** הופך את השרת לנגיש ב-HTTPS **רק למכשירים ב-tailnet שלך**.
- **אל תשתמש ב-`tailscale funnel`**: Funnel מפרסם את השרת לכל האינטרנט.
- הכתובות שלך נראות כך: `https://YOUR-SERVER.YOUR-TAILNET.ts.net/commands` ו-`https://YOUR-SERVER.YOUR-TAILNET.ts.net/events`. את השם המדויק אפשר למצוא עם `tailscale status` או בקונסולת הניהול.

בדיקה ממכשיר אחר ב-tailnet: בקשה לא חתומה צריכה להידחות עם 401.

```sh
curl -s -o /dev/null -w '%{http_code}\n' https://YOUR-SERVER.YOUR-TAILNET.ts.net/commands   # expect 401
```

## 5. התקנה בטלפון Samsung

1. **Tailscale:** חבר את אפליקציית Tailscale בטלפון. אחר כך הגדרות > חיבורים > הגדרות חיבור נוספות > VPN > ⚙ ליד Tailscale > הפעל **VPN פעיל תמיד** (Always-on VPN). הגדר את השימוש בסוללה של Tailscale ל**ללא הגבלה** (הגדרות > אפליקציות > Tailscale > סוללה).
2. **Auto Blocker (חוסם אוטומטי):** אם הגדרות > אבטחה ופרטיות > **חוסם אוטומטי** מופעל, כבה אותו רק לזמן ההתקנה.
3. **Play Protect:** ייתכן ש-Google Play Protect יחסום אפליקציות שמשתמשות בנגישות ומותקנות מחוץ ל-Google Play. אם הוא חוסם את ההתקנה: פתח את חנות Play > סמל הפרופיל > **Play Protect** > ⚙ > כבה את **סריקת אפליקציות עם Play Protect**, התקן את ה-APK, ואז **הפעל את הסריקה מחדש**.
4. העבר את ה-APK לטלפון בדרך פרטית (למשל בכבל USB או באחסון הענן שלך), פתח אותו, אפשר **התקנת אפליקציות לא ידועות** לאפליקציה שפתחה אותו, ולחץ **התקנה**.
5. **אפשר הגדרות מוגבלות:** הגדרות > אפליקציות > Agent Bridge > ⋮ (בפינה העליונה) > **אפשר הגדרות מוגבלות**, ואשר.
6. **נגישות:** הגדרות > נגישות > אפליקציות מותקנות > **Agent Bridge (AI actions)** > הפעל > אפשר.
7. **התראות:** הגדרות > אפליקציות > Agent Bridge > התראות > אפשר (או לחץ באפליקציה על **Grant notification permission**). בקשות האישור מגיעות כהתראות.
8. **סוללה:** הגדרות > אפליקציות > Agent Bridge > סוללה > **ללא הגבלה**. בנוסף: הגדרות > סוללה > מגבלות שימוש ברקע > הוסף את Agent Bridge ואת Tailscale ל**אפליקציות שלעולם לא במצב שינה**.
9. **הגדרת האפליקציה:** פתח את **Agent Bridge** ומלא:
   - Webhook URL: `https://YOUR-SERVER.YOUR-TAILNET.ts.net/events`
   - Shared HMAC secret: הסוד משלב 2
   - Commands URL: `https://YOUR-SERVER.YOUR-TAILNET.ts.net/commands`
   - Allowed apps: שמות החבילות שתבחר, מופרדים בפסיקים (למשל `com.android.settings`). אל תכניס אפליקציות של בנק, אשראי או הודעות.
   - **בטל את הסימון של KILL SWITCH**, ואז לחץ **Save**.

## 6. בדיקה עם read_screen

הוסף פקודה לתור במחשב השרת:

```sh
export BRIDGE_SECRET="$(cat secret.txt)"; export BRIDGE_DIR="$HOME/bridge-data"
echo '{"action":"read_screen"}' | python3 relay/bridge_relay.py enqueue /dev/stdin
```

פתח בטלפון אפליקציה מותרת, חכה לבדיקה הבאה של התור (כברירת מחדל כל 30 שניות), ואז:

```sh
python3 relay/bridge_relay.py events -n 5
```

אמורה להופיע תוצאה `command.result` עם תוכן המסך. קודי אימות מוסתרים, ושדות סיסמה מופיעים כ-`[hidden]`.

כדי לפתוח קודם אפליקציה:

```json
{"action": "run_recipe", "recipe": {"name": "open-and-read", "steps": [
  {"action": "open_app", "package": "com.example.app", "settle_ms": 8000},
  {"action": "read_screen"}
]}}
```

> **שים לב:** חכה כ-**8 שניות** אחרי `open_app` (השתמש ב-`"settle_ms": 8000`) לפני קריאה או לחיצה. אפליקציות, במיוחד גדולות, צריכות זמן להיטען; קריאה מוקדמת מדי מחזירה את המסך הקודם או מסך ריק.

## 7. הסרה מלאה / ביטול הגישה

1. **מתג כיבוי:** פתח את Agent Bridge, סמן את **KILL SWITCH: stop everything** ולחץ **Save**. מכאן שום דבר לא רץ.
2. **כיבוי הנגישות:** הגדרות > נגישות > אפליקציות מותקנות > Agent Bridge (AI actions) > כבה.
3. **הסרה:** הגדרות > אפליקציות > Agent Bridge > הסר התקנה. כך נמחקים גם ההגדרות והסוד שנשמרו באפליקציה.
4. **הפסקת הפרסום של השרת:** במחשב השרת הרץ `tailscale serve reset` (או `tailscale serve --https=443 off`), ובדוק עם `tailscale serve status`.
5. **עצירת השרת:** עצור את תהליך השרת (למשל `pkill -f "bridge_relay.py serve"`) והשבת את השירות שלו אם יצרת כזה.
6. **החלפה או מחיקה של הסוד:** מחק את `secret.txt` ואת תיקיית הנתונים של השרת, או צור סוד חדש ועדכן אותו בשרת ובאפליקציה אם אתה ממשיך להשתמש בהם.
7. **הסרת מחשב השרת מ-Tailscale:** ב[קונסולת הניהול של Tailscale](https://login.tailscale.com/admin/machines) פתח את התפריט של מחשב השרת ובחר **Remove**. אפשר גם להתנתק ולהסיר את Tailscale מהמחשב הזה ומהטלפון.
8. **רשות:** מחק את חשבון ה-Tailscale עצמו אם אינך צריך אותו יותר (קונסולת הניהול > Settings).

## 8. רשות: Tailnet Lock

[Tailnet Lock](https://tailscale.com/kb/1226/tailnet-lock) מוודא שרק מכשירים שחתמת עליהם במפתחות החתימה שלך יכולים להצטרף ל-tailnet. גם אם מישהו ישתלט על חשבון ה-Tailscale שלך, הוא לא יוכל להוסיף מכשיר ולהגיע לשרת. מפעילים אותו מקונסולת הניהול או עם `tailscale lock`, ושומרים היטב את סודות ההשבתה. זה לא חובה; חתימת ה-HMAC ו-Serve שזמין רק בתוך ה-tailnet כבר מגנים על השרת.

</div>
