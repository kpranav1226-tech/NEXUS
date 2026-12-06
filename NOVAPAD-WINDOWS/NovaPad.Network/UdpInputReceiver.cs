using System.Net;
using System.Net.Sockets;
using NovaPad.Protocol;
using NovaPad.Protocol.Packets;

namespace NovaPad.Network;

/// <summary>
/// Receives INPUT_STATE packets on UDP 19751 and dispatches parsed input.
/// </summary>
public sealed class UdpInputReceiver : IDisposable
{
    private UdpClient? _udpClient;
    private CancellationTokenSource? _cts;
    private Task? _receiveTask;
    private readonly int _port;
    private uint _lastSequence;
    private long _packetsReceived;
    private long _packetsDropped;

    public event Action<InputStatePacket>? InputReceived;
    public bool IsRunning { get; private set; }
    public long PacketsReceived => _packetsReceived;
    public long PacketsDropped => _packetsDropped;

    /// <summary>
    /// Validation callback. If set, only packets passing this check are dispatched.
    /// </summary>
    public Func<uint, bool>? TokenHashValidator { get; set; }

    public UdpInputReceiver(int port = ProtocolConstants.UdpInputPort)
    {
        _port = port;
    }

    public void Start()
    {
        if (IsRunning) return;

        _cts = new CancellationTokenSource();
        _udpClient = new UdpClient(new IPEndPoint(IPAddress.Any, _port));

        // Increase receive buffer for high-frequency input
        _udpClient.Client.ReceiveBufferSize = 1024 * 64;

        _lastSequence = 0;
        _packetsReceived = 0;
        _packetsDropped = 0;
        IsRunning = true;

        _receiveTask = ReceiveLoopAsync(_cts.Token);
    }

    public void Stop()
    {
        IsRunning = false;
        _cts?.Cancel();
        _udpClient?.Close();
        _udpClient?.Dispose();
        _udpClient = null;
    }

    private async Task ReceiveLoopAsync(CancellationToken ct)
    {
        while (!ct.IsCancellationRequested)
        {
            try
            {
                var result = await _udpClient!.ReceiveAsync(ct);
                byte[] data = result.Buffer;

                if (data.Length < ProtocolConstants.InputStatePacketSize)
                    continue;

                var packet = InputStatePacket.Deserialize(data.AsSpan());
                if (packet == null)
                {
                    Interlocked.Increment(ref _packetsDropped);
                    continue;
                }

                // Validate token hash if validator is set
                if (TokenHashValidator != null && !TokenHashValidator(packet.SessionTokenHash))
                {
                    Interlocked.Increment(ref _packetsDropped);
                    continue;
                }

                // Check sequence ordering (drop old packets)
                if (packet.SequenceNumber <= _lastSequence && _lastSequence - packet.SequenceNumber < uint.MaxValue / 2)
                {
                    Interlocked.Increment(ref _packetsDropped);
                    continue;
                }

                _lastSequence = packet.SequenceNumber;
                Interlocked.Increment(ref _packetsReceived);

                InputReceived?.Invoke(packet);
            }
            catch (OperationCanceledException) { break; }
            catch (ObjectDisposedException) { break; }
            catch
            {
                // Packet parse error or other exception - continue
            }
        }
    }

    public void Dispose()
    {
        Stop();
        _cts?.Dispose();
    }
}
