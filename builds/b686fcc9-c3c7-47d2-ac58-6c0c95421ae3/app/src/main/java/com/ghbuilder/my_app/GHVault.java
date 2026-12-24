package com.ghbuilder.my_app;

import android.content.Context;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class GHVault {
    private static final byte[] KA = new byte[]{75,-124,-12,-47,-5,4,15,124,77,109,36,0,-6,90,68,-73,18,-61,121,-63,-124,43,-70,-115,-50,100,-44,120,24,-116,121,-53};
    private static final byte[] KB = new byte[]{109,42,-66,-107,0,-43,111,-56,3,63,-99,-14,-84,-51,-10,-117,117,-12,-93,-2,-44,60,119,64,125,84,-19,9,42,54,122,96};
    private static final byte[] SA = new byte[]{-34,103,91,-125,-121,-20,40,-100,115,-45,84,-102,74,46,-17,-120};
    private static final byte[] SB = new byte[]{-36,-15,-68,121,69,-126,-120,11,-1,90,-95,-110,-89,-100,-5,96};
    private static final byte[][] ST = new byte[][]{
        new byte[]{-93,55,83,58,-1,-86},
        new byte[]{2,-54,-98,-9,12,64,25,-94,-12,-75,107,99,-50,99,73,-28,36,123,-101,-21,-61,56,-119,-5,-82,-37,6,75,-17,-78,95,17,78,76,107,2,-93,-111},
        new byte[]{9,-54,-49,67,-45,68,116,0,-119,-39,80,13,23,69,118,87,-39,-24,126},
        new byte[]{-120,-50,-64,-86,30,89,-17},
        new byte[]{-67,52,-54,-98,-55,-115,21},
        new byte[]{-35,-8,-79,-5,-80,-93,-36,85,-37,4,-20,93,92,96,-96,-100,-128,1,-71,75,-25,-59,-103,-79,-114,-16,67,-47,-47,-12,72,-3,94,-69,-86,-104,-25,119,-124,33,16,-6,99,-54,2,111,-31,120,-110,94,-120,-90}
    };

    static final class AssetHit {
        final InputStream stream;
        final String path;
        AssetHit(InputStream stream, String path) {
            this.stream = stream;
            this.path = path;
        }
    }

    private static byte[] k() {
        byte[] out = new byte[32];
        for (int i = 0; i < 32; i++) {
            out[i] = (byte) ((KA[i] & 0xff) ^ (KB[i] & 0xff) ^ ((i * 37 + 44) & 0xff));
        }
        return out;
    }

    private static byte[] pSalt() {
        byte[] out = new byte[16];
        for (int i = 0; i < 16; i++) {
            out[i] = (byte) ((SA[i] & 0xff) ^ (SB[i] & 0xff) ^ ((i * 53 + 90) & 0xff));
        }
        return out;
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte value : b) {
            int v = value & 0xff;
            if (v < 16) sb.append('0');
            sb.append(Integer.toHexString(v));
        }
        return sb.toString();
    }

    static String s(int idx) {
        if (idx < 0 || idx >= ST.length) return "";
        byte[] enc = ST[idx];
        if (enc.length == 0) return "";
        try {
            byte[] key = k();
            byte[] salt = pSalt();
            byte[] header = new byte[key.length + salt.length + 8];
            System.arraycopy(key, 0, header, 0, key.length);
            System.arraycopy(salt, 0, header, key.length, salt.length);
            int idxOff = key.length + salt.length;
            header[idxOff] = (byte) ((idx >>> 24) & 0xff);
            header[idxOff + 1] = (byte) ((idx >>> 16) & 0xff);
            header[idxOff + 2] = (byte) ((idx >>> 8) & 0xff);
            header[idxOff + 3] = (byte) (idx & 0xff);

            byte[] plain = new byte[enc.length];
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            int pos = 0;
            int blk = 0;
            while (pos < enc.length) {
                header[idxOff + 4] = (byte) ((blk >>> 24) & 0xff);
                header[idxOff + 5] = (byte) ((blk >>> 16) & 0xff);
                header[idxOff + 6] = (byte) ((blk >>> 8) & 0xff);
                header[idxOff + 7] = (byte) (blk & 0xff);
                md.reset();
                byte[] pad = md.digest(header);
                int take = Math.min(32, enc.length - pos);
                for (int i = 0; i < take; i++) {
                    plain[pos + i] = (byte) ((enc[pos + i] & 0xff) ^ (pad[i] & 0xff));
                }
                pos += take;
                blk++;
            }
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static InputStream openExact(Context ctx, String relPath) {
        try {
            String saltHex = hex(pSalt());
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((saltHex + ":" + relPath).getBytes(StandardCharsets.UTF_8));
            String entry = "v/" + hex(digest) + ".bin";
            try (InputStream is = ctx.getAssets().open(entry)) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = is.read(buf)) > 0) baos.write(buf, 0, n);
                byte[] blob = baos.toByteArray();
                if (blob.length <= 12) return null;
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(k(), "AES"), new GCMParameterSpec(128, blob, 0, 12));
                byte[] plain = cipher.doFinal(blob, 12, blob.length - 12);
                return new ByteArrayInputStream(plain);
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    static AssetHit openAsset(Context ctx, String rawPath) {
        String p = rawPath == null ? "" : rawPath.replace('\\', '/');
        while (p.startsWith("/")) p = p.substring(1);
        if (p.contains("..")) return null;
        if (p.isEmpty() || p.endsWith("/")) p = p + "index.html";

        InputStream exact = openExact(ctx, p);
        if (exact != null) return new AssetHit(exact, p);

        if (!p.contains(".")) {
            String nested = p + "/index.html";
            InputStream sub = openExact(ctx, nested);
            if (sub != null) return new AssetHit(sub, nested);
            InputStream spa = openExact(ctx, "index.html");
            if (spa != null) return new AssetHit(spa, "index.html");
        }
        return null;
    }

    static String mime(String path) {
        String low = path == null ? "" : path.toLowerCase(Locale.US);
        if (low.endsWith(".html") || low.endsWith(".htm")) return "text/html";
        if (low.endsWith(".js") || low.endsWith(".mjs")) return "application/javascript";
        if (low.endsWith(".css")) return "text/css";
        if (low.endsWith(".json") || low.endsWith(".map")) return "application/json";
        if (low.endsWith(".svg")) return "image/svg+xml";
        if (low.endsWith(".png")) return "image/png";
        if (low.endsWith(".jpg") || low.endsWith(".jpeg")) return "image/jpeg";
        if (low.endsWith(".webp")) return "image/webp";
        if (low.endsWith(".gif")) return "image/gif";
        if (low.endsWith(".ico")) return "image/x-icon";
        if (low.endsWith(".woff2")) return "font/woff2";
        if (low.endsWith(".woff")) return "font/woff";
        if (low.endsWith(".ttf")) return "font/ttf";
        if (low.endsWith(".mp3")) return "audio/mpeg";
        if (low.endsWith(".ogg")) return "audio/ogg";
        if (low.endsWith(".wav")) return "audio/wav";
        if (low.endsWith(".mp4")) return "video/mp4";
        if (low.endsWith(".webm")) return "video/webm";
        if (low.endsWith(".wasm")) return "application/wasm";
        if (low.endsWith(".xml")) return "application/xml";
        if (low.endsWith(".txt") || low.endsWith(".md")) return "text/plain";
        return "application/octet-stream";
    }

    static String encoding(String mime) {
        if (mime != null && (mime.startsWith("text/") || "application/javascript".equals(mime)
                || "application/json".equals(mime) || "image/svg+xml".equals(mime) || "application/xml".equals(mime))) {
            return "UTF-8";
        }
        return null;
    }
}
