using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Threading.Tasks;

namespace RemoteSim;

/// <summary>Thin wrapper around the Android <c>adb</c> command-line tool.</summary>
internal sealed class AdbController
{
    public string AdbPath { get; set; } = FindDefaultAdbPath();
    public string? DeviceSerial { get; set; }

    private static string FindDefaultAdbPath()
    {
        string?[] roots =
        {
            Environment.GetEnvironmentVariable("ANDROID_HOME"),
            Environment.GetEnvironmentVariable("ANDROID_SDK_ROOT"),
        };
        foreach (string? root in roots)
        {
            if (string.IsNullOrWhiteSpace(root)) continue;
            string candidate = Path.Combine(root, "platform-tools", "adb.exe");
            if (File.Exists(candidate)) return candidate;
        }
        return "adb";
    }

    private string DevicePrefix() =>
        string.IsNullOrWhiteSpace(DeviceSerial) ? string.Empty : $"-s {DeviceSerial} ";

    private async Task<(int ExitCode, string StdOut, string StdErr)> RunAsync(string arguments)
    {
        var startInfo = new ProcessStartInfo(AdbPath, arguments)
        {
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            UseShellExecute = false,
            CreateNoWindow = true,
        };
        using Process process = Process.Start(startInfo)
            ?? throw new InvalidOperationException("无法启动 adb 进程");
        Task<string> stdOutTask = process.StandardOutput.ReadToEndAsync();
        Task<string> stdErrTask = process.StandardError.ReadToEndAsync();
        await process.WaitForExitAsync();
        return (process.ExitCode, await stdOutTask, await stdErrTask);
    }

    public async Task<string> SendKeyEventAsync(int keyCode, bool longPress = false)
    {
        string longPressFlag = longPress ? "--longpress " : string.Empty;
        var (exitCode, stdOut, stdErr) =
            await RunAsync($"{DevicePrefix()}shell input keyevent {longPressFlag}{keyCode}");
        return exitCode == 0 ? "OK" : (stdErr.Length > 0 ? stdErr : stdOut);
    }

    public async Task<string> TapAsync(int x, int y)
    {
        var (exitCode, stdOut, stdErr) = await RunAsync($"{DevicePrefix()}shell input tap {x} {y}");
        return exitCode == 0 ? "OK" : (stdErr.Length > 0 ? stdErr : stdOut);
    }

    public async Task<List<string>> ListDevicesAsync()
    {
        var (_, stdOut, _) = await RunAsync("devices");
        var devices = new List<string>();
        foreach (string rawLine in stdOut.Split('\n'))
        {
            string line = rawLine.Trim();
            if (line.Length == 0 || line.StartsWith("List of devices")) continue;
            string[] parts = line.Split('\t', StringSplitOptions.RemoveEmptyEntries);
            if (parts.Length >= 2 && parts[1].Trim() == "device") devices.Add(parts[0].Trim());
        }
        return devices;
    }

    /// <summary>Captures a PNG screenshot from the device. Returns null when capture fails.</summary>
    public async Task<byte[]?> CaptureScreenAsync()
    {
        var startInfo = new ProcessStartInfo(AdbPath, $"{DevicePrefix()}exec-out screencap -p")
        {
            RedirectStandardOutput = true,
            UseShellExecute = false,
            CreateNoWindow = true,
        };
        using Process process = Process.Start(startInfo)
            ?? throw new InvalidOperationException("无法启动 adb 进程");
        using var memory = new MemoryStream();
        await process.StandardOutput.BaseStream.CopyToAsync(memory);
        await process.WaitForExitAsync();
        return memory.Length > 0 ? memory.ToArray() : null;
    }
}
