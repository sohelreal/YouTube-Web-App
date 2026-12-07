# CleanTube Turbo for Windows

A native, superfast Windows YouTube player built with **C# (.NET 10) + Microsoft Edge WebView2**—no heavy Electron bloat.

## Why It's Fast
- **Native WebView2 Engine:** Uses Windows' built-in, hardware-accelerated Chromium engine instead of unpacking a 120MB Electron bundle on every launch.
- **Targeted Network Ad Blocking:** Only intercepts known ad/tracker URLs at the native layer; video streams and thumbnails load at 100% full speed.
- **Zero DOM Lag:** Removed heavy `MutationObserver` loops and disabled YouTube's GPU-heavy Ambient Mode blur.
- **Built-in SponsorBlock:** Automatically skips in-video sponsor reads and self-promos.

## How to Build on GitHub (Free)
1. Upload all files from this ZIP (including `.github/workflows/build-windows.yml`) to a GitHub repository.
2. Go to the **Actions** tab and wait for **Build CleanTube Turbo (Windows)** to finish (usually under 1 minute).
3. Download **CleanTubeTurbo-Windows** from **Artifacts**, unzip it, and run `CleanTubeTurbo.exe`.

## Keyboard Shortcuts
- `F11` — Toggle Fullscreen
- `Ctrl + T` — Always on Top (Pin)
- `Alt + Home` — YouTube Home
- `Alt + Left / Right` — Back / Forward
- `F5` — Reload
