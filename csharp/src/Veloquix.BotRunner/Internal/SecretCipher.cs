using System;
using System.Security.Cryptography;
using System.Text;

namespace Veloquix.BotRunner.Internal;

/// <summary>
/// Opens secret values BotRunner sealed for one conversation: AES-256-GCM, laid out as base64 of
/// nonce (12 bytes) + ciphertext + tag (16 bytes), bound to the secret's name.
/// </summary>
internal static class SecretCipher
{
    private const int KeySize = 32;
    private const int NonceSize = 12;
    private const int TagSize = 16;

    public static string Open(string key, string name, string sealedValue)
    {
        try
        {
            var keyBytes = Convert.FromBase64String(key ?? string.Empty);
            var sealedBytes = Convert.FromBase64String(sealedValue ?? string.Empty);
            if (keyBytes.Length != KeySize || sealedBytes.Length < NonceSize + TagSize)
            {
                throw new BotRunnerException($"The secret '{name}' could not be read.");
            }

            var cipherLength = sealedBytes.Length - NonceSize - TagSize;
            var plain = new byte[cipherLength];

            using var aes = new AesGcm(keyBytes, TagSize);
            aes.Decrypt(sealedBytes.AsSpan(0, NonceSize), sealedBytes.AsSpan(NonceSize, cipherLength),
                sealedBytes.AsSpan(NonceSize + cipherLength, TagSize), plain, Encoding.UTF8.GetBytes(name));

            return Encoding.UTF8.GetString(plain);
        }
        catch (Exception ex) when (ex is CryptographicException or FormatException)
        {
            throw new BotRunnerException($"The secret '{name}' could not be read.", ex);
        }
    }
}
