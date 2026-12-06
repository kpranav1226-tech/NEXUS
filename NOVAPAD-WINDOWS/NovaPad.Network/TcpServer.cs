using System.Net;
using System.Net.Sockets;
using NovaPad.Configuration;
using NovaPad.Protocol;
using NovaPad.Protocol.Packets;

namespace NovaPad.Network;

/// <summary>
/// TCP server that accepts incoming connections and dispatches them through the protocol flow.
/// Handles pairing, session management, heartbeat, and mode changes.
/// </summary>
public sealed class TcpServer : IDisposable
{
    private TcpListener? _listener;
    private CancellationTokenSource? _cts;
    private Task? _acceptTask;
    private readonly int _port;

    private readonly PairingService _pairingService;
    private readonly SessionManager _sessionManager;
    private readonly SettingsManager _settingsManager;

    private readonly Dictionary<string, ClientConnection> _clients = new();
    private readonly object _lock = new();

    public event Action<string>? ClientConnected;
    public event Action<string>? ClientDisconnected;
    public event Action? ServerStarted;
    public event Action? ServerStopped;

    public bool IsRunning { get; private set; }

    public TcpServer(
        PairingService pairingService,
        SessionManager sessionManager,
        SettingsManager settingsManager,
        int port = ProtocolConstants.TcpControlPort)
    {
        _pairingService = pairingService;
        _sessionManager = sessionManager;
        _settingsManager = settingsManager;
        _port = port;
    }

    public void Start()
    {
        if (IsRunning) return;

        _cts = new CancellationTokenSource();
        _listener = new TcpListener(IPAddress.Any, _port);
        _listener.Start();
        IsRunning = true;

        ServerStarted?.Invoke();
        _acceptTask = AcceptLoopAsync(_cts.Token);
    }

    public void Stop()
    {
        IsRunning = false;
        _cts?.Cancel();
        _listener?.Stop();

        // Disconnect all clients
        List<ClientConnection> clients;
        lock (_lock)
        {
            clients = [.. _clients.Values];
            _clients.Clear();
        }

        foreach (var client in clients)
        {
            client.Dispose();
        }

        ServerStopped?.Invoke();
    }

    /// <summary>
    /// Send a framed packet to a specific client by endpoint key.
    /// </summary>
    public async Task SendToClientAsync(string endpointKey, byte[] data)
    {
        ClientConnection? client;
        lock (_lock)
        {
            _clients.TryGetValue(endpointKey, out client);
        }

        if (client != null)
        {
            await client.SendAsync(data);
        }
    }

    private async Task AcceptLoopAsync(CancellationToken ct)
    {
        while (!ct.IsCancellationRequested)
        {
            try
            {
                var tcpClient = await _listener!.AcceptTcpClientAsync(ct);
                var endPoint = (IPEndPoint)tcpClient.Client.RemoteEndPoint!;
                string key = endPoint.ToString();

                var connection = new ClientConnection(tcpClient, endPoint, this);
                lock (_lock)
                {
                    _clients[key] = connection;
                }

                ClientConnected?.Invoke(key);
                _ = HandleClientAsync(connection, ct);
            }
            catch (OperationCanceledException) { break; }
            catch (ObjectDisposedException) { break; }
            catch { /* Log and continue */ }
        }
    }

