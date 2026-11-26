package id.web.panyabungan.cbt.secure;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;
import android.util.Base64;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Manajer keamanan kriptografis & deteksi kecurangan untuk Exambro Android.
 *
 * Mengelola pembuatan cryptographic HMAC signature untuk handshake dengan
 * server Laravel CBT, deteksi split-screen level OS, deteksi floating apps/overlay,
 * dan deteksi lingkungan terlarang (root / debugger).
 */
public class ExambroSecurityManager {
    // Kunci rahasia sinkron dengan config/security.php di server Laravel CBT
    public static final String EXAMBRO_SECRET_KEY = "cbt-panyabungan-exambro-secret-2026";
    public static final String DEFAULT_PROCTOR_PIN = "1234";

    private static final String PREF_NAME = "exambro_security_prefs";
    private static final String KEY_DEVICE_ID = "device_id";
    private static final String KEY_PROCTOR_PIN = "proctor_pin";

    private final Context context;
    private final SharedPreferences prefs;

    public ExambroSecurityManager(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    /**
     * Dapatkan Device ID unik perangkat (dibuat acak sekali & disimpan permanen).
     */
    public String getDeviceId() {
        String id = prefs.getString(KEY_DEVICE_ID, null);
        if (id == null) {
            id = "EXAMBRO-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
            prefs.edit().putString(KEY_DEVICE_ID, id).apply();
        }
        return id;
    }

    /**
     * Dapatkan PIN pengawas untuk keluar aplikasi.
     */
    public String getProctorPin() {
        return prefs.getString(KEY_PROCTOR_PIN, DEFAULT_PROCTOR_PIN);
    }

    /**
     * Ubah PIN pengawas.
     */
    public void setProctorPin(String pin) {
        if (pin != null && !pin.trim().isEmpty()) {
            prefs.edit().putString(KEY_PROCTOR_PIN, pin.trim()).apply();
        }
    }

    /**
     * Hitung HMAC-SHA256 signature untuk handshake dengan server Laravel CBT.
     * Payload: timestamp|nonce|deviceId
     */
    public String createSignature(long timestamp, String nonce, String deviceId) {
        try {
            String payload = timestamp + "|" + nonce + "|" + deviceId;
            Mac sha256Hmac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKey = new SecretKeySpec(EXAMBRO_SECRET_KEY.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            sha256Hmac.init(secretKey);
            byte[] signedBytes = sha256Hmac.doFinal(payload.getBytes(StandardCharsets.UTF_8));

            // Konversi ke hex string kecil (standar PHP hash_hmac)
            StringBuilder sb = new StringBuilder();
            for (byte b : signedBytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Buat nonce acak 16 karakter alfanumerik.
     */
    public String generateNonce() {
        SecureRandom random = new SecureRandom();
        byte[] bytes = new byte[8];
        random.nextBytes(bytes);
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    /**
     * Token hash pendek rahasia untuk disisipkan ke User-Agent WebView.
     */
    public String getUserAgentToken() {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(EXAMBRO_SECRET_KEY.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                sb.append(String.format("%02x", hash[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            return "cbtsec";
        }
    }

    /**
     * Deteksi apakah perangkat sedang berada di mode Split-Screen / Multi-Window OS.
     */
    public boolean isInSplitScreenMode(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            return activity.isInMultiWindowMode();
        }
        return false;
    }

    /**
     * Deteksi apakah perangkat di-root.
     */
    public boolean isDeviceRooted() {
        String buildTags = Build.TAGS;
        if (buildTags != null && buildTags.contains("test-keys")) {
            return true;
        }

        String[] paths = {
            "/system/app/Superuser.apk",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/system/bin/failsafe/su",
            "/data/local/su",
            "/system/xbin/magisk"
        };

        for (String path : paths) {
            if (new File(path).exists()) {
                return true;
            }
        }

        return false;
    }

    /**
     * Deteksi apakah USB Debugging / Developer Options aktif.
     */
    public boolean isUsbDebuggingActive() {
        try {
            return Settings.Secure.getInt(
                context.getContentResolver(),
                Settings.Global.ADB_ENABLED,
                0
            ) == 1;
        } catch (Exception e) {
            return false;
        }
    }
}
