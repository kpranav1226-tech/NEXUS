using System.Buffers.Binary;
using System.Text;

namespace NovaPad.Protocol.Packets;

/// <summary>
/// Base class for all NOVAPAD packets.
/// </summary>
public abstract class NovaPadPacket
{
    public PacketHeader Header { get; protected set; }

    protected NovaPadPacket(PacketType type, PacketFlags flags = PacketFlags.None)
    {
        Header = new PacketHeader(type, flags);
    }

    protected NovaPadPacket() { }

    public abstract byte[] Serialize();

    protected static void WriteHeader(BinaryWriter writer, PacketType type, PacketFlags flags = PacketFlags.None)
    {
        new PacketHeader(type, flags).WriteTo(writer);
    }

    protected static string ReadLengthPrefixedString(BinaryReader reader, int maxLength = 64)
    {
        byte length = reader.ReadByte();
        if (length > maxLength) length = (byte)maxLength;
        byte[] nameBytes = reader.ReadBytes(length);
        return Encoding.UTF8.GetString(nameBytes);
    }

    protected static void WriteLengthPrefixedString(BinaryWriter writer, string value, int maxLength = 64)
    {
        byte[] bytes = Encoding.UTF8.GetBytes(value);
        int length = Math.Min(bytes.Length, maxLength);
        writer.Write((byte)length);
        writer.Write(bytes, 0, length);
    }
}

// ─── Discovery ───

public sealed class DiscoveryPingPacket : NovaPadPacket
{
    public string DeviceName { get; set; } = string.Empty;
    public byte AndroidApiLevel { get; set; }

    public DiscoveryPingPacket() : base(PacketType.DiscoveryPing) { }

    public override byte[] Serialize()
    {
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        WriteHeader(writer, PacketType.DiscoveryPing);
        WriteLengthPrefixedString(writer, DeviceName);
        writer.Write(AndroidApiLevel);
        return ms.ToArray();
    }

    public static DiscoveryPingPacket Deserialize(BinaryReader reader)
    {
        return new DiscoveryPingPacket
        {
            Header = PacketHeader.ReadFrom(reader),
            DeviceName = ReadLengthPrefixedString(reader),
            AndroidApiLevel = reader.ReadByte(),
        };
    }
}

public sealed class DiscoveryPongPacket : NovaPadPacket
{
    public string PcName { get; set; } = string.Empty;
    public ushort TcpPort { get; set; } = ProtocolConstants.TcpControlPort;
    public bool SessionAvailable { get; set; } = true;

    public DiscoveryPongPacket() : base(PacketType.DiscoveryPong) { }

    public override byte[] Serialize()
    {
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        WriteHeader(writer, PacketType.DiscoveryPong);
        WriteLengthPrefixedString(writer, PcName);
        writer.Write(TcpPort);  // little-endian by default in BinaryWriter
        writer.Write((byte)(SessionAvailable ? 1 : 0));
        return ms.ToArray();
    }

    public static DiscoveryPongPacket Deserialize(BinaryReader reader)
    {
        return new DiscoveryPongPacket
        {
            Header = PacketHeader.ReadFrom(reader),
            PcName = ReadLengthPrefixedString(reader),
            TcpPort = reader.ReadUInt16(),
            SessionAvailable = reader.ReadByte() != 0,
        };
    }
}

// ─── Pairing ───

public sealed class PairRequestPacket : NovaPadPacket
{
    public byte[] DeviceId { get; set; } = new byte[16]; // UUID
    public string DeviceName { get; set; } = string.Empty;
    public byte AppVersionMajor { get; set; }
    public byte AppVersionMinor { get; set; }

    public PairRequestPacket() : base(PacketType.PairRequest) { }

    public override byte[] Serialize()
    {
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        WriteHeader(writer, PacketType.PairRequest);
        writer.Write(DeviceId, 0, 16);
        WriteLengthPrefixedString(writer, DeviceName);
        writer.Write(AppVersionMajor);
        writer.Write(AppVersionMinor);
        return ms.ToArray();
    }