    private async Task HandleClientAsync(ClientConnection connection, CancellationToken ct)
    {
        HeartbeatManager? heartbeat = null;
        try
        {
            var stream = connection.TcpClient.GetStream();

            while (!ct.IsCancellationRequested && connection.TcpClient.Connected)
            {
                byte[]? packetData = await PacketParser.ReadFramedPacketAsync(stream, ct);
                if (packetData == null) break;

                var packet = PacketParser.ParseTcp(packetData);
                if (packet == null) continue;

                byte[]? response = null;

                switch (packet)
                {
                    case PairRequestPacket pairRequest:
                        var challenge = _pairingService.HandlePairRequest(pairRequest);
                        response = challenge.Serialize();
                        break;

                    case PairResponsePacket pairResponse:
                        var pairResult = _pairingService.HandlePairResponse(pairResponse);
                        response = pairResult.Serialize();

                        if (pairResult is PairAckPacket ack)
                        {
                            connection.SessionToken = ack.SessionToken;
                        }
                        break;

                    case SessionStartPacket sessionStart:
                        byte[]? expectedToken = connection.SessionToken;
                        if (expectedToken == null)
                        {
                            // Try to find token from paired devices
                            // For now, accept if any token matches
                            break;
                        }

                        var sessionAck = _sessionManager.HandleSessionStart(sessionStart, connection.RemoteEndPoint, expectedToken);
                        if (sessionAck != null)
                        {
                            response = sessionAck.Serialize();

                            // Start heartbeat for this connection
                            heartbeat = new HeartbeatManager(async data =>
                            {
                                await PacketParser.WriteFramedPacketAsync(stream, data, ct);
                            });

                            heartbeat.HeartbeatTimeout += () =>
                            {
                                _sessionManager.TerminateSession(connection.RemoteEndPoint, SessionEndReason.Timeout);
                                connection.Dispose();
                            };

                            heartbeat.LatencyMeasured += latency =>
                            {
                                connection.LastLatencyMs = latency;
                            };

                            heartbeat.Start();
                        }
                        break;

                    case SessionEndPacket sessionEnd:
                        _sessionManager.HandleSessionEnd(sessionEnd, connection.RemoteEndPoint);
                        heartbeat?.Stop();
                        break;

                    case HeartbeatPacket hb when hb.Header.Type == PacketType.Heartbeat:
                        heartbeat?.OnHeartbeatReceived(hb.Timestamp);
                        // Send heartbeat ACK
                        var hbAck = new HeartbeatPacket(PacketType.HeartbeatAck)
                        {
                            Timestamp = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds(),
                            Sequence = hb.Sequence,
                        };
                        response = hbAck.Serialize();
                        break;

                    case HeartbeatPacket hbAck when hbAck.Header.Type == PacketType.HeartbeatAck:
                        heartbeat?.OnHeartbeatReceived(hbAck.Timestamp);
                        break;

                    case ModeChangePacket modeChange:
                        var modeAck = _sessionManager.HandleModeChange(modeChange, connection.RemoteEndPoint);
                        if (modeAck != null)
                        {
                            response = modeAck.Serialize();
                        }
                        break;
                }

                if (response != null)
                {
                    await PacketParser.WriteFramedPacketAsync(stream, response, ct);
                }
            }
        }
        catch (OperationCanceledException) { }
        catch (ObjectDisposedException) { }
        catch { /* Connection error */ }
        finally
        {
            heartbeat?.Dispose();
            string key = connection.RemoteEndPoint.ToString();
            lock (_lock)
            {
                _clients.Remove(key);
            }
            connection.Dispose();
            ClientDisconnected?.Invoke(key);
        }
    }

    public void Dispose()
    {
        Stop();
        _cts?.Dispose();
    }
}

/// <summary>
/// Represents a connected TCP client.
/// </summary>
internal sealed class ClientConnection : IDisposable
{
    public TcpClient TcpClient { get; }
    public IPEndPoint RemoteEndPoint { get; }
    public TcpServer Server { get; }
    public byte[]? SessionToken { get; set; }
    public long LastLatencyMs { get; set; }

    private readonly SemaphoreSlim _sendLock = new(1, 1);

    public ClientConnection(TcpClient tcpClient, IPEndPoint remoteEndPoint, TcpServer server)
    {
        TcpClient = tcpClient;
        RemoteEndPoint = remoteEndPoint;
        Server = server;
    }

    public async Task SendAsync(byte[] data)
    {
        await _sendLock.WaitAsync();
        try
        {
            var stream = TcpClient.GetStream();
            await PacketParser.WriteFramedPacketAsync(stream, data);
        }
        finally
        {
            _sendLock.Release();
        }
    }

    public void Dispose()
    {
        _sendLock.Dispose();
        TcpClient.Close();
        TcpClient.Dispose();
    }
}
