package com.example.plotrelay

import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature

class WalletLoginSignatureTest {
    private val message = "PlotRelay\nSign in\nNonce: desafío".encodeToByteArray()
    private val keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    private val signature = Signature.getInstance("Ed25519").run {
        initSign(keys.private)
        update(message)
        sign()
    }

    @Test fun bothFormatsVerifyAgainstOriginalChallenge() {
        for (response in listOf(signature, message + signature)) {
            val decoded = checkNotNull(walletLoginSignature(message, response))
            val verifier = Signature.getInstance("Ed25519")
            verifier.initVerify(keys.public)
            verifier.update(message)
            assertTrue(verifier.verify(decoded))
            verifier.update(message + 1.toByte())
            assertFalse(verifier.verify(decoded))
        }
    }

    @Test fun rejectsChangedMessageAndUnexpectedLengths() {
        val other = message.copyOf().apply { this[0] = 0 }
        for (response in listOf(other + signature, signature.copyOf(63), signature.copyOf(65),
            message + signature + signature, byteArrayOf())) {
            assertNull(walletLoginSignature(message, response))
        }
    }
}
