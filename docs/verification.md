# What was verified (5 Dec 2026)

| Item | Status |
|------|--------|
| Kotlin sources compile against `android-34/android.jar` with `kotlinc 1.9.24` (JDK 21, jvm-target 17) | ✅ compiled, 0 errors |
| `Signer.kt` and `relay/bridge_sign.py` produce the same HMAC for a fixed vector | ✅ (`1413e83f…3d46`, pinned in tests) |
| `OtpMasker.kt` masks English, Hebrew and dashed codes and leaves normal text | ✅ run on JVM |
| Relay: signature check, event storage, signed command drain (7 tests) | ✅ `python3 -m unittest discover -s relay/tests` |
| Full Gradle/AGP build to APK, resources (aapt2) | ❌ not run here (no Android SDK build tools on the build machine) |
| Behavior on a real phone (accessibility, SMS, notifications, Samsung One UI) | ❌ not tested |
| Recipe button texts and the Maccabi package name | ❌ placeholders, confirm on device |
