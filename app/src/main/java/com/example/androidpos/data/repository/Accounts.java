package com.example.androidpos.data.repository;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class Accounts {
    public record Account(String username, boolean owner) {}

    private final SharedPreferences records;

    public Accounts(Context context) {
        records = context.getSharedPreferences("pos_accounts", Context.MODE_PRIVATE);
    }

    public boolean needsOwner() {
        return !records.contains("owner");
    }

    public Account registerOwner(String username, char[] password) {
        synchronized (Accounts.class) {
            if (!needsOwner()) {
                throw new IllegalStateException("Cửa hàng đã có tài khoản chủ.");
            }
            return register(username, password, true);
        }
    }

    public void registerEmployee(Account owner, String username, char[] password) {
        synchronized (Accounts.class) {
            if (owner == null || !owner.owner() || !owner.username().equals(records.getString("owner", ""))) {
                throw new IllegalStateException("Chỉ chủ cửa hàng được tạo tài khoản nhân viên.");
            }
            register(username, password, false);
        }
    }

    private Account register(String username, char[] password, boolean owner) {
        String name = normalize(username);
        if (!name.matches("[a-z0-9._-]{3,40}")) {
            throw new IllegalArgumentException("Tên đăng nhập cần 3–40 ký tự, dùng chữ không dấu, số hoặc . _ -");
        }
        if (password.length < 8 || password.length > 128) {
            throw new IllegalArgumentException("Mật khẩu cần 8–128 ký tự.");
        }
        if (records.contains("hash:" + name)) {
            throw new IllegalArgumentException("Tên đăng nhập đã được sử dụng.");
        }
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        SharedPreferences.Editor edit = records.edit()
                .putString("salt:" + name, encode(salt))
                .putString("hash:" + name, encode(hash(password, salt)));
        if (owner) {
            edit.putString("owner", name);
        }
        if (!edit.commit()) {
            throw new IllegalStateException("Không lưu được tài khoản.");
        }
        return new Account(name, owner);
    }

    public Account login(String username, char[] password) {
        String name = normalize(username);
        String salt = records.getString("salt:" + name, null);
        String expected = records.getString("hash:" + name, null);
        if (password.length > 128 || salt == null || expected == null
                || !MessageDigest.isEqual(decode(expected), hash(password, decode(salt)))) {
            throw new IllegalArgumentException("Tên đăng nhập hoặc mật khẩu không đúng.");
        }
        return new Account(name, name.equals(records.getString("owner", "")));
    }

    private static String normalize(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }

    private static byte[] hash(char[] password, byte[] salt) {
        PBEKeySpec key = new PBEKeySpec(password, salt, 600_000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(key).getEncoded();
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("Không thể xử lý mật khẩu.", error);
        } finally {
            key.clearPassword();
        }
    }

    private static String encode(byte[] bytes) {
        return Base64.encodeToString(bytes, Base64.NO_WRAP);
    }

    private static byte[] decode(String value) {
        return Base64.decode(value, Base64.NO_WRAP);
    }
}
