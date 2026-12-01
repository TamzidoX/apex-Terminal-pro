<div align="center">

# 🚀 GitHub Codespaces + Copilot APK Build & Install Guide

| [🏠 Overview](../README.md) | [📱 Features & 6 Tabs](FEATURES.md) | [⚡ Architecture & Bridge](ARCHITECTURE.md) | [🧠 SMC & Backtester](SMC_ENGINE.md) | [🚀 Codespaces & APK Guide](CODESPACES_APK.md) | [🌐 Interactive Web Docs](index.html) |
| :---: | :---: | :---: | :---: | :---: | :---: |

</div>

---

## Option 1: Build & Download Directly Inside GitHub Codespaces + Copilot

This repository ships with `.devcontainer/devcontainer.json` and `.devcontainer/setup.sh` preconfigured for Android + Chaquopy builds.

### Step-by-Step (English)
1. **Launch Codespaces**:
   - Open your GitHub repository -> click **`<> Code`** -> **Codespaces** -> **Create codespace on main**.
   - Wait ~2–3 minutes for `.devcontainer/setup.sh` to install **JDK 21**, **Android SDK 35**, **Build-Tools 34/35**, **Python 3.13**, and verify `test_mt5_bridge.py`.
2. *(Optional)* **Add Official Broker Wheel**:
   - If your broker requires MetaQuotes binary WebTerminal framing rather than a JSON `wss://` gateway, copy your `mt5_web_client-*.whl` file into `android/app/python-wheels/` and add `install("mt5-web-client")` inside `android/app/build.gradle.kts`.
3. **Use GitHub Copilot Chat (`Ctrl+Alt+I`)**:
   - Ask Copilot: *"Run the Python unit tests and build the Android debug APK with Gradle"* — or run directly in the Codespaces terminal:
     ```bash
     python3 -m unittest -v android/tests/test_mt5_bridge.py
     cd android && ./gradlew assembleDebug
     ```
4. **Download `app-debug.apk`**:
   - In the left VS Code Explorer, expand `android/app/build/outputs/apk/debug/`.
   - Right-click **`app-debug.apk`** -> select **Download...**.
5. **Install & Verify on Android**:
   - Transfer `app-debug.apk` to your Android phone (`arm64-v8a`, Android 8.0+), allow *Install from unknown sources*, and tap to install.
   - Or install over USB/ADB:
     ```bash
     adb install -r app-debug.apk
     ```

---

## Option 2: 1-Click Auto-Build & Direct Download from GitHub Releases / Actions

`.github/workflows/android-apk.yml` automatically tests, builds, and publishes `app-debug.apk` on every push to `main` (or manual 1-click trigger):
1. Go to **Actions → Build & Release Android Debug APK → Run workflow** (or simply push to `main`).
2. Once green, download **`app-debug.apk`** directly from **Releases → `latest-apk`** on the repository sidebar (no ZIP needed!), or download `apex-terminal-pro-debug-apk` under **Artifacts**.
3. For the live interactive documentation website, set **Settings → Pages → Source: `GitHub Actions`** once and `.github/workflows/deploy-pages.yml` will publish `docs/index.html` automatically.

---

## বাংলায় সম্পূর্ণ নির্দেশিকা (Codespaces + Copilot দিয়ে APK তৈরি ও ইনস্টল)

1. আপনার GitHub রিপোজিটরি খুলে **`<> Code` -> `Codespaces` -> `Create codespace on main`** ক্লিক করুন। ২–৩ মিনিটের মধ্যে JDK 21, Android SDK 35 ও Python 3.13 অটোমেটিক সেটআপ হয়ে যাবে।
2. Codespaces-এ **GitHub Copilot Chat** (`Ctrl+Alt+I`) খুলে লিখুন: *"Run tests and build android/app/build/outputs/apk/debug/app-debug.apk"* অথবা টার্মিনালে চালান:
   ```bash
   python3 -m unittest -v android/tests/test_mt5_bridge.py
   cd android && ./gradlew assembleDebug
   ```
3. বিল্ড শেষ হলে বাম দিকের ফাইল তালিকায় `android/app/build/outputs/apk/debug/app-debug.apk` ফাইলে রাইট-ক্লিক করে **Download...** চাপুন (অথবা GitHub **Actions** ট্যাব থেকেও সরাসরি Artifact ডাউনলোড করুন)।
4. ডাউনলোড করা `app-debug.apk` ফোনে ইনস্টল করে **Connect MT5** চাপুন, ব্রোকার সার্ভার/লগইন/পাসওয়ার্ড (এবং প্রয়োজনে `wss://` URL) দিয়ে লাইভ চার্ট, SMC, টুলস ও জার্নাল যাচাই করুন।

---

<div align="center">

Made with ❤️ by [Tamzid Hossain Patowary](https://facebook.com/TamzidHossainPatowary) | TamzidoX Corporation

</div>