    public static PairRequestPacket Deserialize(BinaryReader reader)
    {
        var pkt = new PairRequestPacket { Header = PacketHeader.ReadFrom(reader) };
        pkt.DeviceId = reader.ReadBytes(16);
        pkt.DeviceName = ReadLengthPrefixedString(reader);
        pkt.AppVersionMajor = reader.ReadByte();
        pkt.AppVersionMinor = reader.ReadByte();
        return pkt;
    }
}

public sealed class PairChallengePacket : NovaPadPacket
{
    public byte[] ChallengeNonce { get; set; } = new byte[16];
    public byte PinDisplayHint { get; set; } // 0 = show on PC, 1 = show on phone
    public string Pin { get; set; } = string.Empty; // 6 ASCII digits (only if hint=0)

    public PairChallengePacket() : base(PacketType.PairChallenge) { }

    public override byte[] Serialize()
    {
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        WriteHeader(writer, PacketType.PairChallenge);
        writer.Write(ChallengeNonce, 0, 16);
        writer.Write(PinDisplayHint);
        if (PinDisplayHint == 0 && Pin.Length >= 6)
        {
            writer.Write(Encoding.ASCII.GetBytes(Pin[..6]));
        }
        return ms.ToArray();
    }

    public static PairChallengePacket Deserialize(BinaryReader reader)
    {
        var pkt = new PairChallengePacket { Header = PacketHeader.ReadFrom(reader) };
        pkt.ChallengeNonce = reader.ReadBytes(16);
        pkt.PinDisplayHint = reader.ReadByte();
        if (pkt.PinDisplayHint == 0)
        {
            pkt.Pin = Encoding.ASCII.GetString(reader.ReadBytes(6));
        }
        return pkt;
    }
}

public sealed class PairResponsePacket : NovaPadPacket
{
    public byte[] ChallengeNonce { get; set; } = new byte[16];
    public string Pin { get; set; } = string.Empty; // 6 ASCII digits
    public byte[] Hmac { get; set; } = new byte[32]; // HMAC-SHA256

    public PairResponsePacket() : base(PacketType.PairResponse) { }

    public override byte[] Serialize()
    {
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        WriteHeader(writer, PacketType.PairResponse);
        writer.Write(ChallengeNonce, 0, 16);
        writer.Write(Encoding.ASCII.GetBytes(Pin.PadRight(6, '0')[..6]));
        writer.Write(Hmac, 0, 32);
        return ms.ToArray();
    }

    public static PairResponsePacket Deserialize(BinaryReader reader)
    {
        var pkt = new PairResponsePacket { Header = PacketHeader.ReadFrom(reader) };
        pkt.ChallengeNonce = reader.ReadBytes(16);
        pkt.Pin = Encoding.ASCII.GetString(reader.ReadBytes(6));
        pkt.Hmac = reader.ReadBytes(32);
        return pkt;
    }
}

public sealed class PairAckPacket : NovaPadPacket
{
    public byte[] SessionToken { get; set; } = new byte[32];
    public long TokenExpiry { get; set; } // Unix timestamp ms

    public PairAckPacket() : base(PacketType.PairAck) { }

    public override byte[] Serialize()
    {
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        WriteHeader(writer, PacketType.PairAck);
        writer.Write(SessionToken, 0, 32);
        writer.Write(TokenExpiry);
        return ms.ToArray();
    }

    public static PairAckPacket Deserialize(BinaryReader reader)
    {
        return new PairAckPacket
        {
            Header = PacketHeader.ReadFrom(reader),
            SessionToken = reader.ReadBytes(32),
            TokenExpiry = reader.ReadInt64(),
        };
    }
}

public sealed class PairRejectPacket : NovaPadPacket
{
    public PairRejectReason Reason { get; set; }

    public PairRejectPacket() : base(PacketType.PairReject) { }

    public override byte[] Serialize()
    {
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        WriteHeader(writer, PacketType.PairReject);
        writer.Write((byte)Reason);
        return ms.ToArray();
    }

    public static PairRejectPacket Deserialize(BinaryReader reader)
    {
        return new PairRejectPacket
        {
            Header = PacketHeader.ReadFrom(reader),
            Reason = (PairRejectReason)reader.ReadByte(),
        };
    }
}

