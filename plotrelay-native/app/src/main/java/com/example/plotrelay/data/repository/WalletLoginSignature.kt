package com.example.plotrelay

private const val SIGNATURE_BYTES = 64

// Normalize the transport format only. auth/verify validates the Ed25519 signature
// against the server's original challenge and the selected wallet's public key.
internal fun walletLoginSignature(message: ByteArray, signed: ByteArray): ByteArray? {
    if (message.isEmpty()) return null
    if (signed.size == SIGNATURE_BYTES) return signed
    if (signed.size != message.size + SIGNATURE_BYTES) return null
    if (message.indices.any { signed[it] != message[it] }) return null
    return signed.copyOfRange(message.size, signed.size)
}
