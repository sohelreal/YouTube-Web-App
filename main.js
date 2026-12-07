const { app, BrowserWindow, Menu, session, shell } = require('electron');
const path = require('path');

let mainWindow;
let adBlockEnabled = true;

const AD_URL_PATTERNS = [
  '*://*.doubleclick.net/*',
  '*://*.googlesyndication.com/*',
  '*://*.googleadservices.com/*',
  '*://*.adservice.google.com/*',
  '*://*.adservice.google.ca/*',
  '*://*.youtube.com/pagead/*',
  '*://*.youtube.com/ptracking*',
  '*://*.youtube.com/api/stats/ads*',
  '*://*.youtube.com/youtubei/v1/player/ad_break*',
  '*://*.youtube.com/get_midroll_*',
  '*://*.googlevideo.com/videogoodput*',
  '*://static.doubleclick.net/*'
];

function setupAdBlocker() {
  session.defaultSession.webRequest.onBeforeRequest(
    { urls: AD_URL_PATTERNS },
    (details, callback) => {
      if (adBlockEnabled) {
        callback({ cancel: true });
      } else {
        callback({ cancel: false });
      }
    }
  );
}

function buildMenu() {
  const template = [
    {
      label: 'Navigation',
      submenu: [
        {
          label: 'Home',
          accelerator: 'Alt+Home',
          click: () => mainWindow.loadURL('https://www.youtube.com')
        },
        {
          label: 'Back',
          accelerator: 'Alt+Left',
          click: () => {
            if (mainWindow.webContents.canGoBack()) {
              mainWindow.webContents.goBack();
            }
          }
        },
        {
          label: 'Forward',
          accelerator: 'Alt+Right',
          click: () => {
            if (mainWindow.webContents.canGoForward()) {
              mainWindow.webContents.goForward();
            }
          }
        },
        {
          label: 'Reload',
          accelerator: 'CmdOrCtrl+R',
          click: () => mainWindow.webContents.reload()
        },
        { type: 'separator' },
        { role: 'quit' }
      ]
    },
    {
      label: 'Controls',
      submenu: [
        {
          label: 'Ad Blocker Enabled',
          type: 'checkbox',
          checked: adBlockEnabled,
          click: (menuItem) => {
            adBlockEnabled = menuItem.checked;
            mainWindow.webContents.send('toggle-adblock', adBlockEnabled);
            mainWindow.webContents.reload();
          }
        },
        {
          label: 'Always on Top',
          type: 'checkbox',
          accelerator: 'CmdOrCtrl+T',
          checked: false,
          click: (menuItem) => {
            mainWindow.setAlwaysOnTop(menuItem.checked);
          }
        },
        { type: 'separator' },
        { role: 'togglefullscreen' },
        { role: 'resetZoom' },
        { role: 'zoomIn' },
        { role: 'zoomOut' }
      ]
    }
  ];

  const menu = Menu.buildFromTemplate(template);
  Menu.setApplicationMenu(menu);
}

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1280,
    height: 800,
    minWidth: 800,
    minHeight: 500,
    title: 'CleanTube',
    backgroundColor: '#0f0f0f',
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: false
    }
  });

  // Use a standard Chrome user agent for full compatibility & login support
  const userAgent =
    'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
  mainWindow.webContents.setUserAgent(userAgent);

  // Open external links in default browser, allow Google auth popups inside app
  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (
      url.startsWith('https://accounts.google.com') ||
      url.startsWith('https://www.youtube.com')
    ) {
      return { action: 'allow' };
    }
    shell.openExternal(url);
    return { action: 'deny' };
  });

  mainWindow.loadURL('https://www.youtube.com');
  buildMenu();
}

app.whenReady().then(() => {
  setupAdBlocker();
  createWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      createWindow();
    }
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') {
    app.quit();
  }
});
