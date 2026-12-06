using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using NovaPad.Configuration;
using NovaPad.Protocol;
using NovaPad.Protocol.Packets;

namespace NovaPad.Network;

/// <summary>
/// Manages the pairing flow: PAIR_REQUEST → PAIR_CHALLENGE → PAIR_RESPONSE → PAIR_ACK/REJECT.
/// </summary>
public sealed class PairingService
{
    private readonly SettingsManager _settingsManager;
    private string? _currentPin;
    private byte[]? _currentNonce;
    private string? _pendingDeviceId;
    private string? _pendingDeviceName;

    public event Action<string>? PinGenerated;         // PIN to display on screen
    public event Action<string, string>? PairingStarted;    // deviceId, deviceName
    public event Action<string, string>? PairingSucceeded;  // deviceId, deviceName
    public event Action<string, PairRejectReason>? PairingFailed; // deviceId, reason

    public bool IsPairing { get; private set; }
    public string? CurrentPin => _currentPin;

    public PairingService(SettingsManager settingsManager)
    {
        _settingsManager = settingsManager;
    }

    /// <summary>
    /// Handle an incoming PAIR_REQUEST. Returns the PAIR_CHALLENGE packet to send back.
    /// </summary>
    public PairChallengePacket HandlePairRequest(PairRequestPacket request)
    {
        IsPairing = true;
        _pendingDeviceId = BitConverter.ToString(request.DeviceId).Replace("-", "").ToLowerInvariant();
        _pendingDeviceName = request.DeviceName;

        // Generate 6-digit PIN
        _currentPin = GeneratePin();

        // Generate challenge nonce
        _currentNonce = RandomNumberGenerator.GetBytes(16);

        PairingStarted?.Invoke(_pendingDeviceId, _pendingDeviceName);
        PinGenerated?.Invoke(_currentPin);

        // PC displays PIN (hint=0), include PIN in challenge
        return new PairChallengePacket
        {
            ChallengeNonce = _currentNonce,
            PinDisplayHint = 0,
            Pin = _currentPin,
        };
    }

    /// <summary>
    /// Handle PAIR_RESPONSE. Validates HMAC and returns either PAIR_ACK or PAIR_REJECT.
    /// </summary>
    public NovaPadPacket HandlePairResponse(PairResponsePacket response)
    {
        if (!IsPairing || _currentNonce == null || _currentPin == null)
        {
            return new PairRejectPacket { Reason = PairRejectReason.WrongPin };
        }

        // Verify the nonce matches
        if (!response.ChallengeNonce.AsSpan().SequenceEqual(_currentNonce))
        {
            ResetPairing();
            PairingFailed?.Invoke(_pendingDeviceId ?? "", PairRejectReason.WrongPin);
            return new PairRejectPacket { Reason = PairRejectReason.WrongPin };
        }

        // Verify PIN matches
        if (response.Pin.TrimEnd('\0') != _currentPin)
        {
            ResetPairing();
            PairingFailed?.Invoke(_pendingDeviceId ?? "", PairRejectReason.WrongPin);
            return new PairRejectPacket { Reason = PairRejectReason.WrongPin };
        }

        // Verify HMAC: HMAC-SHA256(nonce + PIN) with derived key
        bool hmacValid = VerifyHmac(response.ChallengeNonce, response.Pin, response.Hmac);
        if (!hmacValid)
        {
            ResetPairing();
            PairingFailed?.Invoke(_pendingDeviceId ?? "", PairRejectReason.WrongPin);
            return new PairRejectPacket { Reason = PairRejectReason.WrongPin };
        }

        // Success — generate session token
        byte[] sessionToken = RandomNumberGenerator.GetBytes(32);
        long expiry = DateTimeOffset.UtcNow.AddDays(30).ToUnixTimeMilliseconds();

        // Store paired device
        _settingsManager.AddPairedDevice(new PairedDevice
        {
            DeviceId = _pendingDeviceId!,
            DeviceName = _pendingDeviceName!,
            SessionToken = Convert.ToBase64String(sessionToken),
            TokenExpiry = expiry,
            PairedAt = DateTimeOffset.UtcNow,
            LastConnected = DateTimeOffset.UtcNow,
        });

        // Fire and forget save
        _ = _settingsManager.SaveAsync();

        PairingSucceeded?.Invoke(_pendingDeviceId!, _pendingDeviceName!);
        ResetPairing();

        return new PairAckPacket
        {
            SessionToken = sessionToken,
            TokenExpiry = expiry,
        };
    }

    private bool VerifyHmac(byte[] nonce, string pin, byte[] receivedHmac)
    {
        // Derived key = SHA256(nonce + pin_bytes)
        byte[] pinBytes = Encoding.ASCII.GetBytes(pin.PadRight(6, '0')[..6]);
        byte[] dataToHash = new byte[nonce.Length + pinBytes.Length];
        nonce.CopyTo(dataToHash, 0);
        pinBytes.CopyTo(dataToHash, nonce.Length);

        byte[] derivedKey = SHA256.HashData(dataToHash);

        // HMAC-SHA256 of (nonce + PIN) using derived key
        byte[] hmacData = new byte[nonce.Length + pinBytes.Length];
        nonce.CopyTo(hmacData, 0);
        pinBytes.CopyTo(hmacData, nonce.Length);

        byte[] computedHmac = HMACSHA256.HashData(derivedKey, hmacData);
        return CryptographicOperations.FixedTimeEquals(computedHmac, receivedHmac);
    }

    private static string GeneratePin()
    {
        return RandomNumberGenerator.GetInt32(0, 1000000).ToString("D6");
    }

    private void ResetPairing()
    {
        IsPairing = false;
        _currentPin = null;
        _currentNonce = null;
        _pendingDeviceId = null;
        _pendingDeviceName = null;
    }

    public void CancelPairing()
    {
        if (IsPairing)
        {
            PairingFailed?.Invoke(_pendingDeviceId ?? "", PairRejectReason.RejectedByUser);
            ResetPairing();
        }
    }
}
