# CleanTube for Windows

A lightweight, open-source Windows desktop app for watching YouTube without ads, built with Electron.

## Features
- **Full YouTube Experience:** Browse, search, watch in up to 4K, and optionally sign in to your Google account.
- **Built-In Ad Blocking:** Blocks ad network requests at the Chromium session level, hides sponsored banners/cards, and auto-skips video ads.
- **Desktop Controls:** Includes Always-on-Top mode (`Ctrl+T`), Ad-Blocker toggle, Back/Forward navigation, and Home shortcut.
- **Portable Windows `.exe`:** Compiles directly on GitHub Actions—no local setup required.

## How to Build the Windows `.exe` on GitHub (Free)
1. Create a new repository on GitHub.
2. Unzip this archive and upload all files (including the `.github` folder) to your repository.
3. Open the **Actions** tab in your GitHub repository.
4. The **Build Windows App** workflow will run automatically (or click **Run workflow** manually).
5. When the build finishes, click the workflow run and download **CleanTube-Windows-Portable** under **Artifacts**.
6. Unzip it and double-click `CleanTube.exe` to run.

## Run Locally (Optional)
If you have Node.js installed on Windows:
```bash
npm install
npm start
```
To build the portable `.exe` locally:
```bash
npm run build:win
```
