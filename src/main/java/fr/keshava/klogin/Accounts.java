package fr.keshava.klogin;

import org.bukkit.configuration.file.YamlConfiguration;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.File;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;

/** Comptes stockes dans accounts.yml. Les mots de passe ne sont jamais en clair. */
final class Accounts {
    private static final int ITERATIONS = 210_000;
    private final File file;
    private final YamlConfiguration data;

    Accounts(File folder) {
        file = new File(folder, "accounts.yml");
        data = YamlConfiguration.loadConfiguration(file);
    }

    private static String key(String name) { return name.toLowerCase(Locale.ROOT); }

    boolean exists(String name) { return data.contains(key(name)); }
    String exactName(String name) { return data.getString(key(name) + ".name"); }
    String hashOf(String name) { return data.getString(key(name) + ".hash"); }

    void set(String name, String hash) {
        data.set(key(name) + ".name", name);
        data.set(key(name) + ".hash", hash);
        save();
    }

    void delete(String name) {
        data.set(key(name), null);
        save();
    }

    private void save() {
        try { data.save(file); }
        catch (IOException e) { throw new IllegalStateException("Impossible d'ecrire accounts.yml", e); }
    }

    static String hash(String password) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        var b64 = Base64.getEncoder();
        return b64.encodeToString(salt) + ":" + b64.encodeToString(derive(password, salt));
    }

    static boolean verify(String password, String stored) {
        String[] parts = stored.split(":");
        var b64 = Base64.getDecoder();
        return MessageDigest.isEqual(b64.decode(parts[1]), derive(password, b64.decode(parts[0])));
    }

    private static byte[] derive(String password, byte[] salt) {
        try {
            var spec = new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
