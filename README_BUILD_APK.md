# PayRelay BD Universal Android Companion v1.5.0 — APK Build Guide

This extracted folder is a complete Android Gradle Kotlin DSL project styled in PayRelay BD colors (#0F172A Navy, #0066FF Blue, #059669 Emerald, #FFFFFF White).

### Production Upgrades Included in v1.5.0
- **Multi-SIM / Multi-Account Pairing (`PairedSlotStore.kt`):** Pair 2+ SIMs (e.g. SIM 1 bKash + SIM 2 Nagad) on ONE phone without overwriting earlier slots.
- **Persistent Foreground Service (`RelayForegroundService.kt`):** Android 14/15 `FOREGROUND_SERVICE_DATA_SYNC` compliant + one-tap Battery Optimization bypass for Xiaomi/MIUI, Samsung, Vivo, Oppo & Realme.
- **Boot Auto-Start (`BootReceiver.kt`):** Automatically restarts SMS relay after phone reboot.
- **Strict On-Device OTP/PIN Drop Filter:** Discards OTP & PIN alerts locally before network transmission.
- **Adaptive Launcher Icon + Signed Release Pipeline:** Includes vector adaptive icons and GitHub Actions signed APK workflow.

## Option A: Build Free in the Cloud with GitHub Actions (Recommended — Zero Local SDK Needed)
1. Push this extracted folder to a private GitHub repository.
2. (Optional for permanent key consistency) Add GitHub Secrets: `ANDROID_KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
3. Open **Actions -> Build Signed PayRelay Companion APK -> Run workflow**.
4. Download `app-release.apk` from Artifacts, publish it in **GitHub Releases**, and paste the direct `.apk` URL inside **PayRelay BD Admin Panel -> SMTP, Subdomain & APK**.

## Option B: Build with VS Code / Antigravity
1. Open this extracted folder in VS Code / Antigravity.
2. Copy **AI_APK_BUILDER_PROMPT.txt** and paste it into AI Chat.

## Option C: Open in Android Studio IDE
1. Open Android Studio -> **Open** -> select this folder -> **Build -> Generate Signed Bundle / APK -> APK**.