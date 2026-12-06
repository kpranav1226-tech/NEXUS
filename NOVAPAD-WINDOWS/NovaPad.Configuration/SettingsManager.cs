using System.Text.Json;
using System.Text.Json.Serialization;

namespace NovaPad.Configuration;

/// <summary>
/// Represents a paired device stored in configuration.
/// </summary>
public sealed class PairedDevice
{
    [JsonPropertyName("deviceId")]
    public string DeviceId { get; set; } = string.Empty;

    [JsonPropertyName("deviceName")]
    public string DeviceName { get; set; } = string.Empty;

    [JsonPropertyName("sessionToken")]
    public string SessionToken { get; set; } = string.Empty; // Base64

    [JsonPropertyName("tokenExpiry")]
    public long TokenExpiry { get; set; }

    [JsonPropertyName("lastConnected")]
    public DateTimeOffset LastConnected { get; set; }

    [JsonPropertyName("pairedAt")]
    public DateTimeOffset PairedAt { get; set; }
}

/// <summary>
/// Application settings persisted to JSON.
/// </summary>
public sealed class AppSettings
{
    [JsonPropertyName("autoStart")]
    public bool AutoStart { get; set; } = false;

    [JsonPropertyName("minimizeToTray")]
    public bool MinimizeToTray { get; set; } = true;

    [JsonPropertyName("startMinimized")]
    public bool StartMinimized { get; set; } = false;

    [JsonPropertyName("tcpPort")]
    public int TcpPort { get; set; } = 19750;

    [JsonPropertyName("udpInputPort")]
    public int UdpInputPort { get; set; } = 19751;

    [JsonPropertyName("udpDiscoveryPort")]
    public int UdpDiscoveryPort { get; set; } = 19752;

    [JsonPropertyName("maxInputRate")]
    public byte MaxInputRate { get; set; } = 12; // 120 Hz

    [JsonPropertyName("pcName")]
    public string PcName { get; set; } = Environment.MachineName;

    [JsonPropertyName("pairedDevices")]
    public List<PairedDevice> PairedDevices { get; set; } = [];
}

/// <summary>
/// Manages reading/writing NovaPad settings from %APPDATA%\NovaPad\.
/// </summary>
public sealed class SettingsManager
{
    private static readonly string SettingsDir =
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "NovaPad");

    private static readonly string SettingsFile =
        Path.Combine(SettingsDir, "settings.json");

    private static readonly JsonSerializerOptions JsonOptions = new()
    {
        WriteIndented = true,
        PropertyNamingPolicy = JsonNamingPolicy.CamelCase,
    };

    private AppSettings _settings = new();
    private readonly object _lock = new();

    public AppSettings Settings
    {
        get { lock (_lock) return _settings; }
    }

    public async Task LoadAsync()
    {
        try
        {
            if (File.Exists(SettingsFile))
            {
                string json = await File.ReadAllTextAsync(SettingsFile);
                var loaded = JsonSerializer.Deserialize<AppSettings>(json, JsonOptions);
                if (loaded != null)
                {
                    lock (_lock) _settings = loaded;
                }
            }
        }
        catch
        {
            // Use defaults on any error
            lock (_lock) _settings = new AppSettings();
        }
    }

    public async Task SaveAsync()
    {
        try
        {
            Directory.CreateDirectory(SettingsDir);
            string json;
            lock (_lock)
            {
                json = JsonSerializer.Serialize(_settings, JsonOptions);
            }
            await File.WriteAllTextAsync(SettingsFile, json);
        }
        catch
        {
            // Silently fail — settings are non-critical
        }
    }

    public void AddPairedDevice(PairedDevice device)
    {
        lock (_lock)
        {
            // Remove existing entry with same ID
            _settings.PairedDevices.RemoveAll(d => d.DeviceId == device.DeviceId);
            _settings.PairedDevices.Add(device);
        }
    }

    public PairedDevice? FindDevice(string deviceId)
    {
        lock (_lock)
        {
            return _settings.PairedDevices.FirstOrDefault(d => d.DeviceId == deviceId);
        }
    }

    public byte[]? GetSessionToken(string deviceId)
    {
        var device = FindDevice(deviceId);
        if (device == null || string.IsNullOrEmpty(device.SessionToken))
            return null;

        try { return Convert.FromBase64String(device.SessionToken); }
        catch { return null; }
    }
}
