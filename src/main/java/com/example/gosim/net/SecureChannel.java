package com.example.gosim.net;

import com.example.gosim.i18n.I18n;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;

/**
 * 握手完成后的一行加密：AES-256-GCM，随机 IV，附带单调序号防重放。
 * <p>帧格式（Base64 后作为一行发送）：{@code 序号(4) | IV(12) | 密文+认证标签}。
 * 序号同时作为 AAD 参与认证，所以被抓包后既改不了内容，也不能把旧消息重放回来。</p>
 */
final class SecureChannel {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final byte[] AAD_PREFIX = "gosim".getBytes(StandardCharsets.US_ASCII);

    private final SecretKey key;
    private final Cipher cipher;
    private int sendSeq;
    private int recvSeq = -1;

    SecureChannel(SecretKey key) {
        this.key = key;
        try {
            this.cipher = Cipher.getInstance("AES/GCM/NoPadding");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(I18n.t("net.crypto.aes"), e);
        }
    }

    /** 加密一行明文，返回可直接写入 socket 的 Base64 帧。 */
    synchronized String seal(String plain) {
        try {
            int seq = ++sendSeq;
            byte[] iv = Crypto.random(IV_BYTES);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(aad(seq));
            byte[] body = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            ByteBuffer frame = ByteBuffer.allocate(4 + IV_BYTES + body.length);
            frame.putInt(seq).put(iv).put(body);
            return Base64.getEncoder().encodeToString(frame.array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(I18n.t("net.crypto.encrypt"), e);
        }
    }

    /**
     * 解密一行；认证失败、序号倒退或格式不对都抛 {@link IllegalArgumentException}。
     * <p>抛异常而不是返回 null：拿到一条解不开的消息说明链路已被篡改，继续通信才危险。</p>
     */
    synchronized String open(String frame) {
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(frame);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("bad frame encoding", e);
        }
        if (raw.length < 4 + IV_BYTES + TAG_BITS / 8) {
            throw new IllegalArgumentException("frame too short");
        }
        ByteBuffer buffer = ByteBuffer.wrap(raw);
        int seq = buffer.getInt();
        if (seq <= recvSeq) {
            throw new IllegalArgumentException("replayed frame");
        }
        byte[] iv = new byte[IV_BYTES];
        buffer.get(iv);
        byte[] body = new byte[buffer.remaining()];
        buffer.get(body);
        try {
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(aad(seq));
            String plain = new String(cipher.doFinal(body), StandardCharsets.UTF_8);
            recvSeq = seq;
            return plain;
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("cannot authenticate frame", e);
        }
    }

    private static byte[] aad(int seq) {
        ByteBuffer aad = ByteBuffer.allocate(AAD_PREFIX.length + 4);
        aad.put(AAD_PREFIX).putInt(seq);
        return aad.array();
    }
}
