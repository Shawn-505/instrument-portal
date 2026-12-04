package com.instrument.portal.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import com.instrument.common.exception.ApiException;

@Component
public class MessagePrivacy
{
    private static final int NONCE_BYTES = 12;
    private static final String KEY_VERSION = "v1.";
    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec encryption;
    private final SecretKeySpec lookup;

    public MessagePrivacy(@Value("${portal.messages.encryption-key:}") String encryptionKey,
            @Value("${portal.messages.lookup-key:}") String lookupKey)
    {
        byte[] aes = decode(encryptionKey);
        byte[] hmac = decode(lookupKey);
        if (aes == null || hmac == null || MessageDigest.isEqual(aes, hmac))
        {
            encryption = null;
            lookup = null;
        }
        else
        {
            encryption = new SecretKeySpec(aes, "AES");
            lookup = new SecretKeySpec(hmac, "HmacSHA256");
        }
    }

    public void ensureConfigured()
    {
        if (encryption == null)
        {
            throw new ApiException(503, "TEMPORARILY_UNAVAILABLE", "留言服务暂时不可用");
        }
    }

    public String encrypt(String phone)
    {
        ensureConfigured();
        try
        {
            byte[] nonce = new byte[NONCE_BYTES];
            random.nextBytes(nonce);
            byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, nonce).doFinal(phone.getBytes(StandardCharsets.UTF_8));
            return KEY_VERSION + Base64.getEncoder().encodeToString(
                ByteBuffer.allocate(NONCE_BYTES + encrypted.length).put(nonce).put(encrypted).array());
        }
        catch (GeneralSecurityException error)
        {
            throw new IllegalStateException("Could not encrypt visitor contact", error);
        }
    }

    public String decrypt(String value)
    {
        ensureConfigured();
        if (!value.startsWith(KEY_VERSION))
        {
            throw new IllegalStateException("Unknown visitor contact key version");
        }
        try
        {
            ByteBuffer payload = ByteBuffer.wrap(Base64.getDecoder().decode(value.substring(KEY_VERSION.length())));
            byte[] nonce = new byte[NONCE_BYTES];
            payload.get(nonce);
            byte[] encrypted = new byte[payload.remaining()];
            payload.get(encrypted);
            return new String(cipher(Cipher.DECRYPT_MODE, nonce).doFinal(encrypted), StandardCharsets.UTF_8);
        }
        catch (GeneralSecurityException | IllegalArgumentException error)
        {
            throw new IllegalStateException("Could not decrypt visitor contact", error);
        }
    }

    public String digest(String domain, String value)
    {
        ensureConfigured();
        try
        {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(lookup);
            return HexFormat.of().formatHex(mac.doFinal((domain + "\u0000" + value).getBytes(StandardCharsets.UTF_8)));
        }
        catch (GeneralSecurityException error)
        {
            throw new IllegalStateException("Could not hash visitor lookup value", error);
        }
    }

    private Cipher cipher(int mode, byte[] nonce) throws GeneralSecurityException
    {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, encryption, new GCMParameterSpec(128, nonce));
        cipher.updateAAD(KEY_VERSION.getBytes(StandardCharsets.US_ASCII));
        return cipher;
    }

    private byte[] decode(String config)
    {
        try
        {
            byte[] bytes = Base64.getDecoder().decode(config);
            return bytes.length == 32 ? bytes : null;
        }
        catch (IllegalArgumentException error)
        {
            return null;
        }
    }
}
