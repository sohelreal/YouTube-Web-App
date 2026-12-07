using System;
using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Net.Http;
using System.Text.RegularExpressions;
using System.Threading;
using System.Threading.Tasks;

namespace CleanTubeTurbo
{
    public sealed class DownloadPreset
    {
        public string Label { get; }
        public bool IsAudio { get; }
        public int MaxHeight { get; }
        public string AudioQuality { get; }

        public DownloadPreset(string label, bool isAudio, int maxHeight, string audioQuality = "0")
        {
            Label = label;
            IsAudio = isAudio;
            MaxHeight = maxHeight;
            AudioQuality = audioQuality;
        }
    }

    public static class VideoDownloader
    {
        private const string YtDlpUrl = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp.exe";
        private const string FfmpegZipUrl = "https://github.com/yt-dlp/FFmpeg-Builds/releases/download/latest/ffmpeg-master-latest-win64-gpl.zip";

        private static readonly HttpClient Http = new()
        {
            Timeout = TimeSpan.FromMinutes(10)
        };

        public static string ToolsDir => Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
            "CleanTubeTurbo",
            "tools"
        );

        public static string DownloadsDir => Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.UserProfile),
            "Downloads",
            "CleanTube"
        );

        public static string YtDlpPath => Path.Combine(ToolsDir, "yt-dlp.exe");
        public static string FfmpegPath => Path.Combine(ToolsDir, "ffmpeg.exe");

        public static async Task EnsureToolsAsync(Action<string, int> reportProgress, CancellationToken ct)
        {
            Directory.CreateDirectory(ToolsDir);
            Directory.CreateDirectory(DownloadsDir);

            if (!File.Exists(YtDlpPath))
            {
                reportProgress("First-time setup: downloading yt-dlp engine...", 10);
                await DownloadFileAsync(YtDlpUrl, YtDlpPath, p =>
                    reportProgress($"Downloading yt-dlp engine... {p}%", 10 + (int)(p * 0.3)), ct);
            }

            if (!File.Exists(FfmpegPath))
            {
                string tempZip = Path.Combine(ToolsDir, "ffmpeg_download.zip");
                try
                {
                    reportProgress("First-time setup: downloading FFmpeg for HD/MP3...", 40);
                    await DownloadFileAsync(FfmpegZipUrl, tempZip, p =>
                        reportProgress($"Downloading FFmpeg... {p}%", 40 + (int)(p * 0.45)), ct);

                    reportProgress("Extracting FFmpeg...", 88);
                    await Task.Run(() =>
                    {
                        using var archive = ZipFile.OpenRead(tempZip);
                        foreach (var entry in archive.Entries)
                        {
                            if (entry.Name.Equals("ffmpeg.exe", StringComparison.OrdinalIgnoreCase) ||
                                entry.Name.Equals("ffprobe.exe", StringComparison.OrdinalIgnoreCase))
                            {
                                string dest = Path.Combine(ToolsDir, entry.Name);
                                entry.ExtractToFile(dest, overwrite: true);
                            }
                        }
                    }, ct);
                }
                finally
                {
                    if (File.Exists(tempZip))
                    {
                        try { File.Delete(tempZip); } catch { }
                    }
                }
            }

            reportProgress("Tools ready.", 100);
        }

        private static async Task DownloadFileAsync(string url, string destinationPath, Action<int> onPercent, CancellationToken ct)
        {
            using var response = await Http.GetAsync(url, HttpCompletionOption.ResponseHeadersRead, ct);
            response.EnsureSuccessStatusCode();

            long? totalBytes = response.Content.Headers.ContentLength;
            string tempFile = destinationPath + ".part";

            await using (var input = await response.Content.ReadAsStreamAsync(ct))
            await using (var output = new FileStream(tempFile, FileMode.Create, FileAccess.Write, FileShare.None, 81920, true))
            {
                var buffer = new byte[81920];
                long readTotal = 0;
                int lastPercent = -1;
                int bytesRead;

                while ((bytesRead = await input.ReadAsync(buffer, ct)) > 0)
                {
                    await output.WriteAsync(buffer.AsMemory(0, bytesRead), ct);
                    readTotal += bytesRead;
                    if (totalBytes.HasValue && totalBytes.Value > 0)
                    {
                        int pct = (int)Math.Clamp(readTotal * 100 / totalBytes.Value, 0, 100);
                        if (pct != lastPercent)
                        {
                            lastPercent = pct;
                            onPercent(pct);
                        }
                    }
                }
            }

            File.Move(tempFile, destinationPath, overwrite: true);
        }

        public static async Task<string> UpdateYtDlpAsync(CancellationToken ct)
        {
            Directory.CreateDirectory(ToolsDir);
            if (!File.Exists(YtDlpPath))
            {
                await DownloadFileAsync(YtDlpUrl, YtDlpPath, _ => { }, ct);
                return "Downloaded latest yt-dlp.exe";
            }

            var psi = new ProcessStartInfo
            {
                FileName = YtDlpPath,
                Arguments = "-U",
                UseShellExecute = false,
                RedirectStandardOutput = true,
                RedirectStandardError = true,
                CreateNoWindow = true
            };

            using var proc = Process.Start(psi) ?? throw new InvalidOperationException("Failed to start yt-dlp.");
            string output = await proc.StandardOutput.ReadToEndAsync(ct);
            string err = await proc.StandardError.ReadToEndAsync(ct);
            await proc.WaitForExitAsync(ct);
            string combined = (output + "\n" + err).Trim();
            return string.IsNullOrWhiteSpace(combined) ? "yt-dlp is up to date." : combined;
        }

        public static async Task DownloadMediaAsync(
            string videoUrl,
            DownloadPreset preset,
            Action<string, int> reportProgress,
            CancellationToken ct)
        {
            await EnsureToolsAsync(reportProgress, ct);

            Directory.CreateDirectory(DownloadsDir);
            string outputTemplate = Path.Combine(DownloadsDir, $"%(title).120B [{preset.Label}].%(ext)s");

            string args;
            if (preset.IsAudio)
            {
                args =
                    $"--newline --no-playlist --no-mtime --ffmpeg-location \"{ToolsDir}\" " +
                    $"-x --audio-format mp3 --audio-quality {preset.AudioQuality} --embed-metadata " +
                    $"-o \"{outputTemplate}\" \"{videoUrl}\"";
            }
            else
            {
                string formatSelector = preset.MaxHeight > 0
                    ? $"bestvideo[height<={preset.MaxHeight}]+bestaudio/best[height<={preset.MaxHeight}]/best"
                    : "bestvideo+bestaudio/best";

                args =
                    $"--newline --no-playlist --no-mtime --ffmpeg-location \"{ToolsDir}\" " +
                    $"-f \"{formatSelector}\" --merge-output-format mp4 " +
                    $"-o \"{outputTemplate}\" \"{videoUrl}\"";
            }

            reportProgress($"Starting {preset.Label} download...", 0);

            var psi = new ProcessStartInfo
            {
                FileName = YtDlpPath,
                Arguments = args,
                UseShellExecute = false,
                RedirectStandardOutput = true,
                RedirectStandardError = true,
                CreateNoWindow = true
            };

            using var proc = Process.Start(psi) ?? throw new InvalidOperationException("Failed to start yt-dlp.");
            using var reg = ct.Register(() =>
            {
                try { if (!proc.HasExited) proc.Kill(entireProcessTree: true); } catch { }
            });

            var pctRegex = new Regex(@"(\d{1,3}(?:\.\d+)?)%", RegexOptions.Compiled);
            string lastError = "";

            var stdoutTask = Task.Run(async () =>
            {
                while (!proc.StandardOutput.EndOfStream)
                {
                    string? line = await proc.StandardOutput.ReadLineAsync();
                    if (string.IsNullOrWhiteSpace(line)) continue;

                    if (line.Contains("[download]", StringComparison.OrdinalIgnoreCase))
                    {
                        var match = pctRegex.Match(line);
                        if (match.Success && double.TryParse(match.Groups[1].Value, System.Globalization.CultureInfo.InvariantCulture, out double pct))
                        {
                            reportProgress(line.Replace("[download]", "").Trim(), (int)Math.Clamp(pct, 0, 100));
                        }
                    }
                    else if (line.Contains("[Merger]", StringComparison.OrdinalIgnoreCase) ||
                             line.Contains("[ExtractAudio]", StringComparison.OrdinalIgnoreCase))
                    {
                        reportProgress("Converting / merging with FFmpeg...", 96);
                    }
                }
            }, ct);

            var stderrTask = Task.Run(async () =>
            {
                while (!proc.StandardError.EndOfStream)
                {
                    string? line = await proc.StandardError.ReadLineAsync();
                    if (!string.IsNullOrWhiteSpace(line))
                    {
                        lastError = line;
                    }
                }
            }, ct);

            await Task.WhenAll(stdoutTask, stderrTask, proc.WaitForExitAsync(ct));

            if (ct.IsCancellationRequested)
            {
                throw new OperationCanceledException();
            }

            if (proc.ExitCode != 0)
            {
                throw new Exception(string.IsNullOrWhiteSpace(lastError)
                    ? $"yt-dlp exited with code {proc.ExitCode}."
                    : lastError);
            }

            reportProgress("Download complete! Saved to Downloads\\CleanTube", 100);
        }
    }
}
