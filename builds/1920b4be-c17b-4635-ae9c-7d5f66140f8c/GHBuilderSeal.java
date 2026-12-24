import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public class GHBuilderSeal {
    private static String extractJsonField(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        if (!m.find()) throw new IllegalStateException("Missing field: " + key);
        return m.group(1);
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

    public static void main(String[] args) throws Exception {
        Path wwwRoot = Paths.get("app/src/main/assets/www");
        if (!Files.isDirectory(wwwRoot)) {
            System.out.println("GHbuilder Vault: no offline web bundle to seal");
            return;
        }
        String sealJson = Files.readString(Paths.get("ghbuilder-vault-seal.json"), StandardCharsets.UTF_8);
        byte[] keyBytes = Base64.getDecoder().decode(extractJsonField(sealJson, "key"));
        String saltHex = extractJsonField(sealJson, "salt");

        Path outDir = Paths.get("app/src/main/assets/v");
        Files.createDirectories(outDir);

        SecureRandom rng = new SecureRandom();
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        SecretKeySpec keySpec = new SecretKeySpec(keyBytes, "AES");

        List<Path> regularFiles;
        try (Stream<Path> walk = Files.walk(wwwRoot)) {
            regularFiles = walk.filter(Files::isRegularFile).collect(Collectors.toList());
        }

        int count = 0;
        for (Path p : regularFiles) {
            String rel = wwwRoot.relativize(p).toString().replace('\\', '/');
            byte[] plain = Files.readAllBytes(p);
            byte[] iv = new byte[12];
            rng.nextBytes(iv);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, new GCMParameterSpec(128, iv));
            byte[] enc = cipher.doFinal(plain);

            byte[] out = new byte[12 + enc.length];
            System.arraycopy(iv, 0, out, 0, 12);
            System.arraycopy(enc, 0, out, 12, enc.length);

            md.reset();
            byte[] nameHash = md.digest((saltHex + ":" + rel).getBytes(StandardCharsets.UTF_8));
            Files.write(outDir.resolve(hex(nameHash) + ".bin"), out);
            count++;
        }

        try (Stream<Path> walk = Files.walk(wwwRoot)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try { Files.deleteIfExists(path); } catch (IOException ignored) {}
            });
        }
        System.out.println("GHbuilder Vault: sealed " + count + " web asset(s) with AES-256-GCM");
    }
}
