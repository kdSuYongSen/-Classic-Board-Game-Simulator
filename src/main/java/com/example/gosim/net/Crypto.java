package com.example.gosim.net;

import com.example.gosim.i18n.I18n;

import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * 房间通信的密钥协商：X25519 临时密钥交换 + HKDF-SHA256 派生 AES-256 会话密钥。
 * <p>用临时密钥（每次连接新生成）而不是写死的密钥，好处是**前向保密**：
 * 即使某天私钥泄漏，也解不开以前的流量。房间设了密码时把密码拌进派生信息，
 * 于是不知道密码的人无法分别与两端协商出同一把钥匙，能挡住主动中间人；
 * 空密码房间只保证「不被旁边的人抓包读懂」，挡不住有人在中间转接。</p>
 */
final class Crypto {

    /** 会话密钥长度：AES-256。 */
    static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 16;
    private static final String KDF_INFO = "gosim-room-v2";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private Crypto() {
    }

    static byte[] random(int bytes) {
        byte[] out = new byte[bytes];
        RANDOM.nextBytes(out);
        return out;
    }

    static byte[] nonce() {
        return random(NONCE_BYTES);
    }

    static KeyPair keyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("X25519");
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(I18n.t("net.crypto.x25519"), e);
        }
    }

    static String encode(byte[] bytes) {
        return ENCODER.encodeToString(bytes);
    }

    static byte[] decode(String text) {
        return DECODER.decode(text == null ? "" : text);
    }

    static String encodeKey(PublicKey key) {
        return encode(key.getEncoded());
    }

    static PublicKey decodeKey(String text) {
        try {
            return KeyFactory.getInstance("X25519")
                    .generatePublic(new X509EncodedKeySpec(decode(text)));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalArgumentException("bad public key", e);
        }
    }

    /**
     * 由 ECDH 共享秘密与握手记录派生出会话密钥。
     *
     * @param mine     本方临时私钥
     * @param theirs   对方临时公钥
     * @param password 房间密码（空串表示不设密码）；拌进 info 用于认证
     * @param transcript 双方公钥与随机数的拼接，绑定这次握手的上下文
     */
    static SecretKey derive(PrivateKey mine, PublicKey theirs, String password, byte[] transcript) {
        try {
            KeyAgreement agreement = KeyAgreement.getInstance("X25519");
            agreement.init(mine);
            agreement.doPhase(theirs, true);
            byte[] shared = agreement.generateSecret();
            byte[] salt = MessageDigest.getInstance("SHA-256").digest(transcript);
            byte[] info = (KDF_INFO + "|" + (password == null ? "" : password))
                    .getBytes(StandardCharsets.UTF_8);
            return new SecretKeySpec(hkdf(shared, salt, info, KEY_BYTES), "AES");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(I18n.t("net.crypto.keyAgreement"), e);
        }
    }

    /** RFC 5869 HKDF（SHA-256）：先抽取出 PRK，再按需扩展。 */
    private static byte[] hkdf(byte[] ikm, byte[] salt, byte[] info, int length)
            throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(salt.length == 0 ? new byte[32] : salt, "HmacSHA256"));
        byte[] prk = mac.doFinal(ikm);

        mac.init(new SecretKeySpec(prk, "HmacSHA256"));
        ByteArrayOutputStream out = new ByteArrayOutputStream(length);
        byte[] block = new byte[0];
        for (int counter = 1; out.size() < length; counter++) {
            mac.update(block);
            mac.update(info);
            mac.update((byte) counter);
            block = mac.doFinal();
            out.write(block, 0, block.length);
        }
        byte[] okm = out.toByteArray();
        byte[] result = new byte[length];
        System.arraycopy(okm, 0, result, 0, length);
        return result;
    }
}
