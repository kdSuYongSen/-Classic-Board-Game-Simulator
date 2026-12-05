package com.example.gosim.net;

import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 加密层：协商一致、往返、防篡改、防重放、密码参与认证。 */
class CryptoTest {

    private static byte[] transcript(KeyPair a, KeyPair b) {
        String text = Crypto.encodeKey(a.getPublic()) + Crypto.encodeKey(b.getPublic())
                + Crypto.encode(Crypto.nonce()) + Crypto.encode(Crypto.nonce());
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void bothSidesDeriveTheSameKey() {
        KeyPair client = Crypto.keyPair();
        KeyPair server = Crypto.keyPair();
        byte[] transcript = transcript(client, server);

        SecretKey a = Crypto.derive(client.getPrivate(), server.getPublic(), "pw", transcript);
        SecretKey b = Crypto.derive(server.getPrivate(), client.getPublic(), "pw", transcript);

        assertEquals("AES", a.getAlgorithm());
        assertEquals(32, a.getEncoded().length, "AES-256 的密钥长度应为 32 字节");
        assertArrayEquals(a.getEncoded(), b.getEncoded());
    }

    @Test
    void differentPasswordsProduceDifferentKeys() {
        KeyPair client = Crypto.keyPair();
        KeyPair server = Crypto.keyPair();
        byte[] transcript = transcript(client, server);

        SecretKey a = Crypto.derive(client.getPrivate(), server.getPublic(), "pw", transcript);
        SecretKey b = Crypto.derive(server.getPrivate(), client.getPublic(), "other", transcript);

        assertNotEquals(Crypto.encode(a.getEncoded()), Crypto.encode(b.getEncoded()));
    }

    @Test
    void framesRoundTripAndAreNotPlainText() {
        KeyPair a = Crypto.keyPair();
        KeyPair b = Crypto.keyPair();
        byte[] transcript = transcript(a, b);
        SecureChannel sender = new SecureChannel(Crypto.derive(a.getPrivate(), b.getPublic(), "", transcript));
        SecureChannel receiver = new SecureChannel(Crypto.derive(b.getPrivate(), a.getPublic(), "", transcript));

        String sealed = sender.seal("board|3|3");
        assertTrue(!sealed.contains("board"), "密文里不应出现明文");
        assertEquals("board|3|3", receiver.open(sealed));
    }

    @Test
    void tamperedFrameIsRejected() {
        KeyPair a = Crypto.keyPair();
        KeyPair b = Crypto.keyPair();
        byte[] transcript = transcript(a, b);
        SecureChannel sender = new SecureChannel(Crypto.derive(a.getPrivate(), b.getPublic(), "", transcript));
        SecureChannel receiver = new SecureChannel(Crypto.derive(b.getPrivate(), a.getPublic(), "", transcript));

        byte[] raw = java.util.Base64.getDecoder().decode(sender.seal("hello"));
        raw[raw.length - 1] ^= 0x01;      // 改一个字节
        String broken = java.util.Base64.getEncoder().encodeToString(raw);
        assertThrows(IllegalArgumentException.class, () -> receiver.open(broken));
    }

    @Test
    void replayedFrameIsRejected() {
        KeyPair a = Crypto.keyPair();
        KeyPair b = Crypto.keyPair();
        byte[] transcript = transcript(a, b);
        SecureChannel sender = new SecureChannel(Crypto.derive(a.getPrivate(), b.getPublic(), "", transcript));
        SecureChannel receiver = new SecureChannel(Crypto.derive(b.getPrivate(), a.getPublic(), "", transcript));

        String first = sender.seal("one");
        receiver.open(first);
        assertThrows(IllegalArgumentException.class, () -> receiver.open(first), "同一条消息不能重放");
    }

    @Test
    void framesFromAnotherSessionCannotBeRead() {
        KeyPair a = Crypto.keyPair();
        KeyPair b = Crypto.keyPair();
        KeyPair c = Crypto.keyPair();
        byte[] t1 = transcript(a, b);
        byte[] t2 = transcript(a, c);
        SecureChannel sender = new SecureChannel(Crypto.derive(a.getPrivate(), b.getPublic(), "", t1));
        SecureChannel stranger = new SecureChannel(Crypto.derive(c.getPrivate(), a.getPublic(), "", t2));

        String sealed = sender.seal("secret");
        assertThrows(IllegalArgumentException.class, () -> stranger.open(sealed));
    }
}
