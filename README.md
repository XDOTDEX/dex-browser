<div align="center">

<img src="https://dexterbots.eu.cc/files/frog-icon.gif" width="160" alt="DexBrowser animated icon" />

# 🌐 DexBrowser — Fast & Light ✨
<img src="https://dexterbots.eu.cc/files/animated-text.svg" width="640" alt="Tiny · Light · Private · Unlimited Profiles" />

![Android](https://img.shields.io/badge/Android-7.0%2B-brightgreen?style=for-the-badge&logo=android&logoColor=white)
![APK](https://img.shields.io/badge/APK-only_~1.1_MB-38bdf8?style=for-the-badge)
![License](https://img.shields.io/badge/License-MIT-f59e0b?style=for-the-badge)
![Java](https://img.shields.io/badge/Built%20with-Java-orange?style=for-the-badge&logo=openjdk&logoColor=white)
![Tracking](https://img.shields.io/badge/Tracking-none-34d399?style=for-the-badge)
![Profiles](https://img.shields.io/badge/Profiles-unlimited-a78bfa?style=for-the-badge)
![Release](https://img.shields.io/github/v/release/XDOTDEX/dex-browser?style=for-the-badge&color=f472b6)
![Australia Server](https://img.shields.io/badge/%F0%9F%87%A6%F0%9F%87%BA_Australia_Server-available_now-22c55e?style=for-the-badge)

**Browse at premium speed.** Unlimited Gmail profiles. No tracking. No bloat.
🇦🇺 **Australia server available now** — free built-in Sydney proxy, one tap in the Proxy menu.
Just the web — beautifully fast. 🚀


</div>


## 📸 Premium UI

<div align="center">
<img src="assets/ui-home.png" width="300" alt="DexBrowser home UI" />
<img src="assets/ui-menu.png" width="300" alt="DexBrowser menu UI" />
</div>

> 🏠 **Home** — official shortcut logos, Privacy Shield &nbsp;·&nbsp; ⚙️ **Settings menu** — About, updates, profiles, proxy, DNS & privacy

---

▶️ **Play Store — coming soon!** Please send us your feedback — we will fix everything and publish DexBrowser on the Play Store soon! 💬 [Send feedback](https://dexterbots.eu.cc/dex-browser/feedback.html)

## 🌍 Website

**👉 https://dexterbots.eu.cc/dex-browser/** — full details, features and the fastest APK download.

## ✅ Google Play Protect: This app looks safe

<div align="center">
<img src="assets/play-protect-safe.png" width="220" alt="Google Play Protect — This app looks safe — DexBrowser" />
</div>

> 🛡️ Google Play Protect fully scanned DexBrowser on install and detected **no problem at all** in the app — **“This app looks safe. You can continue to install it.”** Fully safe ✅ — and we loved that Google itself confirmed it.
>
> 🔓 **Open source, no tricks:** no tracking, no hacking, no hidden code. All app files are open on GitHub — anyone can check every line of code in this repository.

---

---

## ⬇️ Download APK

**👉 Open the website and tap the Download button there:**
### 🌍 https://dexterbots.eu.cc/dex-browser/

🆕 **Latest version: v2.0.4** (versionCode 27) — one current release, always updated.

🪶 **Only ~1.1 MB** (1,166,652 bytes) — the APK is tiny, so it downloads in seconds.

Scroll down on the website to download the APK — that is the fastest way, no login needed, even after a phone reset.

> **APK download is website-only** — https://dexterbots.eu.cc/dex-browser/ . GitHub **Releases** carries the release notes and the website link only; no APK asset is attached there.

### Install
1. Download `DexBrowser.apk` from the website above.
2. Tap the file and allow **"Install unknown apps"** for your browser/file manager if Android asks.
3. Install and open — done.

> If you reset your phone, just open the [website](https://dexterbots.eu.cc/dex-browser/) (or this repo) and download the APK again from the button above, then import your settings backup.


## 🆕 DexBrowser v2.0.4 — current release

- ⚡ **Fast, light & private** — only ~1.1 MB, unlimited isolated profiles with separate Gmail logins
- 🛡️ **Ad-block, anti-tracking & custom DNS** — AdGuard, Cloudflare, Google or your own DNS
- 🌐 **All proxy types + Australia server** — HTTP / HTTPS / SOCKS4 / SOCKS5, free built-in Sydney proxy
- ▶️ **HTML5 video playback** — videos play in-app on any site, with true fullscreen
- 👛 **Wallet connect** — manual tap only, no auto-connect; signing stays in your wallet app
- 🔄 **In-app updates** — new versions download and install inside DexBrowser, same stable signing
- 🧹 **One current version** — v2.0.4 (versionCode 27) is the latest release; future updates continue from here

**Fixes in v2.0.4:**

- Downloads use the active profile cookies, domain-scoped, with correct user agent
- Storage permission scoped to Android 9 and below, runtime request on Android 7–9
- Safer download filenames
- `data:`/`blob:` downloads via one-time token bridge
- Downloads saved to the Downloads folder on Android 10+
- Better tab restore, render-process recovery, and stale tab cleanup

## 🔒 Security

- **Wallet requests need your tap first:** when a site asks to connect/sign, DexBrowser shows a native approval dialog with the **exact site origin**, the request and the wallet — **Allow / Cancel**, https sites only, rate-limited. Nothing auto-connects or auto-signs; even after Allow, connecting/signing happens inside the wallet app behind **your wallet password and confirmation tap**. DexBrowser never sees private keys and never fakes a signature.
- **WebView hardened:** local file/content access off, SSL certificate errors always block the page (no "continue anyway"), dangerous URL schemes (`intent:`, `file:`, `javascript:`) blocked, WebView debugging off.
- **Proxy password encrypted** with Android Keystore (AES-GCM), migrated from plaintext, and **never included in settings backups**.
- **Updates verified before install:** package name, signing certificate and a newer version must all match the installed app, otherwise the update is rejected.
- **No app-data backup** (`allowBackup=false`); the **signing key is not in this repository** (CI secret only). Cleartext traffic is allowed only so plain-http websites you visit can open — every DexBrowser-controlled endpoint (updates, feedback, news) is https.

---

## ✨ Features

- ⚡ **Fast & light** — native Android + WebView, zero heavy libraries, tiny APK size, low memory use
- 🛡 **Built-in ad-block** — blocks known ad/tracker hosts, toggle on/off in menu; less data, faster pages
- 🔎 **Smart address bar with suggestions** — type a URL or search directly; while typing, Chrome-style suggestions show your search, bookmarks and history with favicons (tap to open, ↖ to fill)
- 🔍 **Search engine choice** — **⚙️ settings menu → Search engine**: **Google (default), DuckDuckGo, Brave, Yahoo, Bing, Yandex, Ecosia, Startpage, Perplexity, Baidu** — saved automatically, included in settings backup, no extra APK size
- 🔤 **Font setting** — **⚙️ settings menu → Font**: **Default (original, selected by default — no custom font)**, **Roboto**, **Serif** or **Monospace**; applies to the app UI and home page, saved automatically and included in settings backup
- 🗂 **Tabs** — prominent pink **Tabs N** button in the top bar (Flaticon tabs icon + open-tab count), tap for the tab switcher, new/close tab
- ★ **Bookmarks** — save and open your favourite sites
- 🕘 **History** — last 200 pages, one tap to revisit, clear anytime
- 🌸 **Premium pink theme** (default) — pink-to-lavender gradient, dark purple text, rounded glass cards, floating pill navigation, original default font (changeable in **⚙️ settings menu → Font**)
- 🐸 **Frog-drive logo animation** — the homepage logo area plays a looping frog-drive video, streamed from the creator's domain (low-quality small file, **not embedded in the APK**, so the app stays tiny); the logo image shows offline / if the video cannot load; **tap the logo to open the DexBrowser website**
- ↕️ **Scroll-hide top bar (Chrome-style)** — scrolling down a page hides the top URL/tab bar for more room; scrolling up or reaching the top brings it back
- 🎨 **C-light premium buttons** — every button and dialog row (menu, profiles, clear data, donate, search engine, font, proxy, DNS, homepage, downloads, tabs, about, feedback, updates) is a rounded card cycling light green `#C8E6C9`, light indigo `#C5CAE9` and light pink `#F8BBD9`
- 🌙 **Night mode** — dark purple-pink UI + forced dark web pages
- 🖥 **Desktop mode** — switch between mobile and desktop site view
- 💾 **Settings backup** — export/import all settings, bookmarks and history as one JSON file; restore everything after a phone reset
- 👤 **Unlimited profiles** — unlimited isolated containers, each with its own cookies/logins; keep unlimited Gmail/Google accounts signed in, one per profile
- 🌍 **Custom DNS (DoH)** — presets built in: **AdGuard, AdGuard Family, Cloudflare, Google, Quad9, OpenDNS**, or add your own personal DNS-over-HTTPS URL
- 🔞 **Block adult content** — one-tap filter for known adult sites (OFF by default, turn on anytime)
- 🕵️ **Anti-tracking** — blocks tracker/analytics hosts and third-party cookies
- 👛 **Extensions / Wallets (custom wallet bridge)** — **Binance Wallet, MetaMask, Keeper (Tonkeeper), OKX Wallet, Bitget Wallet and Phantom** in one menu (**⚙️ settings menu → Extensions / Wallets**), with each wallet's chains shown. One main bridge for **every profile** — no per-profile separation — and your chosen default wallet is remembered. Tap a wallet on a dApp page to open that page **inside the wallet app** via its official deep link, so connect / sign / payment / gas happen in the wallet's own browser with no popup or pending-request problems; if the wallet app is missing, DexBrowser copies the dApp link and opens the official download page. dApps also detect a DexBrowser provider (`window.ethereum` / `window.solana`, injected early) — connect/sign requests are queued one at a time and hand off to your wallet; DexBrowser never fakes an account or signature. `window.open` popups open as proper new tabs
- 📷 **Camera & microphone** — websites that ask for live camera/mic (video calls, QR scanners, voice notes) show an **Allow/Deny dialog per site**, then the Android permission; only the requested camera/microphone is granted
- ▶️ **HTML5 + fullscreen video** — HTML5 videos play smoothly in-app on any site, no player problems; Telegram and other web videos go true fullscreen (top/bottom/system bars hidden, rotate freely); phone back exits fullscreen first
- ↩️ **Phone back button** — exits fullscreen first, then goes back in the website, then closes the tab, then goes home; on the home page the first back shows the DexBrowser icon with **“Double back to close DexBrowser”** and only a second back within 2 seconds exits the app (predictive back supported)
- 📍 **Location control** — OFF by default (all sites denied); ON asks you per site
- 🌐 **Proxy support** — all proxy types: **HTTP, HTTPS, SOCKS4 and SOCKS5**, with host/port and optional username/password
- 🔍 **Find in page**
- 🏠 **Custom homepage** — set any website as your homepage (⚙️ settings menu → 🏠 Homepage); the ⌂ home button opens it, or reset to the DexBrowser shortcut home anytime
- 📰 **News feed on home** — crypto headlines from **Google News** (search: cryptocurrency OR Bitcoin OR BNB OR Binance) as tappable cards below the shortcuts, each with its source and time (e.g. “2h ago”); tap a card to open the story. **ON by default**, toggle anytime in **⚙️ settings menu → News feed: ON/OFF**
- ⭐ **Shortcuts with original icons** — Google, YouTube, Telegram, GitHub, X, Facebook, Binance, Wikipedia, each showing the site's **official favicon** (not a made-up icon); add your own shortcuts with the **＋ Add** tile and their official icon loads automatically
- ⬇️ **Downloads** — files download via Android DownloadManager to your Downloads folder; **⚙️ settings menu → Downloads** lists everything downloaded in DexBrowser with its status (Downloading % / Complete / Failed), date and size — tap a completed file to open it, tap a failed one to retry, or **Clear list** (files stay in your Downloads folder)
- 👆 **Long-press links** — open in new tab, copy link, or download
- 🔑 **Password saving per profile** — saved logins/passwords stay inside their own profile, isolated from other profiles
- 🧹 **Clear data, safely** — clear cache or browsing data **without losing logins**; only the explicit "Clear everything incl. logins" option signs accounts out
- 🔗 **Share page** (top toolbar), **🧩 Extensions / Wallets** (top toolbar) and **⧉ Copy URL** (menu); the address bar always shows the current URL
- 📱 Opens `http/https` links from other apps
- 🔄 **In-app updates with changelog** — DexBrowser checks for a new version on start (max once a day) and anytime via **⚙️ settings menu → 🔄 Check for updates**; the **"Update available"** dialog shows **✨ What's new / Fixed** (the release notes) so you see exactly what changed, tap **⬇️ Download** and the APK downloads **inside the app** (no website), then the installer opens
- 💖 **Donate** — a **Donation service is available inside the app** (**⚙️ settings menu / ℹ️ About → 💖 Donate**) with **Binance UID**, EVM and Solana options (Copy buttons); install DexBrowser and open it there to support the creator
- 💬 **Send feedback direct to the creator** — **⚙️ settings menu / ℹ️ About → 💬 Send feedback → 🚀 Send**: your message goes straight to the creator's Telegram bot from inside the app (with a 💖 thank-you animation). GitHub issue / Telegram channel fallbacks included
- 🎨 **Flaticon menu icons** — the ⚙️ settings menu and dialogs use real icons from [Flaticon](https://www.flaticon.com/) instead of emoji (credit below)
- ℹ️ **About** — single option at the very top of the ⚙️ settings menu; opens app/version, creator **Dexter**, tappable Telegram **[@DexterBotsHub](https://t.me/DexterBotsHub)**, GitHub **[@XDOTDEX](https://github.com/XDOTDEX)**, website and feature summary

## 🔄 Updates & 👑 Creator

**Updating DexBrowser:** the app checks GitHub Releases for a newer version
automatically on start (at most once per day), or check anytime yourself via
**⚙️ settings menu → 🔄 Check for updates**. If a new version is out, an
**"Update available"** dialog appears inside the app showing the release
notes under **✨ What's new / Fixed**, so you can see what was updated and
what was fixed before installing. Tap **⬇️ Download** and the
APK downloads **inside DexBrowser** via Android DownloadManager (progress
toasts + notification, no website visit), then the system installer opens
automatically for your confirmation. The first time, Android may ask you to
allow DexBrowser to install updates — allow it and come back, the installer
opens. Nothing is ever installed silently, and your profiles, logins and
settings stay untouched. If you're
already on the latest version, a manual check simply says so.

**Creator:** DexBrowser is made by **👑 Dexter**. Tap **ℹ️ About** at the very
top of the ⚙️ settings menu for app/version, creator details, website, feature summary
and these tappable links:

- ✈️ Telegram channel: **[@DexterBotsHub](https://t.me/DexterBotsHub)** — bots & services, updates and support
- 🐙 GitHub: **[@XDOTDEX](https://github.com/XDOTDEX)** — source code and releases

**Feedback & bug reports:** found a problem, or want a feature? Open
**⚙️ settings menu → 💬 Send feedback** (also in **ℹ️ About**), write what happened, then
tap **🚀 Send** — it goes **directly to the creator** from inside the app
(app version + device auto-added, no account needed) and you get a 💖
thank-you animation. Prefer public? **🐙 GitHub issue** opens a prefilled
issue, or **✈️ Telegram** copies your text and opens the
[@DexterBotsHub](https://t.me/DexterBotsHub) channel to paste.

## 💖 Donate

DexBrowser is **free and open source**. A **Donation service is available
inside the app** — install DexBrowser, then open **⚙️ settings menu / ℹ️ About →
💖 Donate** there for the **Binance UID** (with Copy button) and the EVM/Solana
addresses below. Thank you! 💖

**EVM:**
```
0x473377E404057014c9B70DeDd743ec7188354519
```

**Solana:**
```
7svB3Cb6YVja5ZAAbeMF9J9RMDmNruApRxQvZ9jjTeFJ
```

## 👤 Profiles — unlimited Gmail accounts

Chrome limits how many Google accounts you can stay signed in with. DexBrowser
profiles remove that limit: **create unlimited profiles**, and each profile is
fully isolated — its own cookies, storage and logins. Sign in to a different
Gmail/Google account in each profile and they all stay logged in.

1. Open the **⚙️ settings menu → 👤 Profiles**.
2. Tap **＋ Add profile**, give it a name (e.g. `Gmail 1`, `Work`, `Personal`)
   or leave it empty for an auto name. The new profile opens immediately.
3. Sign in to Gmail/Google in that profile.
4. Repeat for as many accounts as you want — there is **no limit**.
5. Switch anytime from **⚙️ settings menu → 👤 Profiles**; each profile keeps its own
   tabs, and the homepage shows the active profile name.
6. Tap a profile in the list to **rename** it, or **delete** it together with
   its logins. The Default profile (your existing data) cannot be deleted.

Note: profiles need a recent Android System WebView / Chrome on the phone;
if yours is too old the app will ask you to update it. Settings backup
export/import restores your profile **names/list**, but cookies and logins
themselves cannot be exported — after a phone reset you sign in to each
profile once again.

## 🏠 Homepage & ⭐ Shortcuts

**Custom homepage:** open **⚙️ settings menu → 🏠 Homepage** and set any website
(e.g. `example.com`) — the **⌂ home button** then opens your website.
You can also tap **📌 Use current page as homepage** while browsing, or
**Reset to DexBrowser home** to go back to the built-in shortcut page.
New tabs still open the shortcut home, so your shortcuts stay one tap away.

**Shortcuts with original icons:** the home grid shows Google, YouTube,
Telegram, GitHub, X, Facebook, Binance and Wikipedia with each site's
**official favicon** — the real icon, not an imitation. Tap the **＋ Add**
tile (or ⚙️ settings menu → 🏠 Homepage → ＋ Add shortcut) to add your own site with
a name + URL; its official icon is fetched automatically. Remove custom
shortcuts from ⚙️ settings menu → 🏠 Homepage → 🗑️ Remove a custom shortcut.
If you're offline, a simple letter tile shows until the icon can load.

**News feed:** below the shortcut grid, the home page shows **📰 Top
headlines** from Google News as cards with the headline, its source and how
long ago it was published — tap a card to open the story. It is **ON by
default**; turn it off (or back on) in **⚙️ settings menu → News feed: ON/OFF**. If
headlines can't load (e.g. you're offline), the card area shows a **Retry**
button instead of a blank space.

Your homepage, custom shortcuts and news-feed choice are saved automatically
and included in settings backup export/import.

## 🔍 Search engine

Pick which engine the address bar searches with — **⚙️ settings menu → Search engine**.
In order: **Google (default), DuckDuckGo, Brave, Yahoo, Bing, Yandex,
Ecosia, Startpage, Perplexity, Baidu**. Your choice is saved automatically,
applies to the next address-bar search, and is included in settings backup
export/import. Choosing an engine does not change the APK size — these are
just search links inside the app.

## 🌐 Proxy

DexBrowser supports **all proxy types: HTTP, HTTPS, SOCKS4 and SOCKS5**.

1. Open the **⚙️ settings menu → 🌐 Proxy**.
2. Tick **Use proxy** and choose the type: **HTTP / HTTPS / SOCKS4 / SOCKS5**.
3. Enter the proxy **host** (IP or domain) and **port**.
4. Optionally enter **username/password** if your proxy needs login.
5. Tap **Apply** — the page reloads through the proxy. Untick and Apply to turn it off.

🇦🇺 **Australia server available now** — DexBrowser now supports our own free Australia (Sydney) server — tap **Australia server (DexBrowser)** in the Proxy dialog: our own server fills in automatically, then tap **Apply**. Off by default; you choose when to use it.

Your proxy setting is saved and applied automatically every time the app starts.
Note: username/password is passed for HTTP/HTTPS proxies; some Android WebView
versions may ignore proxy authentication, in which case use a proxy without login
or one that allows your IP.

## 🌍 Custom DNS

Choose which DNS resolves websites — useful for ad-blocking DNS, family
filtering, or your own personal DNS server.

1. Open the **⚙️ settings menu → 🌍 DNS**.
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

All in the **⚙️ settings menu**, saved automatically and included in backup:

- **🔞 Block adult content** (OFF by default) — blocks known adult domains
  and adult-keyword hostnames with a blocked page. For stronger filtering,
  combine it with **AdGuard Family DNS** above.
- **🕵️ Anti-tracking** (ON by default) — blocks tracker/analytics hosts
  (Google Analytics, Facebook Pixel, Hotjar, Mixpanel and more) and blocks
  third-party cookies.
- **📍 Location** (OFF by default) — when OFF, every site's location request
  is denied automatically; when ON, DexBrowser asks you per site.

## 🧹 Clear data & 🔑 Passwords

Clearing data in DexBrowser **never logs you out by accident**. Open
**⚙️ settings menu → 🧹 Clear data…** and pick a level — all three apply only to the
**active profile**; other profiles are never touched:

- **🧹 Clear cache only** — frees space (cached pages/images).
  Cookies, logins and saved passwords all stay.
- **🗑️ Clear browsing data** — cache + history + form data.
  Cookies, site storage, logins and saved passwords still stay, so every
  account remains signed in.
- **⚠️ Clear everything incl. logins** — the only option that removes
  cookies, site storage, form data and WebView's saved password data for
  the active profile. It asks for confirmation first, because **all
  accounts/sites in that profile will be logged out**. Other profiles
  keep their logins.

**Passwords:** DexBrowser enables WebView password/form saving and Android
Autofill, so when you sign in to a site the password can be saved **inside
that profile** — each profile has its own isolated saved logins, just like
its cookies (e.g. a different Gmail password per profile). Honest note:
saved passwords are managed by Android WebView / your phone's autofill
service, not by DexBrowser itself, and they are **not** included in the
settings backup. Clear cache and Clear browsing data keep them; Clear
everything removes WebView's saved form/password data for that profile
(passwords stored in your phone's password-manager/autofill service are
managed in that service's own settings).

## 💾 Backup & Restore

Export all your settings (proxy, DNS, privacy toggles, night/desktop mode, ad-block, custom homepage, shortcuts, search engine, news feed and font), bookmarks and
history into one small JSON file, and import it back anytime — perfect after a
phone reset or on a new phone.

**Before reset / export:**
1. Open the **⚙️ settings menu → 💾 Export settings**.
2. Choose where to save `dexbrowser-backup.json` (Downloads, Drive, SD card…).
3. Keep that file safe — send it to yourself on Telegram/email or copy it off the phone.

**After reinstall / import:**
1. Install DexBrowser again from the [APK link above](#-download-apk).
2. Open the **⚙️ settings menu → 📥 Import settings** and pick your `dexbrowser-backup.json`.
3. Done — settings, proxy, bookmarks and history are restored and applied immediately.

Note: the backup file contains your proxy username/password if you set one, so
don't share it publicly. It also contains your profile names/list, but **not**
cookies, logins or saved passwords — those cannot be exported, so sign in
again in each profile after restoring.

## 🛠 Build

The APK is built automatically by GitHub Actions on every push to `main`
(see `.github/workflows/build.yml`) and published to the
the Releases section of this repository.

Local build (Android Studio / Gradle):

```bash
gradle assembleRelease
```

- Package: `com.xdotdex.dexbrowser`
- Min Android: 7.0 (API 24) · Target: Android 16 (API 36)
- Language: Java, single-activity, one small AndroidX WebKit dependency (proxy support)


## 🎨 Icon credits

Menu/dialog icons are free icons from **[Flaticon](https://www.flaticon.com/)**
(CDN preview PNGs, `cdn-icons-png.flaticon.com`), used under the Flaticon
free licence with attribution:

> Icons designed by **Flaticon / Freepik** from [www.flaticon.com](https://www.flaticon.com/)

Flaticon icon IDs used: 157933 (About), 25429 (update), 1828884 (bookmark
star), 17752474 (bookmarks), 2784459 (history), 54481 (find), 250726 (night),
869869 (day), 3474360 (desktop), 545245 (mobile), 263148 (ad-block shield),
681494 (profiles), 2103633 (proxy), 3178162 (DNS globe), 1828843 (adult
block), 709612 (anti-tracking eye), 4301013 (location), 1946436 (homepage),
126477 (export), 2989976 (import), 1358023 (share), 1380338 (feedback),
484662 (clear data), 2976213 (tabs), 3524636 (settings), 2976215 (menu),
3064197 (privacy lock). The same credit is shown in the app under
**⚙️ settings menu → About**. Shortcut tiles keep each site's official favicon, and the
app/launcher logo is Dexter's own channel picture — neither is from Flaticon.

## 📌 Note

Open-source project by [@XDOTDEX](https://github.com/XDOTDEX), MIT licensed. Everyone is welcome to use it, fork it, and send pull requests. Play Store coming soon — for now, get the APK from our website above.

## 🔎 Keywords

DexBrowser is a lightweight, fast Android web browser and privacy browser
with a built-in ad blocker (no ads), anti-tracking protection, custom DNS,
proxy support (HTTP, HTTPS, SOCKS4, SOCKS5), unlimited Gmail profiles and
multi-account browsing, HTML5 fullscreen video, backup and restore, and a
tiny APK size. An open-source alternative browser for Android — secure
browsing, private browsing, and ad-free web browsing in one small app.
