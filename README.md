# 🌐 DexBrowser — Fast & Light

![Android](https://img.shields.io/badge/Android-7.0%2B-brightgreen?logo=android&logoColor=white)
![APK size](https://img.shields.io/badge/APK-tiny-blue)
![License](https://img.shields.io/badge/License-MIT-yellow)
![Built with](https://img.shields.io/badge/Built%20with-Java-orange?logo=openjdk&logoColor=white)
![No tracking](https://img.shields.io/badge/Tracking-none-success)
![Release](https://img.shields.io/github/v/release/XDOTDEX/dex-browser)

A tiny, fast personal Android browser. Built for personal use — no accounts, no tracking, no bloat.

## ⬇️ Download APK

[![Download DexBrowser APK](https://img.shields.io/badge/⬇_Download-APK-brightgreen?style=for-the-badge)](https://github.com/XDOTDEX/dex-browser/releases/download/v1.0/DexBrowser.apk)

**Direct link (works without login, even after a phone reset):**

```
https://github.com/XDOTDEX/dex-browser/releases/download/v1.0/DexBrowser.apk
```

Latest release page: https://github.com/XDOTDEX/dex-browser/releases/latest

### Install
1. Download `DexBrowser.apk` from the link above.
2. Tap the file and allow **"Install unknown apps"** for your browser/file manager if Android asks.
3. Install and open — done.

> If you reset your phone, just open this repo on GitHub and download the APK again from the button above.

## ✨ Features

- ⚡ **Fast & light** — native Android + WebView, zero heavy libraries, tiny APK size, low memory use
- 🛡 **Built-in ad-block** — blocks known ad/tracker hosts, toggle on/off in menu; less data, faster pages
- 🔎 **Smart address bar** — type a URL or search directly (Google search)
- 🗂 **Tabs** — multiple tabs with a simple tab switcher, new/close tab
- ★ **Bookmarks** — save and open your favourite sites
- 🕘 **History** — last 200 pages, one tap to revisit, clear anytime
- 🌙 **Night mode** — dark UI + forced dark web pages
- 🖥 **Desktop mode** — switch between mobile and desktop site view
- 🌐 **Proxy support** — all proxy types: **HTTP, HTTPS, SOCKS4 and SOCKS5**, with host/port and optional username/password
- 🔍 **Find in page**
- 🏠 **Clean homepage** — quick shortcuts: Google, YouTube, Telegram, GitHub, X, Facebook, Binance, Wikipedia
- ⬇️ **Downloads** — files download via Android DownloadManager to your Downloads folder
- 👆 **Long-press links** — open in new tab, copy link, or download
- 🔗 **Share page** and **clear data** (cookies/cache/history) from the menu
- 📱 Opens `http/https` links from other apps

## 🌐 Proxy

DexBrowser supports **all proxy types: HTTP, HTTPS, SOCKS4 and SOCKS5**.

1. Open the **☰ menu → 🌐 Proxy**.
2. Tick **Use proxy** and choose the type: **HTTP / HTTPS / SOCKS4 / SOCKS5**.
3. Enter the proxy **host** (IP or domain) and **port**.
4. Optionally enter **username/password** if your proxy needs login.
5. Tap **Apply** — the page reloads through the proxy. Untick and Apply to turn it off.

Your proxy setting is saved and applied automatically every time the app starts.
Note: username/password is passed for HTTP/HTTPS proxies; some Android WebView
versions may ignore proxy authentication, in which case use a proxy without login
or one that allows your IP.

## 🛠 Build

The APK is built automatically by GitHub Actions on every push to `main`
(see `.github/workflows/build.yml`) and published to the
[v1.0 release](https://github.com/XDOTDEX/dex-browser/releases/tag/v1.0).

Local build (Android Studio / Gradle):

```bash
gradle assembleRelease
```

- Package: `com.xdotdex.dexbrowser`
- Min Android: 7.0 (API 24) · Target: Android 14 (API 34)
- Language: Java, single-activity, one small AndroidX WebKit dependency (proxy support)

## 📌 Note

Open-source project by [@XDOTDEX](https://github.com/XDOTDEX), MIT licensed. Everyone is welcome to use it, fork it, and send pull requests. Not on the Play Store — get the APK from Releases above.