// ─── Session ───

public sealed class SessionStartPacket : NovaPadPacket
{
    public byte[] SessionToken { get; set; } = new byte[32];
    public ControllerMode Mode { get; set; }
    public ushort UdpPortHint { get; set; }

    public SessionStartPacket() : base(PacketType.SessionStart) { }

    public override byte[] Serialize()
    {
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        WriteHeader(writer, PacketType.SessionStart);
        writer.Write(SessionToken, 0, 32);
        writer.Write((byte)Mode);
        writer.Write(UdpPortHint);
        return ms.ToArray();
    }

    public static SessionStartPacket Deserialize(BinaryReader reader)
    {
        return new SessionStartPacket
        {
            Header = PacketHeader.ReadFrom(reader),
            SessionToken = reader.ReadBytes(32),
            Mode = (ControllerMode)reader.ReadByte(),
            UdpPortHint = reader.ReadUInt16(),
        };
    }
}

public sealed class SessionAckPacket : NovaPadPacket
{
    public ushort UdpInputPort { get; set; }
    public long ServerTimestamp { get; set; } // Unix ms
    public byte MaxInputRate { get; set; } // per 10ms, e.g. 12 = 120Hz

    public SessionAckPacket() : base(PacketType.SessionAck) { }

    public override byte[] Serialize()
    {
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        WriteHeader(writer, PacketType.SessionAck);
        writer.Write(UdpInputPort);
        writer.Write(ServerTimestamp);
        writer.Write(MaxInputRate);
        return ms.ToArray();
    }

    public static SessionAckPacket Deserialize(BinaryReader reader)
    {
        return new SessionAckPacket
        {
            Header = PacketHeader.ReadFrom(reader),
            UdpInputPort = reader.ReadUInt16(),
            ServerTimestamp = reader.ReadInt64(),
            MaxInputRate = reader.ReadByte(),
        };
    }
}

public sealed class SessionEndPacket : NovaPadPacket
{
    public SessionEndReason Reason { get; set; }

    public SessionEndPacket() : base(PacketType.SessionEnd) { }

    public override byte[] Serialize()
    {
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        WriteHeader(writer, PacketType.SessionEnd);
        writer.Write((byte)Reason);
        return ms.ToArray();
    }

    public static SessionEndPacket Deserialize(BinaryReader reader)
    {
        return new SessionEndPacket
        {
            Header = PacketHeader.ReadFrom(reader),
            Reason = (SessionEndReason)reader.ReadByte(),
        };
    }
}

// ─── Heartbeat ───

public sealed class HeartbeatPacket : NovaPadPacket
{
    public long Timestamp { get; set; } // Unix ms
    public uint Sequence { get; set; }

    public HeartbeatPacket(PacketType type = PacketType.Heartbeat) : base(type) { }

    public override byte[] Serialize()
    {
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        WriteHeader(writer, Header.Type);
        writer.Write(Timestamp);
        writer.Write(Sequence);
        return ms.ToArray();
    }

    public static HeartbeatPacket Deserialize(BinaryReader reader, PacketType type = PacketType.Heartbeat)
    {
        return new HeartbeatPacket(type)
        {
            Header = PacketHeader.ReadFrom(reader),
            Timestamp = reader.ReadInt64(),
            Sequence = reader.ReadUInt32(),
        };
    }
}

// ─── Input State ───

public sealed class InputStatePacket : NovaPadPacket
{
    public uint SequenceNumber { get; set; }
    public long Timestamp { get; set; } // Unix microseconds
    public uint SessionTokenHash { get; set; } // First 4 bytes of session token
    public ControllerMode Mode { get; set; }
    public byte ButtonsLow { get; set; }
    public byte ButtonsHigh { get; set; }
    public short LeftStickX { get; set; }
    public short LeftStickY { get; set; }
    public short RightStickX { get; set; }
    public short RightStickY { get; set; }
    public byte LeftTrigger { get; set; }
    public byte RightTrigger { get; set; }
    public short GyroX { get; set; }
    public short GyroY { get; set; }
    public short GyroZ { get; set; }
    public short MouseDeltaX { get; set; }
    public short MouseDeltaY { get; set; }
    public byte MouseButtons { get; set; }
    public sbyte ScrollDelta { get; set; }
    public ushort Checksum { get; set; }

