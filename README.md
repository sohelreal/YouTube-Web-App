# CleanTube Music (Turbo) for Android — v3

A superfast, YT Music-inspired Android player with multi-tab browsing, any-resolution Video + MP3 downloader, bulletproof background playback, lock-screen media controls, ad blocking, and SponsorBlock.

## What's New in v3
- **Open Videos in New Tab (Multi-Tab System):**
  - **Long-press any video** to open it in a **New Tab**, **Background Tab**, **Download directly**, or **Copy Link**.
  - Tap the **Tabs badge (`1`)** in the top bar to switch between open tabs, open a `+ New Tab`, or close tabs without losing your Home/Search scroll position.
  - Supports `target="_blank"` / `window.open` links natively as new tabs.
- **Built-In Video & MP3 Downloader (yt-dlp + FFmpeg):**
  - Tap the **Download (`↓`)** button in the top bar (or long-press any video) to choose **MP3 (320k / 128k)** or **MP4 Video (360p, 480p, 720p, 1080p, 1440p 2K, 2160p 4K, or Best)**.
  - Automatically merges high-resolution video + audio via bundled FFmpeg and saves directly to `Downloads/CleanTube/` with live notification progress.
  - Includes a one-tap **Update Downloader Engine** button in Player Controls to keep `yt-dlp` up to date.
- **All v2 Features Included:**
  - True background playback with `WebViewCompat.addDocumentStartJavaScript`, `mediaPlayback` Foreground Service, WakeLock, and lock-screen `MediaSessionCompat` controls.
  - YT Music OLED dark theme (`#030303`), inline search, AdBlock, SponsorBlock, and Hide Shorts toggle.

## How to Build Your APK on GitHub (Free)
1. Upload all files from this ZIP (including `.github/workflows/build-android.yml`) to your GitHub repository.
2. Open the **Actions** tab and wait for **Build CleanTube Music APK** to finish.
3. Download **CleanTubeMusic-Android-APK** under **Artifacts**, unzip it, and install `app-debug.apk`.
