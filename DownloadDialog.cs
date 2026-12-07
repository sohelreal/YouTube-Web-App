using System;
using System.Diagnostics;
using System.Drawing;
using System.Runtime.InteropServices;
using System.Threading;
using System.Threading.Tasks;
using System.Windows.Forms;

namespace CleanTubeTurbo
{
    public class DownloadDialog : Form
    {
        private readonly string videoUrl;
        private readonly Label lblStatus;
        private readonly ProgressBar progressBar;
        private readonly Panel presetContainer;
        private readonly Button btnCancel;
        private readonly Button btnOpenFolder;
        private readonly Button btnUpdateEngine;

        private CancellationTokenSource? cts;
        private bool isBusy = false;

        [DllImport("dwmapi.dll")]
        private static extern int DwmSetWindowAttribute(IntPtr hwnd, int attr, ref int attrValue, int attrSize);
        private const int DWMWA_USE_IMMERSIVE_DARK_MODE = 20;

        public DownloadDialog(string url, string title)
        {
            videoUrl = url;

            Text = "Download Video / MP3";
            Width = 480;
            Height = 430;
            FormBorderStyle = FormBorderStyle.FixedDialog;
            MaximizeBox = false;
            MinimizeBox = false;
            StartPosition = FormStartPosition.CenterParent;
            BackColor = Color.FromArgb(18, 18, 18);
            ForeColor = Color.White;

            try
            {
                int dark = 1;
                DwmSetWindowAttribute(Handle, DWMWA_USE_IMMERSIVE_DARK_MODE, ref dark, sizeof(int));
            }
            catch { }

            var root = new Panel
            {
                Dock = DockStyle.Fill,
                Padding = new Padding(18, 14, 18, 14)
            };

            var lblTitle = new Label
            {
                Text = string.IsNullOrWhiteSpace(title) ? url : title.Replace(" - YouTube", "").Trim(),
                ForeColor = Color.White,
                Font = new Font("Segoe UI", 10.5f, FontStyle.Bold),
                AutoSize = false,
                Height = 38,
                Dock = DockStyle.Top,
                AutoEllipsis = true
            };

            var lblUrl = new Label
            {
                Text = url,
                ForeColor = Color.FromArgb(150, 150, 150),
                Font = new Font("Segoe UI", 8.2f),
                AutoSize = false,
                Height = 20,
                Dock = DockStyle.Top,
                AutoEllipsis = true
            };

            presetContainer = new Panel
            {
                Dock = DockStyle.Top,
                Height = 200,
                Padding = new Padding(0, 10, 0, 6)
            };

            var lblAudio = CreateSectionLabel("AUDIO (MP3)", 0);
            presetContainer.Controls.Add(lblAudio);

            var btnMp3High = CreatePresetButton("MP3 High (320k)", 0, 22, 206, new DownloadPreset("MP3 320k", true, 0, "0"));
            var btnMp3Std = CreatePresetButton("MP3 Small (128k)", 216, 22, 206, new DownloadPreset("MP3 128k", true, 0, "5"));
            presetContainer.Controls.AddRange(new Control[] { btnMp3High, btnMp3Std });

            var lblVideo = CreateSectionLabel("VIDEO (MP4 — ANY RESOLUTION)", 66);
            presetContainer.Controls.Add(lblVideo);

            var btn360 = CreatePresetButton("360p", 0, 88, 134, new DownloadPreset("360p", false, 360));
            var btn480 = CreatePresetButton("480p", 144, 88, 134, new DownloadPreset("480p", false, 480));
            var btn720 = CreatePresetButton("720p HD", 288, 88, 134, new DownloadPreset("720p HD", false, 720));

            var btn1080 = CreatePresetButton("1080p Full HD", 0, 128, 134, new DownloadPreset("1080p", false, 1080));
            var btn1440 = CreatePresetButton("1440p 2K", 144, 128, 134, new DownloadPreset("1440p 2K", false, 1440));
            var btn2160 = CreatePresetButton("2160p 4K", 288, 128, 134, new DownloadPreset("2160p 4K", false, 2160));

            var btnBest = CreatePresetButton("Best Available Quality (MP4)", 0, 166, 422, new DownloadPreset("Best MP4", false, 0), Color.FromArgb(204, 0, 40));

            presetContainer.Controls.AddRange(new Control[] { btn360, btn480, btn720, btn1080, btn1440, btn2160, btnBest });

            lblStatus = new Label
            {
                Text = "Select a format. Saves to Downloads\\CleanTube",
                ForeColor = Color.FromArgb(180, 180, 180),
                Font = new Font("Segoe UI", 8.5f),
                AutoSize = false,
                Height = 24,
                Dock = DockStyle.Top,
                Padding = new Padding(0, 4, 0, 0),
                AutoEllipsis = true
            };

            progressBar = new ProgressBar
            {
                Dock = DockStyle.Top,
                Height = 12,
                Minimum = 0,
                Maximum = 100,
                Value = 0,
                Style = ProgressBarStyle.Continuous
            };

            var footer = new FlowLayoutPanel
            {
                Dock = DockStyle.Bottom,
                Height = 38,
                FlowDirection = FlowDirection.RightToLeft,
                Padding = new Padding(0, 6, 0, 0)
            };

            btnCancel = CreateFooterButton("Close", 84);
            btnCancel.Click += (_, _) =>
            {
                if (isBusy)
                {
                    cts?.Cancel();
                }
                else
                {
                    Close();
                }
            };

            btnOpenFolder = CreateFooterButton("Open Folder", 104);
            btnOpenFolder.Click += (_, _) =>
            {
                try
                {
                    System.IO.Directory.CreateDirectory(VideoDownloader.DownloadsDir);
                    Process.Start(new ProcessStartInfo("explorer.exe", VideoDownloader.DownloadsDir) { UseShellExecute = true });
                }
                catch { }
            };

            btnUpdateEngine = CreateFooterButton("Update yt-dlp", 110);
            btnUpdateEngine.Click += async (_, _) => await RunUpdateEngineAsync();

            footer.Controls.AddRange(new Control[] { btnCancel, btnOpenFolder, btnUpdateEngine });

            root.Controls.Add(progressBar);
            root.Controls.Add(lblStatus);
            root.Controls.Add(presetContainer);
            root.Controls.Add(lblUrl);
            root.Controls.Add(lblTitle);
            root.Controls.Add(footer);

            Controls.Add(root);

            FormClosing += (_, _) =>
            {
                cts?.Cancel();
            };
        }