    public InputStatePacket() : base(PacketType.InputState) { }

    // Gamepad button helpers
    public bool ButtonA => (ButtonsLow & 0x01) != 0;
    public bool ButtonB => (ButtonsLow & 0x02) != 0;
    public bool ButtonX => (ButtonsLow & 0x04) != 0;
    public bool ButtonY => (ButtonsLow & 0x08) != 0;
    public bool ButtonL1 => (ButtonsLow & 0x10) != 0;
    public bool ButtonR1 => (ButtonsLow & 0x20) != 0;
    public bool ButtonStart => (ButtonsLow & 0x40) != 0;
    public bool ButtonSelect => (ButtonsLow & 0x80) != 0;
    public bool DPadUp => (ButtonsHigh & 0x01) != 0;
    public bool DPadDown => (ButtonsHigh & 0x02) != 0;
    public bool DPadLeft => (ButtonsHigh & 0x04) != 0;
    public bool DPadRight => (ButtonsHigh & 0x08) != 0;
    public bool ButtonL3 => (ButtonsHigh & 0x10) != 0;
    public bool ButtonR3 => (ButtonsHigh & 0x20) != 0;

    // Mouse button helpers
    public bool MouseLeft => (MouseButtons & 0x01) != 0;
    public bool MouseRight => (MouseButtons & 0x02) != 0;
    public bool MouseMiddle => (MouseButtons & 0x04) != 0;

    // Normalized accessors (-1.0 to 1.0)
    public double LeftStickXNormalized => LeftStickX / 32767.0;
    public double LeftStickYNormalized => LeftStickY / 32767.0;
    public double RightStickXNormalized => RightStickX / 32767.0;
    public double RightStickYNormalized => RightStickY / 32767.0;
    public double LeftTriggerNormalized => LeftTrigger / 255.0;
    public double RightTriggerNormalized => RightTrigger / 255.0;

    public override byte[] Serialize()
    {
        byte[] buffer = new byte[ProtocolConstants.InputStatePacketSize];
        var span = buffer.AsSpan();

        // Header
        new PacketHeader(PacketType.InputState).WriteTo(span[..4]);

        // Body
        BinaryPrimitives.WriteUInt32LittleEndian(span[4..], SequenceNumber);
        BinaryPrimitives.WriteInt64LittleEndian(span[8..], Timestamp);
        BinaryPrimitives.WriteUInt32LittleEndian(span[16..], SessionTokenHash);
        span[20] = (byte)Mode;
        span[21] = ButtonsLow;
        span[22] = ButtonsHigh;
        span[23] = 0; // Reserved
        BinaryPrimitives.WriteInt16LittleEndian(span[24..], LeftStickX);
        BinaryPrimitives.WriteInt16LittleEndian(span[26..], LeftStickY);
        BinaryPrimitives.WriteInt16LittleEndian(span[28..], RightStickX);
        BinaryPrimitives.WriteInt16LittleEndian(span[30..], RightStickY);
        span[32] = LeftTrigger;
        span[33] = RightTrigger;
        BinaryPrimitives.WriteInt16LittleEndian(span[34..], GyroX);
        BinaryPrimitives.WriteInt16LittleEndian(span[36..], GyroY);
        BinaryPrimitives.WriteInt16LittleEndian(span[38..], GyroZ);
        BinaryPrimitives.WriteInt16LittleEndian(span[40..], MouseDeltaX);
        BinaryPrimitives.WriteInt16LittleEndian(span[42..], MouseDeltaY);
        span[44] = MouseButtons;
        span[45] = (byte)ScrollDelta;

        // CRC-16 of bytes 0-45
        ushort crc = Crc16.Compute(span[..46]);
        BinaryPrimitives.WriteUInt16LittleEndian(span[46..], crc);

        return buffer;
    }

