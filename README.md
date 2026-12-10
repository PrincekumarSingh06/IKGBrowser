# IKGBrowser

A clean, Material You Android browser built with Kotlin, Material 3 components, and `WebView`, featuring a Chrome-inspired New Tab Home UI.

## Features

- **Material You New Tab UI**
  - Top bar with Home shortcut, profile badge, live multi-tab counter, and overflow menu
  - Multicolor `IKGBrowser` wordmark
  - Pill omnibox search bar with `+` quick-tab button, voice search, and visual search trigger
  - Dual **AI Mode** and **Incognito** pill buttons
  - Horizontal pinned **Shortcuts** card (`IKG AI`, `Facebook`, `Cricbuzz`, `YouTube`, `Wikipedia`, `GitHub`, plus custom `+ Add`)
  - Swipeable **IKGBrowser tips** carousel card with 4-dot indicator and quick actions
  - Featured dark GitHub repository preview card
- **WebView Browsing**
  - URL & search resolution with HTTPS upgrade (when Enhanced Security is active)
  - Progress bar, security lock indicator, reload, back/forward history navigation, desktop site toggle, and link sharing
- **Multi-Tab & Incognito Mode**
  - Switch, add, or close regular and Incognito tabs from the tab switcher sheet
  - Dedicated dark Material You palette and non-persistent cache/cookies in Incognito tabs
- **Settings**
  - Choose default search engine (`Google`, `DuckDuckGo`, `Bing`)
  - Toggle Enhanced Safe Browsing / HTTPS-Only, JavaScript, Desktop Mode, and clear cache/cookies

## Building & Downloading the APK

Every push to `main` triggers the **Build Android APK** GitHub Actions workflow (`.github/workflows/build-apk.yml`), which builds `app-debug.apk` and uploads it as the `IKGBrowser-debug-apk` workflow artifact.

To build locally with Gradle + Android SDK (API 35, JDK 17):

```sh
gradle :app:assembleDebug
```
