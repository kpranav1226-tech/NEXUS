namespace NovaPad.Protocol;

/// <summary>
/// Protocol constants shared across the NOVAPAD system.
/// </summary>
public static class ProtocolConstants
{
    public const byte Magic = 0x4E; // 'N' for NovaPad
    public const byte Version = 0x01;

    // Port assignments
    public const int TcpControlPort = 19750;
    public const int UdpInputPort = 19751;
    public const int UdpDiscoveryPort = 19752;

    // Timing
    public const int HeartbeatIntervalMs = 500;
    public const int HeartbeatTimeoutMs = 1500; // 3 missed = disconnect
    public const int MaxDeviceNameLength = 64;

    // Input packet size
    public const int InputStatePacketSize = 48;

    // Header size
    public const int HeaderSize = 4;

    // Session token size
    public const int SessionTokenSize = 32;

    // Challenge nonce size
    public const int ChallengeNonceSize = 16;

    // Device ID size (UUID)
    public const int DeviceIdSize = 16;

    // PIN length
    public const int PinLength = 6;

    // HMAC size
    public const int HmacSize = 32;
}

/// <summary>
/// Packet type identifiers matching the protocol spec.
/// </summary>
public enum PacketType : byte
{
    DiscoveryPing = 0x01,
    DiscoveryPong = 0x02,
    PairRequest = 0x10,
    PairChallenge = 0x11,
    PairResponse = 0x12,
    PairAck = 0x13,
    PairReject = 0x14,
    SessionStart = 0x20,
    SessionAck = 0x21,
    SessionEnd = 0x22,
    Heartbeat = 0x30,
    HeartbeatAck = 0x31,
    ConfigSync = 0x40,
    ConfigAck = 0x41,
    InputState = 0x50,
    InputAck = 0x51,
    ModeChange = 0x60,
    ModeAck = 0x61,
}

/// <summary>
/// Header flags.
/// </summary>
[Flags]
public enum PacketFlags : byte
{
    None = 0x00,
    RequiresAck = 0x01,
    Encrypted = 0x02,
    Compressed = 0x04,
}

/// <summary>
/// Controller mode.
/// </summary>
public enum ControllerMode : byte
{
    Gamepad = 0,
    Racing = 1,
    KeyboardMouse = 2,
    Custom = 3,
}

/// <summary>
/// Session end reason.
/// </summary>
public enum SessionEndReason : byte
{
    User = 0,
    Timeout = 1,
    Error = 2,
}

/// <summary>
/// Pairing rejection reason.
/// </summary>
public enum PairRejectReason : byte
{
    WrongPin = 0,
    AlreadyPaired = 1,
    RejectedByUser = 2,
}

/// <summary>
/// Connection state machine states.
/// </summary>
public enum ConnectionState
{
    Disconnected,
    Discovering,
    Pairing,
    Paired,
    SessionActive,
}
