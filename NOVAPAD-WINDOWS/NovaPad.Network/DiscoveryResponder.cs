using System.Net;
using System.Net.Sockets;
using NovaPad.Protocol;
using NovaPad.Protocol.Packets;

namespace NovaPad.Network;

/// <summary>
/// Listens on UDP 19752 for DISCOVERY_PING and responds with DISCOVERY_PONG.
/// </summary>
public sealed class DiscoveryResponder : IDisposable
{
    private UdpClient? _udpClient;
    private CancellationTokenSource? _cts;
    private Task? _listenTask;
    private readonly string _pcName;
    private readonly ushort _tcpPort;
    private readonly int _discoveryPort;

    public event Action<string, IPEndPoint>? DeviceDiscovered;
    public bool IsRunning { get; private set; }
    public Func<bool>? SessionAvailableCheck { get; set; }

    public DiscoveryResponder(string pcName, ushort tcpPort = ProtocolConstants.TcpControlPort, int discoveryPort = ProtocolConstants.UdpDiscoveryPort)
    {
        _pcName = pcName;
        _tcpPort = tcpPort;
        _discoveryPort = discoveryPort;
    }

    public void Start()
    {
        if (IsRunning) return;

        _cts = new CancellationTokenSource();
        _udpClient = new UdpClient(new IPEndPoint(IPAddress.Any, _discoveryPort));
        _udpClient.EnableBroadcast = true;

        IsRunning = true;
        _listenTask = ListenLoopAsync(_cts.Token);
    }

    public void Stop()
    {
        IsRunning = false;
        _cts?.Cancel();
        _udpClient?.Close();
        _udpClient?.Dispose();
        _udpClient = null;
    }

    private async Task ListenLoopAsync(CancellationToken ct)
    {
        while (!ct.IsCancellationRequested)
        {
            try
            {
                var result = await _udpClient!.ReceiveAsync(ct);
                byte[] data = result.Buffer;

                if (data.Length < ProtocolConstants.HeaderSize) continue;

                var header = PacketHeader.ReadFrom(data.AsSpan()[..4]);
                if (!header.IsValid || header.Type != PacketType.DiscoveryPing) continue;

                // Parse the ping
                using var ms = new MemoryStream(data);
                using var reader = new BinaryReader(ms);
                var ping = DiscoveryPingPacket.Deserialize(reader);

                DeviceDiscovered?.Invoke(ping.DeviceName, result.RemoteEndPoint);

                // Send pong
                var pong = new DiscoveryPongPacket
                {
                    PcName = _pcName,
                    TcpPort = _tcpPort,
                    SessionAvailable = SessionAvailableCheck?.Invoke() ?? true,
                };

                byte[] pongData = pong.Serialize();
                await _udpClient.SendAsync(pongData, pongData.Length, result.RemoteEndPoint);
            }
            catch (OperationCanceledException) { break; }
            catch (ObjectDisposedException) { break; }
            catch
            {
                // Log and continue
                await Task.Delay(100, ct);
            }
        }
    }

    public void Dispose()
    {
        Stop();
        _cts?.Dispose();
    }
}
