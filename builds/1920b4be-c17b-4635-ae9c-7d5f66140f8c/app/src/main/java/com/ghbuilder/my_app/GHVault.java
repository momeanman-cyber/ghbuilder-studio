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
    private static final byte[] KA = new byte[]{-68,-92,-39,48,96,-81,25,53,102,-79,-57,-75,-14,96,-96,-128,106,-79,-121,-85,-26,33,121,-97,-71,-56,-119,-38,90,56,-100,-19};
    private static final byte[] KB = new byte[]{116,-53,8,-118,106,46,-85,10,-88,-111,62,61,38,-2,49,92,88,-25,62,-93,-8,84,-37,-1,-12,5,0,73,118,123,-41,22};
    private static final byte[] SA = new byte[]{-57,73,98,-57,31,93,-108,17,-32,-40,36,-122,-24,-40,-44,127};
    private static final byte[] SB = new byte[]{-62,112,66,-128,-35,30,50,-28,13,103,69,41,-71,57,-34,103};
    private static final byte[][] ST = new byte[][]{
        new byte[]{-27,-112,-30,-57,-16,36},
        new byte[]{60,-126,-110,90,80,37,103,56,-91,-72,-22,106,86,59,-8,-80,-66,-122,-109,-43,-32,-86,87,-89,75,18,78,95,-73,61,89,15,11,98,103,-98,-67,-84},
        new byte[]{109,-25,-82,117,120,-46,32,21,96,-14,-83,20,106,123,-48,122,20,-19,-26},
        new byte[]{-102,-120,-103,-121,96,-8,108},
        new byte[]{-34,-24,-127,-91,12,-117,-118},
        new byte[]{7,80,66,-19,-112,-99,-18,122,63,-55,73,2,-41,-42,-56,70,-55,109,-107,-33,-105,91,88,62,-30,101,-19,-80,120,78,105,-103,73,-96,39,90,64,-98,118,120,0,79,-39,51,-99,122,73,62,58,69,103,123}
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
            out[i] = (byte) ((KA[i] & 0xff) ^ (KB[i] & 0xff) ^ ((i * 37 + 21) & 0xff));
        }
        return out;
    }

    private static byte[] pSalt() {
        byte[] out = new byte[16];
        for (int i = 0; i < 16; i++) {
            out[i] = (byte) ((SA[i] & 0xff) ^ (SB[i] & 0xff) ^ ((i * 53 + 72) & 0xff));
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
