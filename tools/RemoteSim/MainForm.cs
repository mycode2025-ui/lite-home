using System;
using System.Drawing;
using System.IO;
using System.Windows.Forms;

namespace RemoteSim;

/// <summary>
/// A small on-screen remote control that drives an Android device/emulator over adb.
/// Useful for exercising LiteHome's remote-control key handling (D-pad, digit keys,
/// back/menu/home) without a physical remote, plus a live screen mirror for feedback.
/// </summary>
public sealed class MainForm : Form
{
    private readonly AdbController adb = new();
    private readonly System.Windows.Forms.Timer autoRefreshTimer = new() { Interval = 1000 };
    private bool screenCaptureInFlight;

    private TextBox txtAdbPath = null!;
    private ComboBox cmbDevices = null!;
    private PictureBox picScreen = null!;
    private CheckBox chkAutoRefresh = null!;
    private Label lblScreenInfo = null!;
    private Label lblStatus = null!;

    public MainForm()
    {
        Text = "LiteHome 遥控器模拟器 (adb)";
        AutoScaleMode = AutoScaleMode.Dpi;
        ClientSize = new Size(1080, 680);
        FormBorderStyle = FormBorderStyle.FixedSingle;
        MaximizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;

        BuildConnectionBar();
        BuildRemoteGroup();
        BuildMirrorGroup();
        BuildStatusBar();

        autoRefreshTimer.Tick += async (_, _) => await RefreshScreenAsync();
        Load += async (_, _) => await ReloadDevicesAsync();
    }

    private void BuildConnectionBar()
    {
        var lblAdb = new Label { Text = "ADB:", Location = new Point(10, 16), AutoSize = true };
        txtAdbPath = new TextBox { Text = adb.AdbPath, Location = new Point(50, 12), Width = 430 };
        txtAdbPath.TextChanged += (_, _) => adb.AdbPath = txtAdbPath.Text.Trim();

        var btnBrowse = new Button { Text = "...", Location = new Point(485, 11), Width = 32 };
        btnBrowse.Click += (_, _) =>
        {
            using var dialog = new OpenFileDialog
            {
                Filter = "adb.exe|adb.exe|所有文件|*.*",
                FileName = "adb.exe",
            };
            if (dialog.ShowDialog(this) == DialogResult.OK) txtAdbPath.Text = dialog.FileName;
        };

        var lblDevice = new Label { Text = "设备:", Location = new Point(528, 16), AutoSize = true };
        cmbDevices = new ComboBox
        {
            Location = new Point(568, 12),
            Width = 220,
            DropDownStyle = ComboBoxStyle.DropDownList,
        };
        cmbDevices.SelectedIndexChanged += (_, _) =>
            adb.DeviceSerial = cmbDevices.SelectedItem as string;

        var btnRefreshDevices = new Button
        {
            Text = "刷新设备",
            Location = new Point(798, 11),
            Width = 90,
        };
        btnRefreshDevices.Click += async (_, _) => await ReloadDevicesAsync();

        Controls.AddRange(new Control[]
        {
            lblAdb, txtAdbPath, btnBrowse, lblDevice, cmbDevices, btnRefreshDevices,
        });
    }

    private void BuildRemoteGroup()
    {
        var group = new GroupBox
        {
            Text = "遥控器",
            Location = new Point(10, 50),
            Size = new Size(380, 590),
        };

        Button MakeKeyButton(string text, int x, int y, int w, int h, int keyCode, bool longPress = false)
        {
            var button = new Button { Text = text, Location = new Point(x, y), Size = new Size(w, h) };
            button.Click += async (_, _) => await SendKeyAsync(keyCode, longPress);
            group.Controls.Add(button);
            return button;
        }

        // D-pad cross.
        MakeKeyButton("▲\n上", 150, 30, 80, 45, 19);
        MakeKeyButton("◀ 左", 60, 80, 80, 45, 21);
        MakeKeyButton("OK\n确认", 150, 80, 80, 45, 23);
        MakeKeyButton("右 ▶", 240, 80, 80, 45, 22);
        MakeKeyButton("▼\n下", 150, 130, 80, 45, 20);

        // Common TV remote buttons.
        MakeKeyButton("返回", 30, 195, 100, 40, 4);
        MakeKeyButton("主页", 140, 195, 100, 40, 3);
        MakeKeyButton("菜单", 250, 195, 100, 40, 82);
        MakeKeyButton("长按 OK（打开操作菜单）", 30, 245, 320, 40, 23, longPress: true);

        // Numeric keypad, matching a physical remote's 0-9 layout.
        int[,] grid = { { 1, 2, 3 }, { 4, 5, 6 }, { 7, 8, 9 } };
        for (int row = 0; row < 3; row++)
        {
            for (int col = 0; col < 3; col++)
            {
                int digit = grid[row, col];
                MakeKeyButton(digit.ToString(), 30 + col * 110, 300 + row * 55, 100, 45, 7 + digit);
            }
        }
        MakeKeyButton("0", 140, 465, 100, 45, 7);

        Controls.Add(group);
    }

