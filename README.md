# CleanTube Turbo for Windows — v3

A native, superfast Windows YouTube player built with **C# (.NET 10) + Microsoft Edge WebView2**—now with **Multi-Tab Browsing** and an **Any-Resolution Video & MP3 Downloader**.

## What's New in v3
- **Multi-Tab Browsing:**
  - **Right-click** any video thumbnail to **Open in New Tab**, **Open in Background Tab**, or **Download Video / MP3...**.
  - **Middle-click** any video to open it in a background tab, or **Ctrl+Click** to open it in a new active tab.
  - Use the top dark tab strip (`+` to open a tab, `×` or middle-click a tab to close).
- **Download Any Resolution Video & MP3:**
  - Click **⬇ Download** in the toolbar (or press `Ctrl+D`) while watching any video.
  - Choose **MP3 (320k / 128k)** or **MP4 (360p, 480p, 720p HD, 1080p, 1440p 2K, 2160p 4K, or Best Available)**.
  - Automatically downloads the official `yt-dlp.exe` and `FFmpeg` into `%LOCALAPPDATA%\CleanTubeTurbo\tools` on your first download—no manual setup required.
  - Files save directly to `Downloads\CleanTube` with live progress, speed, and ETA.

## Keyboard Shortcuts
- `Ctrl + T` — New Tab
- `Ctrl + W` — Close Current Tab
- `Ctrl + Tab` — Switch to Next Tab
- `Ctrl + D` — Download Current Video / MP3
- `Ctrl + P` — Always on Top (Pin)
- `F11` — Toggle Fullscreen
- `F5` — Reload

## How to Build on GitHub (Free)
1. Upload all files from this ZIP (including `.github/workflows/build-windows.yml`) to your GitHub repository.
2. Go to the **Actions** tab and wait for **Build CleanTube Turbo (Windows)** to finish.
3. Download **CleanTubeTurbo-Windows** from **Artifacts**, unzip it, and run `CleanTubeTurbo.exe`.
