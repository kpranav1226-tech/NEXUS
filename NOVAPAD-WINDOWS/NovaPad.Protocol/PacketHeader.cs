namespace NovaPad.Protocol;

/// <summary>
/// Common 4-byte header for all NOVAPAD packets.
/// </summary>
public readonly struct PacketHeader
{
    public byte Magic { get; init; }
    public byte Version { get; init; }
    public PacketType Type { get; init; }
    public PacketFlags Flags { get; init; }

    public PacketHeader(PacketType type, PacketFlags flags = PacketFlags.None)
    {
        Magic = ProtocolConstants.Magic;
        Version = ProtocolConstants.Version;
        Type = type;
        Flags = flags;
    }

    public void WriteTo(BinaryWriter writer)
    {
        writer.Write(Magic);
        writer.Write(Version);
        writer.Write((byte)Type);
        writer.Write((byte)Flags);
    }

    public void WriteTo(Span<byte> buffer)
    {
        buffer[0] = Magic;
        buffer[1] = Version;
        buffer[2] = (byte)Type;
        buffer[3] = (byte)Flags;
    }

    public static PacketHeader ReadFrom(BinaryReader reader)
    {
        return new PacketHeader
        {
            Magic = reader.ReadByte(),
            Version = reader.ReadByte(),
            Type = (PacketType)reader.ReadByte(),
            Flags = (PacketFlags)reader.ReadByte(),
        };
    }

    public static PacketHeader ReadFrom(ReadOnlySpan<byte> buffer)
    {
        return new PacketHeader
        {
            Magic = buffer[0],
            Version = buffer[1],
            Type = (PacketType)buffer[2],
            Flags = (PacketFlags)buffer[3],
        };
    }

    public bool IsValid => Magic == ProtocolConstants.Magic && Version == ProtocolConstants.Version;
}
