using NovaPad.Protocol.Packets;

namespace NovaPad.Protocol;

/// <summary>
/// Factory for parsing incoming packet bytes into typed packet objects.
/// </summary>
public static class PacketParser
{
    /// <summary>
    /// Parse a TCP packet from a BinaryReader (stream-based).
    /// The reader should be positioned at the start of the packet.
    /// </summary>
    public static NovaPadPacket? ParseTcp(byte[] data)
    {
        if (data.Length < ProtocolConstants.HeaderSize)
            return null;

        using var ms = new MemoryStream(data);
        using var reader = new BinaryReader(ms);

        // Peek at the header to determine packet type
        var header = PacketHeader.ReadFrom(data.AsSpan()[..4]);
        if (!header.IsValid)
            return null;

        // Reset stream position
        ms.Position = 0;

        return header.Type switch
        {
            PacketType.DiscoveryPing => DiscoveryPingPacket.Deserialize(reader),
            PacketType.DiscoveryPong => DiscoveryPongPacket.Deserialize(reader),
            PacketType.PairRequest => PairRequestPacket.Deserialize(reader),
            PacketType.PairChallenge => PairChallengePacket.Deserialize(reader),
            PacketType.PairResponse => PairResponsePacket.Deserialize(reader),
            PacketType.PairAck => PairAckPacket.Deserialize(reader),
            PacketType.PairReject => PairRejectPacket.Deserialize(reader),
            PacketType.SessionStart => SessionStartPacket.Deserialize(reader),
            PacketType.SessionAck => SessionAckPacket.Deserialize(reader),
            PacketType.SessionEnd => SessionEndPacket.Deserialize(reader),
            PacketType.Heartbeat => HeartbeatPacket.Deserialize(reader, PacketType.Heartbeat),
            PacketType.HeartbeatAck => HeartbeatPacket.Deserialize(reader, PacketType.HeartbeatAck),
            PacketType.ModeChange => ModeChangePacket.Deserialize(reader),
            PacketType.ModeAck => ModeAckPacket.Deserialize(reader),
            PacketType.InputAck => InputAckPacket.Deserialize(reader),
            _ => null,
        };
    }

    /// <summary>
    /// Parse a UDP input state packet from raw bytes (high-performance path).
    /// </summary>
    public static InputStatePacket? ParseInputState(ReadOnlySpan<byte> data)
    {
        return InputStatePacket.Deserialize(data);
    }

    /// <summary>
    /// Try to read a length-prefixed TCP packet from a network stream.
    /// We use 2-byte little-endian length prefix for TCP framing.
    /// </summary>
    public static async Task<byte[]?> ReadFramedPacketAsync(Stream stream, CancellationToken ct = default)
    {
        // Read 2-byte length prefix
        byte[] lengthBuf = new byte[2];
        int read = await ReadExactAsync(stream, lengthBuf, 0, 2, ct);
        if (read < 2) return null;

        ushort length = BitConverter.ToUInt16(lengthBuf, 0);
        if (length == 0 || length > 4096) return null;

        byte[] payload = new byte[length];
        read = await ReadExactAsync(stream, payload, 0, length, ct);
        if (read < length) return null;

        return payload;
    }

    /// <summary>
    /// Write a framed TCP packet with 2-byte length prefix.
    /// </summary>
    public static async Task WriteFramedPacketAsync(Stream stream, byte[] data, CancellationToken ct = default)
    {
        byte[] lengthBuf = BitConverter.GetBytes((ushort)data.Length);
        await stream.WriteAsync(lengthBuf, ct);
        await stream.WriteAsync(data, ct);
        await stream.FlushAsync(ct);
    }

    private static async Task<int> ReadExactAsync(Stream stream, byte[] buffer, int offset, int count, CancellationToken ct)
    {
        int totalRead = 0;
        while (totalRead < count)
        {
            int n = await stream.ReadAsync(buffer.AsMemory(offset + totalRead, count - totalRead), ct);
            if (n == 0) break; // connection closed
            totalRead += n;
        }
        return totalRead;
    }
}