        private static Label CreateSectionLabel(string text, int top)
        {
            return new Label
            {
                Text = text,
                ForeColor = Color.FromArgb(255, 77, 109),
                Font = new Font("Segoe UI", 8f, FontStyle.Bold),
                AutoSize = true,
                Location = new Point(0, top)
            };
        }

        private Button CreatePresetButton(string text, int left, int top, int width, DownloadPreset preset, Color? bg = null)
        {
            var btn = new Button
            {
                Text = text,
                Location = new Point(left, top),
                Size = new Size(width, 32),
                FlatStyle = FlatStyle.Flat,
                BackColor = bg ?? Color.FromArgb(36, 36, 36),
                ForeColor = Color.White,
                Font = new Font("Segoe UI", 8.8f, bg.HasValue ? FontStyle.Bold : FontStyle.Regular),
                Cursor = Cursors.Hand
            };
            btn.FlatAppearance.BorderSize = 0;
            btn.FlatAppearance.MouseOverBackColor = bg.HasValue ? Color.FromArgb(230, 15, 55) : Color.FromArgb(58, 58, 58);
            btn.Click += async (_, _) => await StartDownloadAsync(preset);
            return btn;
        }

        private static Button CreateFooterButton(string text, int width)
        {
            var btn = new Button
            {
                Text = text,
                Width = width,
                Height = 28,
                FlatStyle = FlatStyle.Flat,
                BackColor = Color.FromArgb(38, 38, 38),
                ForeColor = Color.White,
                Font = new Font("Segoe UI", 8.5f),
                Cursor = Cursors.Hand,
                Margin = new Padding(6, 0, 0, 0)
            };
            btn.FlatAppearance.BorderSize = 0;
            btn.FlatAppearance.MouseOverBackColor = Color.FromArgb(60, 60, 60);
            return btn;
        }

        private void SetBusy(bool busy)
        {
            isBusy = busy;
            presetContainer.Enabled = !busy;
            btnUpdateEngine.Enabled = !busy;
            btnCancel.Text = busy ? "Cancel" : "Close";
        }

        private async Task StartDownloadAsync(DownloadPreset preset)
        {
            cts?.Dispose();
            cts = new CancellationTokenSource();
            SetBusy(true);
            progressBar.Value = 0;

            try
            {
                await VideoDownloader.DownloadMediaAsync(
                    videoUrl,
                    preset,
                    (status, pct) =>
                    {
                        if (!IsDisposed)
                        {
                            BeginInvoke(() =>
                            {
                                lblStatus.Text = status;
                                progressBar.Value = Math.Clamp(pct, 0, 100);
                            });
                        }
                    },
                    cts.Token);
            }
            catch (OperationCanceledException)
            {
                if (!IsDisposed)
                {
                    lblStatus.Text = "Download cancelled.";
                    progressBar.Value = 0;
                }
            }
            catch (Exception ex)
            {
                if (!IsDisposed)
                {
                    lblStatus.Text = "Error: " + ex.Message;
                }
            }
            finally
            {
                if (!IsDisposed)
                {
                    SetBusy(false);
                }
            }
        }

        private async Task RunUpdateEngineAsync()
        {
            cts?.Dispose();
            cts = new CancellationTokenSource();
            SetBusy(true);
            lblStatus.Text = "Checking yt-dlp update...";
            progressBar.Style = ProgressBarStyle.Marquee;

            try
            {
                string result = await VideoDownloader.UpdateYtDlpAsync(cts.Token);
                if (!IsDisposed)
                {
                    lblStatus.Text = result.Split('\n')[0];
                }
            }
            catch (Exception ex)
            {
                if (!IsDisposed)
                {
                    lblStatus.Text = "Update failed: " + ex.Message;
                }
            }
            finally
            {
                if (!IsDisposed)
                {
                    progressBar.Style = ProgressBarStyle.Continuous;
                    progressBar.Value = 0;
                    SetBusy(false);
                }
            }
        }
    }
}
