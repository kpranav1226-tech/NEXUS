using System.Net;
using System.Net.Sockets;
using NovaPad.Protocol;
using NovaPad.Protocol.Packets;

namespace NovaPad.Network;

/// <summary>
/// Manages active sessions with connected devices.
/// </summary>
public sealed class SessionManager
{
    private readonly Dictionary<string, SessionInfo> _activeSessions = new();
    private readonly object _lock = new();

    public event Action<SessionInfo>? SessionStarted;
    public event Action<SessionInfo, SessionEndReason>? SessionEnded;
    public event Action<SessionInfo, ControllerMode>? ModeChanged;

    public SessionInfo? ActiveSession
    {
        get
        {
            lock (_lock)
            {
                return _activeSessions.Values.FirstOrDefault();
            }
        }
    }

    public bool HasActiveSession
    {
        get { lock (_lock) return _activeSessions.Count > 0; }
    }

    /// <summary>
    /// Handle SESSION_START. Returns SESSION_ACK if valid.
    /// </summary>
    public SessionAckPacket? HandleSessionStart(SessionStartPacket request, IPEndPoint remoteEndPoint, byte[] expectedToken)
    {
        // Validate session token
        if (!request.SessionToken.AsSpan().SequenceEqual(expectedToken))
            return null;

        var session = new SessionInfo
        {
            DeviceEndPoint = remoteEndPoint,
            SessionToken = request.SessionToken,
            TokenHash = BitConverter.ToUInt32(request.SessionToken, 0),
            Mode = request.Mode,
            StartTime = DateTimeOffset.UtcNow,
            UdpPort = request.UdpPortHint != 0 ? request.UdpPortHint : (ushort)ProtocolConstants.UdpInputPort,
        };

        string key = remoteEndPoint.ToString();
        lock (_lock)
        {
            _activeSessions[key] = session;
        }

        SessionStarted?.Invoke(session);

        return new SessionAckPacket
        {
            UdpInputPort = (ushort)ProtocolConstants.UdpInputPort,
            ServerTimestamp = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds(),
            MaxInputRate = 12, // 120 Hz
        };
    }

    /// <summary>
    /// Handle SESSION_END.
    /// </summary>
    public void HandleSessionEnd(SessionEndPacket packet, IPEndPoint remoteEndPoint)
    {
        string key = remoteEndPoint.ToString();
        SessionInfo? session;
        lock (_lock)
        {
            _activeSessions.Remove(key, out session);
        }

        if (session != null)
        {
            SessionEnded?.Invoke(session, packet.Reason);
        }
    }

    /// <summary>
    /// Handle MODE_CHANGE.
    /// </summary>
    public ModeAckPacket? HandleModeChange(ModeChangePacket packet, IPEndPoint remoteEndPoint)
    {
        string key = remoteEndPoint.ToString();
        lock (_lock)
        {
            if (_activeSessions.TryGetValue(key, out var session))
            {
                session.Mode = packet.NewMode;
                ModeChanged?.Invoke(session, packet.NewMode);
                return new ModeAckPacket();
            }
        }
        return null;
    }

    /// <summary>
    /// Terminate a session (e.g., on heartbeat timeout).
    /// </summary>
    public void TerminateSession(IPEndPoint remoteEndPoint, SessionEndReason reason)
    {
        string key = remoteEndPoint.ToString();
        SessionInfo? session;
        lock (_lock)
        {
            _activeSessions.Remove(key, out session);
        }

        if (session != null)
        {
            SessionEnded?.Invoke(session, reason);
        }
    }

    /// <summary>
    /// Validate that an input packet's token hash matches an active session.
    /// </summary>
    public bool ValidateTokenHash(uint tokenHash)
    {
        lock (_lock)
        {
            return _activeSessions.Values.Any(s => s.TokenHash == tokenHash);
        }
    }

    /// <summary>
    /// Terminate all sessions.
    /// </summary>
    public void TerminateAll(SessionEndReason reason)
    {
        List<SessionInfo> sessions;
        lock (_lock)
        {
            sessions = [.. _activeSessions.Values];
            _activeSessions.Clear();
        }

        foreach (var session in sessions)
        {
            SessionEnded?.Invoke(session, reason);
        }
    }
}

/// <summary>
/// Information about an active session.
/// </summary>
public sealed class SessionInfo
{
    public IPEndPoint DeviceEndPoint { get; init; } = new(IPAddress.None, 0);
    public byte[] SessionToken { get; init; } = [];
    public uint TokenHash { get; init; }
    public ControllerMode Mode { get; set; }
    public DateTimeOffset StartTime { get; init; }
    public ushort UdpPort { get; init; }
}
