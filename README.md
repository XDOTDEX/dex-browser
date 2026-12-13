# 🌐 DexBrowser — Fast & Light

![Android](https://img.shields.io/badge/Android-7.0%2B-brightgreen?logo=android&logoColor=white)
![APK size](https://img.shields.io/badge/APK-tiny-blue)
![License](https://img.shields.io/badge/License-MIT-yellow)
![Built with](https://img.shields.io/badge/Built%20with-Java-orange?logo=openjdk&logoColor=white)
![No tracking](https://img.shields.io/badge/Tracking-none-success)
![Release](https://img.shields.io/github/v/release/XDOTDEX/dex-browser)

A tiny, fast personal Android browser. Built for personal use — no accounts, no tracking, no bloat.

## 🌍 Website

**👉 https://dexterbots.eu.cc/dex-browser/** — full details, features and the fastest APK download.

## ⬇️ Download APK

**👉 Open the website and tap the Download button there:**
### 🌍 https://dexterbots.eu.cc/dex-browser/

Scroll down on the website to download the APK — that is the fastest way, no login needed, even after a phone reset.

> Prefer GitHub? You can also download the APK from the **Releases** section of this repository (latest release version).

### Install
1. Download `DexBrowser.apk` from the website above.
2. Tap the file and allow **"Install unknown apps"** for your browser/file manager if Android asks.
3. Install and open — done.

> If you reset your phone, just open the [website](https://dexterbots.eu.cc/dex-browser/) (or this repo) and download the APK again from the button above, then import your settings backup.

## ✨ Features

- ⚡ **Fast & light** — native Android + WebView, zero heavy libraries, tiny APK size, low memory use
- 🛡 **Built-in ad-block** — blocks known ad/tracker hosts, toggle on/off in menu; less data, faster pages
- 🔎 **Smart address bar** — type a URL or search directly (Google search)
- 🗂 **Tabs** — multiple tabs with a simple tab switcher, new/close tab
- ★ **Bookmarks** — save and open your favourite sites
- 🕘 **History** — last 200 pages, one tap to revisit, clear anytime
- 🌙 **Night mode** — dark UI + forced dark web pages
- 🖥 **Desktop mode** — switch between mobile and desktop site view
- 💾 **Settings backup** — export/import all settings, bookmarks and history as one JSON file; restore everything after a phone reset
- 👤 **Unlimited profiles** — unlimited isolated containers, each with its own cookies/logins; keep unlimited Gmail/Google accounts signed in, one per profile
- 🌍 **Custom DNS (DoH)** — presets built in: **AdGuard, AdGuard Family, Cloudflare, Google, Quad9, OpenDNS**, or add your own personal DNS-over-HTTPS URL
- 🔞 **Block adult content** — one-tap filter for known adult sites (OFF by default, turn on anytime)
- 🕵️ **Anti-tracking** — blocks tracker/analytics hosts and third-party cookies
- 📍 **Location control** — OFF by default (all sites denied); ON asks you per site
- 🌐 **Proxy support** — all proxy types: **HTTP, HTTPS, SOCKS4 and SOCKS5**, with host/port and optional username/password
- 🔍 **Find in page**
- 🏠 **Clean homepage** — quick shortcuts: Google, YouTube, Telegram, GitHub, X, Facebook, Binance, Wikipedia
- ⬇️ **Downloads** — files download via Android DownloadManager to your Downloads folder
- 👆 **Long-press links** — open in new tab, copy link, or download
- 🔗 **Share page** and **clear data** (cookies/cache/history) from the menu
- 📱 Opens `http/https` links from other apps

## 👤 Profiles — unlimited Gmail accounts

Chrome limits how many Google accounts you can stay signed in with. DexBrowser
profiles remove that limit: **create unlimited profiles**, and each profile is
fully isolated — its own cookies, storage and logins. Sign in to a different
Gmail/Google account in each profile and they all stay logged in.

1. Open the **☰ menu → 👤 Profiles**.
2. Tap **＋ Add profile**, give it a name (e.g. `Gmail 1`, `Work`, `Personal`)
   or leave it empty for an auto name. The new profile opens immediately.
3. Sign in to Gmail/Google in that profile.
4. Repeat for as many accounts as you want — there is **no limit**.
5. Switch anytime from **☰ menu → 👤 Profiles**; each profile keeps its own
   tabs, and the homepage shows the active profile name.
6. Tap a profile in the list to **rename** it, or **delete** it together with
   its logins. The Default profile (your existing data) cannot be deleted.

Note: profiles need a recent Android System WebView / Chrome on the phone;
if yours is too old the app will ask you to update it. Settings backup
export/import restores your profile **names/list**, but cookies and logins
themselves cannot be exported — after a phone reset you sign in to each
profile once again.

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

## 🌍 Custom DNS

Choose which DNS resolves websites — useful for ad-blocking DNS, family
filtering, or your own personal DNS server.

1. Open the **☰ menu → 🌍 DNS**.
2. Pick a preset: **System default, AdGuard DNS, AdGuard Family** (blocks
   adult sites), **Cloudflare, Google, Quad9** or **OpenDNS** — or tap
   **✏️ Custom DNS** and paste any DNS-over-HTTPS (DoH) URL, e.g. your
   personal AdGuard / NextDNS / Pi-hole address.
3. The page reloads using the new DNS. Your choice is saved and applied on
   every app start, and it is included in settings backup.

How it works: Android WebView has no public DoH setting, so DexBrowser runs
a tiny local proxy inside the app that resolves hostnames through your chosen
DoH provider (with caching, and automatic fallback to system DNS if the
provider fails). **Conflict note:** if you also turn ON a user proxy
(HTTP/HTTPS/SOCKS), the proxy wins and custom DNS is paused until the proxy
is turned off — the app tells you when this happens.

## 🔒 Privacy toggles

All in the **☰ menu**, saved automatically and included in backup:

- **🔞 Block adult content** (OFF by default) — blocks known adult domains
  and adult-keyword hostnames with a blocked page. For stronger filtering,
  combine it with **AdGuard Family DNS** above.
- **🕵️ Anti-tracking** (ON by default) — blocks tracker/analytics hosts
  (Google Analytics, Facebook Pixel, Hotjar, Mixpanel and more) and blocks
  third-party cookies.
- **📍 Location** (OFF by default) — when OFF, every site's location request
  is denied automatically; when ON, DexBrowser asks you per site.

## 💾 Backup & Restore

Export all your settings (proxy, DNS, privacy toggles, night/desktop mode, ad-block), bookmarks and
history into one small JSON file, and import it back anytime — perfect after a
phone reset or on a new phone.

**Before reset / export:**
1. Open the **☰ menu → 💾 Export settings**.
2. Choose where to save `dexbrowser-backup.json` (Downloads, Drive, SD card…).
3. Keep that file safe — send it to yourself on Telegram/email or copy it off the phone.

**After reinstall / import:**
1. Install DexBrowser again from the [APK link above](#-download-apk).
2. Open the **☰ menu → 📥 Import settings** and pick your `dexbrowser-backup.json`.
3. Done — settings, proxy, bookmarks and history are restored and applied immediately.

Note: the backup file contains your proxy username/password if you set one, so
don't share it publicly. It also contains your profile names/list, but **not**
cookies or logins — those cannot be exported, so sign in again in each profile
after restoring.

## 🛠 Build

The APK is built automatically by GitHub Actions on every push to `main`
(see `.github/workflows/build.yml`) and published to the
the Releases section of this repository.

Local build (Android Studio / Gradle):

```bash
gradle assembleRelease
```

- Package: `com.xdotdex.dexbrowser`
- Min Android: 7.0 (API 24) · Target: Android 14 (API 34)
- Language: Java, single-activity, one small AndroidX WebKit dependency (proxy support)

## 📌 Note

Open-source project by [@XDOTDEX](https://github.com/XDOTDEX), MIT licensed. Everyone is welcome to use it, fork it, and send pull requests. Not on the Play Store — get the APK from Releases above.
