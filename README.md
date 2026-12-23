# Saathi AI — Smart Mobile Assistant

**Saathi AI** ek fast, Hinglish / Hindi / English Android AI assistant hai jo voice ya text se mobile ke daily tasks turant execute karta hai — bina API key ke, **Firebase AI Logic** + **Instant On-Device Fast Router** ke saath.

---

## Direct APK Download

[![Download Latest APK](https://img.shields.io/badge/Download-SaathiAI--latest.apk-22D3EE?style=for-the-badge&logo=android&logoColor=090D16)](https://github.com/OWNER/REPO/releases/latest/download/SaathiAI-latest.apk)

- **Direct APK Link:** `https://github.com/OWNER/REPO/releases/latest/download/SaathiAI-latest.apk`
- **All Releases:** `https://github.com/OWNER/REPO/releases/latest`
- **Workflow Artifacts:** GitHub **Actions** tab → latest **Build & Release Saathi AI APK** run → **Artifacts**

> GitHub par push karne ke baad upar ke link mein `OWNER/REPO` ko apne GitHub username/repository name se replace kar dein (same exact URL GitHub Actions ke Release notes & Summary mein auto-generate ho jata hai).

---

## Purane Installed App ko Update Kaise Karein (No Uninstall Needed)

Ye project **in-place update** ke liye configured hai — aapka purana install hua app seedha update ho jayega aur aapke saved shortcuts & command history safe rahenge:

1. **Same Package ID:** `com.aistudio.saathiai.kxmqrz` (mat badlein).
2. **Same Signing Key:** GitHub Actions workflow repo ke `debug.keystore.base64` (ya GitHub Secret `DEBUG_KEYSTORE_BASE64`) se APK sign karta hai — bilkul AI Studio ke same keystore se. Isse **"App not installed / Package conflicts"** error nahi aata.
3. **Version Code Increment:** Har naye update se pehle `app/build.gradle.kts` mein `versionCode` ko +1 badha dein (current: `versionCode = 4`, `versionName = "1.3"`).
4. Bas **`SaathiAI-latest.apk`** download karke open karein aur **Update** par tap karein.

---

## Features & Commands

- **Instant On-Device Commands (<10ms):**
  - `Torch on` / `Torch off` / `Torch jalao`
  - `Volume 70%` / `Volume full` / `Ring volume 50%` / `Mute karo`
  - `Battery status` / `Phone status`
  - `5 minute timer`
  - `Camera kholo`, `YouTube kholo`, `WhatsApp kholo`, `Calculator kholo`
  - `Wi-Fi settings`, `Bluetooth settings`, `Display settings`, `Airplane mode`
  - `Call 9876543210`
- **Smart AI & Multi-Task (Firebase AI Logic):**
  - `Subah 7 baje alarm laga do`
  - `Torch on karo aur volume 50% kar do`
  - `Boss ko sick leave email likho`
  - `YouTube par lofi study music search karo`
  - `Google Maps par nearest hospital dikhao`
  - **Photo Q&A:** Zero-permission Photo Picker se koi bhi photo attach karke sawal pucho
- **Background & "Hey Saathi" Hands-Free Mode (Tools Tab):**
  - **"Hey Saathi" Mode:** Background mein `"Hey Saathi torch on"` ya `"OK Saathi"` sun kar execute karta hai.
  - **Background Mode:** Persistent notification se inline **Command** reply, **Speak**, aur **Torch ON/OFF**.
  - **Default Digital Assistant:** Power/Home button hold karke launch karne ke liye phone settings se select kar sakte hain.
- **Custom Shortcuts & Local History:** Room database mein device-local save hota hai.

---

## Build Locally / GitHub Secrets

- **Optional Secrets** (Repository Settings → Secrets and variables → Actions):
  - `DEBUG_KEYSTORE_BASE64`: Agar aap `debug.keystore.base64` repo se hata kar secret rakhna chahte hain to yahan base64 string add karein.
  - `GOOGLE_SERVICES_JSON`: Agar `app/google-services.json` repo mein commit nahi karna chahte to uska JSON content yahan add karein.
- **Local Build:**
  ```bash
  base64 -d debug.keystore.base64 > debug.keystore
  ./gradlew :app:assembleDebug
  ```
  Output APK: `app/build/outputs/apk/debug/app-debug.apk`
