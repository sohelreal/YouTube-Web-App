using System;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Runtime.InteropServices;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace CleanTubeTurbo
{
    public class MainForm : Form
    {
        private readonly WebView2 webView;
        private readonly Panel topBar;
        private readonly Button btnBack;
        private readonly Button btnForward;
        private readonly Button btnReload;
        private readonly Button btnHome;
        private readonly Button btnAdBlock;
        private readonly Button btnSponsorBlock;
        private readonly Button btnPin;
        private readonly Label lblStatus;

        private bool adBlockEnabled = true;
        private bool sponsorBlockEnabled = true;
        private bool isFullscreen = false;
        private FormWindowState previousWindowState = FormWindowState.Normal;
        private FormBorderStyle previousBorderStyle = FormBorderStyle.Sizable;
        private Rectangle previousBounds;

        [DllImport("dwmapi.dll")]
        private static extern int DwmSetWindowAttribute(IntPtr hwnd, int attr, ref int attrValue, int attrSize);

        private const int DWMWA_USE_IMMERSIVE_DARK_MODE = 20;

        public MainForm()
        {
            Text = "CleanTube Turbo";
            Width = 1280;
            Height = 800;
            MinimumSize = new Size(800, 500);
            StartPosition = FormStartPosition.CenterScreen;
            BackColor = Color.FromArgb(15, 15, 15);
            KeyPreview = true;

            EnableDarkTitleBar();

            topBar = new Panel
            {
                Dock = DockStyle.Top,
                Height = 36,
                BackColor = Color.FromArgb(18, 18, 18),
                Padding = new Padding(6, 4, 6, 4)
            };

            btnBack = CreateToolbarButton("◀", "Back (Alt+Left)", 34);
            btnForward = CreateToolbarButton("▶", "Forward (Alt+Right)", 34);
            btnReload = CreateToolbarButton("↻", "Reload (F5)", 34);
            btnHome = CreateToolbarButton("Home", "YouTube Home (Alt+Home)", 60);
            btnAdBlock = CreateToolbarButton("AdBlock: ON", "Toggle Ad Blocker", 96, Color.FromArgb(24, 92, 55));
            btnSponsorBlock = CreateToolbarButton("SponsorBlock: ON", "Auto-skip in-video sponsors", 128, Color.FromArgb(24, 92, 55));
            btnPin = CreateToolbarButton("Pin: OFF", "Always on Top (Ctrl+T)", 76);

            lblStatus = new Label
            {
                Text = "Turbo Engine (WebView2)",
                ForeColor = Color.FromArgb(150, 150, 150),
                AutoSize = true,
                Dock = DockStyle.Right,
                TextAlign = ContentAlignment.MiddleRight,
                Padding = new Padding(0, 6, 8, 0),
                Font = new Font("Segoe UI", 8.5f)
            };

            var flow = new FlowLayoutPanel
            {
                Dock = DockStyle.Fill,
                FlowDirection = FlowDirection.LeftToRight,
                WrapContents = false,
                BackColor = Color.Transparent
            };

            flow.Controls.AddRange(new Control[]
            {
                btnBack, btnForward, btnReload, btnHome, btnAdBlock, btnSponsorBlock, btnPin
            });

            topBar.Controls.Add(flow);
            topBar.Controls.Add(lblStatus);

            webView = new WebView2
            {
                Dock = DockStyle.Fill,
                DefaultBackgroundColor = Color.FromArgb(15, 15, 15)
            };

            Controls.Add(webView);
            Controls.Add(topBar);

            WireEvents();
            Load += async (_, _) => await InitializeWebViewAsync();
        }

        private void EnableDarkTitleBar()
        {
            try
            {
                int dark = 1;
                DwmSetWindowAttribute(Handle, DWMWA_USE_IMMERSIVE_DARK_MODE, ref dark, sizeof(int));
            }
            catch
            {
                // Ignore on older Windows versions
            }
        }

        private static Button CreateToolbarButton(string text, string tooltip, int width, Color? backColor = null)
        {
            var btn = new Button
            {
                Text = text,
                Width = width,
                Height = 26,
                FlatStyle = FlatStyle.Flat,
                BackColor = backColor ?? Color.FromArgb(34, 34, 34),
                ForeColor = Color.White,
                Font = new Font("Segoe UI", 8.5f, FontStyle.Regular),
                Cursor = Cursors.Hand,
                Margin = new Padding(0, 0, 6, 0),
                TabStop = false
            };
            btn.FlatAppearance.BorderSize = 0;
            btn.FlatAppearance.MouseOverBackColor = Color.FromArgb(55, 55, 55);
            var tip = new ToolTip();
            tip.SetToolTip(btn, tooltip);
            return btn;
        }

        private void WireEvents()
        {
            btnBack.Click += (_, _) => { if (webView.CoreWebView2?.CanGoBack == true) webView.CoreWebView2.GoBack(); };
            btnForward.Click += (_, _) => { if (webView.CoreWebView2?.CanGoForward == true) webView.CoreWebView2.GoForward(); };
            btnReload.Click += (_, _) => webView.CoreWebView2?.Reload();
            btnHome.Click += (_, _) => webView.CoreWebView2?.Navigate("https://www.youtube.com");

            btnAdBlock.Click += async (_, _) =>
            {
                adBlockEnabled = !adBlockEnabled;
                btnAdBlock.Text = adBlockEnabled ? "AdBlock: ON" : "AdBlock: OFF";
                btnAdBlock.BackColor = adBlockEnabled ? Color.FromArgb(24, 92, 55) : Color.FromArgb(110, 35, 35);
                if (webView.CoreWebView2 != null)
                {
                    await webView.CoreWebView2.ExecuteScriptAsync($"window.__ctAdBlock = {(adBlockEnabled ? "true" : "false")};");
                    webView.CoreWebView2.Reload();
                }
            };

            btnSponsorBlock.Click += async (_, _) =>
            {
                sponsorBlockEnabled = !sponsorBlockEnabled;
                btnSponsorBlock.Text = sponsorBlockEnabled ? "SponsorBlock: ON" : "SponsorBlock: OFF";
                btnSponsorBlock.BackColor = sponsorBlockEnabled ? Color.FromArgb(24, 92, 55) : Color.FromArgb(50, 50, 50);
                if (webView.CoreWebView2 != null)
                {
                    await webView.CoreWebView2.ExecuteScriptAsync($"window.__ctSponsorBlock = {(sponsorBlockEnabled ? "true" : "false")};");
                }
            };

            btnPin.Click += (_, _) => ToggleAlwaysOnTop();

            KeyDown += (_, e) =>
            {
                if (e.KeyCode == Keys.F11)
                {
                    SetFullscreen(!isFullscreen);
                    e.Handled = true;
                }
                else if (e.KeyCode == Keys.F5)
                {
                    webView.CoreWebView2?.Reload();
                    e.Handled = true;
                }
                else if (e.Control && e.KeyCode == Keys.T)
                {
                    ToggleAlwaysOnTop();
                    e.Handled = true;
                }
                else if (e.Alt && e.KeyCode == Keys.Home)
                {
                    webView.CoreWebView2?.Navigate("https://www.youtube.com");
                    e.Handled = true;
                }
            };
        }

        private void ToggleAlwaysOnTop()
        {
            TopMost = !TopMost;
            btnPin.Text = TopMost ? "Pin: ON" : "Pin: OFF";
            btnPin.BackColor = TopMost ? Color.FromArgb(30, 80, 140) : Color.FromArgb(34, 34, 34);
        }

        private void SetFullscreen(bool fullscreen)
        {
            if (isFullscreen == fullscreen) return;
            isFullscreen = fullscreen;

            if (fullscreen)
            {
                previousWindowState = WindowState;
                previousBorderStyle = FormBorderStyle;
                previousBounds = Bounds;

                topBar.Visible = false;
                FormBorderStyle = FormBorderStyle.None;
                WindowState = FormWindowState.Normal;
                Bounds = Screen.FromControl(this).Bounds;
            }
            else
            {
                FormBorderStyle = previousBorderStyle;
                WindowState = previousWindowState;
                if (previousWindowState == FormWindowState.Normal)
                {
                    Bounds = previousBounds;
                }
                topBar.Visible = true;
            }
        }

        private async Task InitializeWebViewAsync()
        {
            try
            {
                string userDataFolder = Path.Combine(
                    Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                    "CleanTubeTurbo",
                    "WebView2Cache"
                );

                var options = new CoreWebView2EnvironmentOptions(
                    "--autoplay-policy=no-user-gesture-required " +
                    "--enable-gpu-rasterization " +
                    "--disable-background-timer-throttling"
                );

                var env = await CoreWebView2Environment.CreateAsync(null, userDataFolder, options);
                await webView.EnsureCoreWebView2Async(env);

                var core = webView.CoreWebView2;

                // Performance & UX settings
                core.Settings.IsStatusBarEnabled = false;
                core.Settings.AreDefaultContextMenusEnabled = true;
                core.Settings.IsZoomControlEnabled = true;
                core.Settings.AreBrowserAcceleratorKeysEnabled = true;

                // Targeted native network-level ad blocking (zero overhead on video streams & images)
                string[] adFilters =
                {
                    "*://*.doubleclick.net/*",
                    "*://*.googlesyndication.com/*",
                    "*://*.googleadservices.com/*",
                    "*://*.adservice.google.com/*",
                    "*://*.adservice.google.ca/*",
                    "*://*.youtube.com/pagead/*",
                    "*://*.youtube.com/ptracking*",
                    "*://*.youtube.com/api/stats/ads*",
                    "*://*.youtube.com/youtubei/v1/player/ad_break*",
                    "*://*.youtube.com/youtubei/v1/log_event*",
                    "*://*.youtube.com/get_midroll_*",
                    "*://*.googlevideo.com/videogoodput*",
                    "*://play.google.com/log*"
                };

                foreach (string pattern in adFilters)
                {
                    core.AddWebResourceRequestedFilter(pattern, CoreWebView2WebResourceContext.All);
                }

                core.WebResourceRequested += (_, args) =>
                {
                    if (adBlockEnabled)
                    {
                        args.Response = core.Environment.CreateWebResourceResponse(null, 204, "No Content", "");
                    }
                };

                // Native fullscreen sync with YouTube player button
                core.ContainsFullScreenElementChanged += (_, _) =>
                {
                    SetFullscreen(core.ContainsFullScreenElement);
                };

                // Keep Google login inside app, open external links in default browser
                core.NewWindowRequested += (_, args) =>
                {
                    string uri = args.Uri ?? "";
                    if (uri.StartsWith("https://accounts.google.com", StringComparison.OrdinalIgnoreCase) ||
                        uri.StartsWith("https://www.youtube.com", StringComparison.OrdinalIgnoreCase))
                    {
                        return;
                    }

                    args.Handled = true;
                    try
                    {
                        Process.Start(new ProcessStartInfo(uri) { UseShellExecute = true });
                    }
                    catch { }
                };

                core.DocumentTitleChanged += (_, _) =>
                {
                    string title = core.DocumentTitle;
                    Text = string.IsNullOrWhiteSpace(title) ? "CleanTube Turbo" : $"{title} - CleanTube Turbo";
                };

                // Inject ultra-lightweight CSS + ad skipper + SponsorBlock
                await core.AddScriptToExecuteOnDocumentCreatedAsync(GetInjectedScript());

                core.Navigate("https://www.youtube.com");
            }
            catch (Exception ex)
            {
                MessageBox.Show(
                    "Could not start Microsoft Edge WebView2 Runtime.\n\n" +
                    "Please make sure Windows Update or Edge WebView2 Runtime is installed.\n\n" +
                    ex.Message,
                    "CleanTube Turbo",
                    MessageBoxButtons.OK,
                    MessageBoxIcon.Error
                );
            }
        }

        private static string GetInjectedScript()
        {
            return @"
(function () {
  if (window.__ctInitialized) return;
  window.__ctInitialized = true;
  window.__ctAdBlock = true;
  window.__ctSponsorBlock = true;

  // 1. Pure CSS hiding (0% JS CPU cost) + disable heavy YouTube Ambient Mode blur
  const style = document.createElement('style');
  style.id = 'cleantube-turbo-css';
  style.textContent = `
    ytd-ad-slot-renderer,
    ytd-in-feed-ad-layout-renderer,
    ytd-promoted-sparkles-web-renderer,
    ytd-promoted-video-renderer,
    ytd-display-ad-renderer,
    ytd-companion-slot-renderer,
    ytd-action-companion-ad-renderer,
    ytd-banner-promo-renderer,
    ytd-statement-banner-renderer,
    ytd-video-masthead-ad-v3-renderer,
    ytd-primetime-promo-renderer,
    #masthead-ad,
    #player-ads,
    .ytp-ad-overlay-container,
    .ytp-ad-message-container,
    .ytd-merch-shelf-renderer,
    ytd-enforcement-message-view-model,
    #cinematics,
    #cinematics-container {
      display: none !important;
    }
  `;

  const attachCss = () => {
    if (!document.getElementById('cleantube-turbo-css') && (document.head || document.documentElement)) {
      (document.head || document.documentElement).appendChild(style);
    }
  };
  attachCss();
  document.addEventListener('DOMContentLoaded', attachCss, { once: true });

  // 2. Ultra-lightweight video ad skipper (no heavy MutationObserver!)
  const skipSelectors = '.ytp-skip-ad-button, .ytp-ad-skip-button, .ytp-ad-skip-button-modern, button[id^=""skip-button""]';

  setInterval(() => {
    if (!window.__ctAdBlock) return;

    const player = document.getElementById('movie_player');
    if (player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'))) {
      const video = player.querySelector('video.html5-main-video');
      if (video) {
        video.muted = true;
        if (isFinite(video.duration) && video.duration > 0) {
          video.currentTime = video.duration;
        } else {
          video.playbackRate = 16;
        }
      }
      const skipBtn = document.querySelector(skipSelectors);
      if (skipBtn) skipBtn.click();
    }

    const enforcement = document.querySelector('ytd-enforcement-message-view-model');
    if (enforcement) {
      const dialog = enforcement.closest('tp-yt-paper-dialog');
      if (dialog) dialog.remove();
      const backdrop = document.querySelector('tp-yt-iron-overlay-backdrop');
      if (backdrop) backdrop.remove();
      const video = document.querySelector('video.html5-main-video');
      if (video && video.paused) video.play().catch(() => {});
    }
  }, 500);

  // 3. Lightweight SponsorBlock (fetches once per video ID)
  let lastVideoId = null;
  let sponsorSegments = [];

  async function loadSponsorSegments(videoId) {
    sponsorSegments = [];
    if (!videoId || !window.__ctSponsorBlock) return;
    try {
      const resp = await fetch(
        'https://sponsor.ajay.app/api/skipSegments?videoID=' +
        encodeURIComponent(videoId) +
        '&categories=' + encodeURIComponent(JSON.stringify(['sponsor', 'selfpromo']))
      );
      if (resp.ok) {
        const data = await resp.json();
        if (Array.isArray(data)) {
          sponsorSegments = data.map(item => item.segment).filter(Boolean);
        }
      }
    } catch (_) {}
  }

  setInterval(() => {
    if (!window.__ctSponsorBlock) return;
    const params = new URLSearchParams(location.search);
    const vid = params.get('v');
    if (vid !== lastVideoId) {
      lastVideoId = vid;
      loadSponsorSegments(vid);
    }

    if (sponsorSegments.length > 0) {
      const video = document.querySelector('video.html5-main-video');
      if (video && !video.paused) {
        const t = video.currentTime;
        for (const [start, end] of sponsorSegments) {
          if (t >= start && t < end - 0.5) {
            video.currentTime = end;
            break;
          }
        }
      }
    }
  }, 800);
})();
";
        }
    }
}