    public static InputStatePacket? Deserialize(ReadOnlySpan<byte> data)
    {
        if (data.Length < ProtocolConstants.InputStatePacketSize)
            return null;

        // Verify CRC
        ushort expectedCrc = BinaryPrimitives.ReadUInt16LittleEndian(data[46..]);
        ushort actualCrc = Crc16.Compute(data[..46]);
        if (expectedCrc != actualCrc)
            return null;

        var header = PacketHeader.ReadFrom(data[..4]);
        if (!header.IsValid || header.Type != PacketType.InputState)
            return null;

        return new InputStatePacket
        {
            Header = header,
            SequenceNumber = BinaryPrimitives.ReadUInt32LittleEndian(data[4..]),
            Timestamp = BinaryPrimitives.ReadInt64LittleEndian(data[8..]),
            SessionTokenHash = BinaryPrimitives.ReadUInt32LittleEndian(data[16..]),
            Mode = (ControllerMode)data[20],
            ButtonsLow = data[21],
            ButtonsHigh = data[22],
            LeftStickX = BinaryPrimitives.ReadInt16LittleEndian(data[24..]),
            LeftStickY = BinaryPrimitives.ReadInt16LittleEndian(data[26..]),
            RightStickX = BinaryPrimitives.ReadInt16LittleEndian(data[28..]),
            RightStickY = BinaryPrimitives.ReadInt16LittleEndian(data[30..]),
            LeftTrigger = data[32],
            RightTrigger = data[33],
            GyroX = BinaryPrimitives.ReadInt16LittleEndian(data[34..]),
            GyroY = BinaryPrimitives.ReadInt16LittleEndian(data[36..]),
            GyroZ = BinaryPrimitives.ReadInt16LittleEndian(data[38..]),
            MouseDeltaX = BinaryPrimitives.ReadInt16LittleEndian(data[40..]),
            MouseDeltaY = BinaryPrimitives.ReadInt16LittleEndian(data[42..]),
            MouseButtons = data[44],
            ScrollDelta = (sbyte)data[45],
            Checksum = expectedCrc,
        };
    }

    /// <summary>
    /// Returns a zeroed-out input state representing all released inputs.
    /// </summary>
    public static InputStatePacket CreateReleaseAll(ControllerMode mode = ControllerMode.Gamepad)
    {
        return new InputStatePacket { Mode = mode };
    }
}

// ─── Input ACK ───

public sealed class InputAckPacket : NovaPadPacket
{
    public uint LastReceivedSequence { get; set; }
    public long ServerTimestamp { get; set; }

    public InputAckPacket() : base(PacketType.InputAck) { }

    public override byte[] Serialize()
    {
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        WriteHeader(writer, PacketType.InputAck);
        writer.Write(LastReceivedSequence);
        writer.Write(ServerTimestamp);
        return ms.ToArray();
    }

    public static InputAckPacket Deserialize(BinaryReader reader)
    {
        return new InputAckPacket
        {
            Header = PacketHeader.ReadFrom(reader),
            LastReceivedSequence = reader.ReadUInt32(),
            ServerTimestamp = reader.ReadInt64(),
        };
    }
}

// ─── Mode Change ───

public sealed class ModeChangePacket : NovaPadPacket
{
    public ControllerMode NewMode { get; set; }
    public uint ProfileId { get; set; } // 0 = default

    public ModeChangePacket() : base(PacketType.ModeChange) { }

    public override byte[] Serialize()
    {
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        WriteHeader(writer, PacketType.ModeChange);
        writer.Write((byte)NewMode);
        writer.Write(ProfileId);
        return ms.ToArray();
    }

    public static ModeChangePacket Deserialize(BinaryReader reader)
    {
        return new ModeChangePacket
        {
            Header = PacketHeader.ReadFrom(reader),
            NewMode = (ControllerMode)reader.ReadByte(),
            ProfileId = reader.ReadUInt32(),
        };
    }
}

public sealed class ModeAckPacket : NovaPadPacket
{
    public ModeAckPacket() : base(PacketType.ModeAck) { }

    public override byte[] Serialize()
    {
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        WriteHeader(writer, PacketType.ModeAck);
        return ms.ToArray();
    }

    public static ModeAckPacket Deserialize(BinaryReader reader)
    {
        return new ModeAckPacket { Header = PacketHeader.ReadFrom(reader) };
    }
}