    private void BuildMirrorGroup()
    {
        var group = new GroupBox
        {
            Text = "屏幕镜像",
            Location = new Point(400, 50),
            Size = new Size(670, 590),
        };

        picScreen = new PictureBox
        {
            Location = new Point(10, 25),
            Size = new Size(648, 364),
            BorderStyle = BorderStyle.FixedSingle,
            SizeMode = PictureBoxSizeMode.Zoom,
            BackColor = Color.Black,
        };
        // Tapping the mirror sends a real tap to the device at the equivalent coordinates.
        picScreen.MouseClick += async (_, e) => await TapMirrorAsync(e.Location);

        var btnRefreshScreen = new Button
        {
            Text = "刷新画面",
            Location = new Point(10, 400),
            Width = 120,
        };
        btnRefreshScreen.Click += async (_, _) => await RefreshScreenAsync();

        chkAutoRefresh = new CheckBox
        {
            Text = "自动刷新（1 秒）",
            Location = new Point(140, 405),
            AutoSize = true,
        };
        chkAutoRefresh.CheckedChanged += (_, _) => autoRefreshTimer.Enabled = chkAutoRefresh.Checked;

        lblScreenInfo = new Label
        {
            Location = new Point(10, 440),
            Size = new Size(640, 20),
            ForeColor = Color.DimGray,
        };

        group.Controls.AddRange(new Control[] { picScreen, btnRefreshScreen, chkAutoRefresh, lblScreenInfo });
        Controls.Add(group);
    }

    private void BuildStatusBar()
    {
        lblStatus = new Label
        {
            Text = "就绪",
            Dock = DockStyle.Bottom,
            Height = 26,
            TextAlign = ContentAlignment.MiddleLeft,
            Padding = new Padding(8, 0, 0, 0),
            BorderStyle = BorderStyle.FixedSingle,
        };
        Controls.Add(lblStatus);
    }

    private async System.Threading.Tasks.Task ReloadDevicesAsync()
    {
        try
        {
            lblStatus.Text = "正在查询设备...";
            var devices = await adb.ListDevicesAsync();
            cmbDevices.Items.Clear();
            foreach (string device in devices) cmbDevices.Items.Add(device);
            if (cmbDevices.Items.Count > 0)
            {
                int preferred = devices.FindIndex(d => d.StartsWith("emulator"));
                cmbDevices.SelectedIndex = preferred >= 0 ? preferred : 0;
                lblStatus.Text = $"找到 {devices.Count} 台设备";
            }
            else
            {
                lblStatus.Text = "未找到任何设备，请检查 adb 路径或设备连接";
            }
        }
        catch (Exception ex)
        {
            lblStatus.Text = $"查询设备失败：{ex.Message}";
        }
    }

    private async System.Threading.Tasks.Task SendKeyAsync(int keyCode, bool longPress)
    {
        try
        {
            lblStatus.Text = longPress ? $"发送长按按键 {keyCode} ..." : $"发送按键 {keyCode} ...";
            string result = await adb.SendKeyEventAsync(keyCode, longPress);
            lblStatus.Text = result == "OK" ? $"已发送按键 {keyCode}" : $"按键 {keyCode} 失败：{result}";
        }
        catch (Exception ex)
        {
            lblStatus.Text = $"发送按键失败：{ex.Message}";
        }
    }

    private async System.Threading.Tasks.Task TapMirrorAsync(Point clickLocation)
    {
        if (picScreen.Image == null) return;
        // Map the click from the (possibly letterboxed) PictureBox back to device pixel coordinates.
        Size imageSize = picScreen.Image.Size;
        Size boxSize = picScreen.ClientSize;
        float scale = Math.Min((float)boxSize.Width / imageSize.Width, (float)boxSize.Height / imageSize.Height);
        float drawnWidth = imageSize.Width * scale;
        float drawnHeight = imageSize.Height * scale;
        float offsetX = (boxSize.Width - drawnWidth) / 2f;
        float offsetY = (boxSize.Height - drawnHeight) / 2f;
        float localX = clickLocation.X - offsetX;
        float localY = clickLocation.Y - offsetY;
        if (localX < 0 || localY < 0 || localX > drawnWidth || localY > drawnHeight) return;
        int deviceX = (int)(localX / scale);
        int deviceY = (int)(localY / scale);
        try
        {
            lblStatus.Text = $"点击设备坐标 ({deviceX}, {deviceY}) ...";
            string result = await adb.TapAsync(deviceX, deviceY);
            lblStatus.Text = result == "OK" ? $"已点击 ({deviceX}, {deviceY})" : $"点击失败：{result}";
        }
        catch (Exception ex)
        {
            lblStatus.Text = $"点击失败：{ex.Message}";
        }
    }

    private async System.Threading.Tasks.Task RefreshScreenAsync()
    {
        if (screenCaptureInFlight) return;
        screenCaptureInFlight = true;
        try
        {
            byte[]? png = await adb.CaptureScreenAsync();
            if (png == null || png.Length == 0)
            {
                lblScreenInfo.Text = "截图失败：未收到数据";
                return;
            }
            using var memory = new MemoryStream(png);
            var bitmap = new Bitmap(memory);
            Image? previous = picScreen.Image;
            picScreen.Image = bitmap;
            previous?.Dispose();
            lblScreenInfo.Text = $"最近刷新：{DateTime.Now:HH:mm:ss}，大小 {png.Length / 1024} KB";
        }
        catch (Exception ex)
        {
            lblScreenInfo.Text = $"截图失败：{ex.Message}";
        }
        finally
        {
            screenCaptureInFlight = false;
        }
    }
}
