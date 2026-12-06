using NovaPad.Protocol;

namespace NovaPad.Network;

/// <summary>
/// Manages heartbeat sending and timeout detection.
/// Sends heartbeats every 500ms and detects disconnection after 3 missed (1500ms).
/// </summary>
public sealed class HeartbeatManager : IDisposable
{
    private readonly Func<byte[], Task> _sendCallback;
    private CancellationTokenSource? _cts;
    private Task? _heartbeatTask;
    private long _lastReceivedTimestamp;
    private uint _sequence;

    public event Action? HeartbeatTimeout;
    public event Action<long>? LatencyMeasured; // latency in ms

    public bool IsRunning { get; private set; }
    public long LastLatencyMs { get; private set; }

    public HeartbeatManager(Func<byte[], Task> sendCallback)
    {
        _sendCallback = sendCallback;
    }

    public void Start()
    {
        if (IsRunning) return;

        _cts = new CancellationTokenSource();
        _lastReceivedTimestamp = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
        _sequence = 0;
        IsRunning = true;

        _heartbeatTask = HeartbeatLoopAsync(_cts.Token);
    }

    public void Stop()
    {
        IsRunning = false;
        _cts?.Cancel();
    }

    /// <summary>
    /// Called when a heartbeat (or heartbeat ACK) is received from the peer.
    /// </summary>
    public void OnHeartbeatReceived(long peerTimestamp)
    {
        long now = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
        _lastReceivedTimestamp = now;

        // Approximate latency
        LastLatencyMs = Math.Abs(now - peerTimestamp);
        LatencyMeasured?.Invoke(LastLatencyMs);
    }

    private async Task HeartbeatLoopAsync(CancellationToken ct)
    {
        while (!ct.IsCancellationRequested)
        {
            try
            {
                await Task.Delay(ProtocolConstants.HeartbeatIntervalMs, ct);

                long now = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();

                // Check for timeout (3 missed heartbeats = 1500ms)
                if (now - _lastReceivedTimestamp > ProtocolConstants.HeartbeatTimeoutMs)
                {
                    HeartbeatTimeout?.Invoke();
                    Stop();
                    return;
                }

                // Send heartbeat
                var heartbeat = new Protocol.Packets.HeartbeatPacket(PacketType.Heartbeat)
                {
                    Timestamp = now,
                    Sequence = ++_sequence,
                };

                byte[] data = heartbeat.Serialize();
                await PacketParser.WriteFramedPacketAsync(
                    new MemoryStream(), data, ct); // Will be replaced with actual TCP send

                await _sendCallback(data);
            }
            catch (OperationCanceledException) { break; }
            catch { /* Log and continue */ }
        }
    }

    public void Dispose()
    {
        Stop();
        _cts?.Dispose();
    }
}
