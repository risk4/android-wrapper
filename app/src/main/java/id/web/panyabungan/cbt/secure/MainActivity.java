package id.web.panyabungan.cbt.secure;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.HashMap;
import java.util.Map;

/**
 * Aplikasi Kiosk Exambro Android Resmi untuk CBT Panyabungan.
 *
 * Fitur Keamanan:
 * 1. FLAG_SECURE: Blokir total tangkapan layar (screenshot) dan rekaman layar.
 * 2. Fullscreen Immersive: Menahan status bar dan panel notifikasi.
 * 3. Deteksi Split-Screen OS: Menolak dan mencatat jika layar dibagi (multi-window).
 * 4. Deteksi Floating Apps: Mendeteksi aplikasi kalkulator / chat melayang di atas ujian.
 * 5. App Pinning (Lock Task Mode): Mengunci layar Android agar tidak bisa ditekan tombol Home/Recent.
 * 6. Proctor Exit PIN: Mencegah peserta menutup aplikasi saat ujian sedang berlangsung.
 * 7. Cryptographic Handshake Signature: HMAC-SHA256 untuk otentikasi ke server Laravel CBT.
 */
public class MainActivity extends AppCompatActivity {
    public static final String ALLOWED_HOST = "cbt.panyabungan.web.id";
    public static final String DEFAULT_START_URL = "https://" + ALLOWED_HOST + "/";
    private static final int REQUEST_QR_SCAN = 201;

    private WebView webView;
    private ProgressBar progress;
    private ImageButton btnQrScan;
    private ExambroSecurityManager securityManager;

    private boolean isExamActive = false;
    private int currentExamId = 0;
    private String currentExamTitle = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 1. FLAG_SECURE: Layar menjadi hitam pekat bila dicoba screenshot / screen record
        getWindow().setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        );

        // Mencegah layar mati saat ujian berlangsung
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        securityManager = new ExambroSecurityManager(this);

        setupContent();
        setupWebView(savedInstanceState);
        hideSystemBars();
        enableKioskWhenManaged();

        handleIncomingIntent(getIntent());
    }

    private void setupContent() {
        FrameLayout container = new FrameLayout(this);
        container.setBackgroundColor(Color.WHITE);

        // WebView Utama
        webView = new WebView(this);
        FrameLayout.LayoutParams webViewParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        );
        container.addView(webView, webViewParams);

        // Loading ProgressBar
        progress = new ProgressBar(this);
        progress.setIndeterminate(true);
        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        );
        container.addView(progress, progressParams);

        // Tombol Mengambang Scan Barcode Ujian (hanya aktif saat tidak dalam ujian)
        btnQrScan = new ImageButton(this);
        btnQrScan.setImageResource(android.R.drawable.ic_menu_camera);
        btnQrScan.setBackgroundResource(android.R.drawable.btn_default);
        btnQrScan.setContentDescription("Scan QR Ujian");
        btnQrScan.setOnClickListener(v -> openQrScanner());
        FrameLayout.LayoutParams btnQrParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM | Gravity.END
        );
        btnQrParams.setMargins(0, 0, 48, 48);
        container.addView(btnQrScan, btnQrParams);

        setContentView(container);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWebView(Bundle savedInstanceState) {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setSupportMultipleWindows(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);

        // Sisipkan custom User-Agent Exambro dengan hash token
        String defaultUa = settings.getUserAgentString();
        String exambroUa = defaultUa + " Exambro-CBT-Android/1.0.0 (" + securityManager.getUserAgentToken() + ")";
        settings.setUserAgentString(exambroUa);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        }

        // Daftarkan JavaScript Interface ExambroAndroid
        webView.addJavascriptInterface(new ExambroJsInterface(this, securityManager), "ExambroAndroid");

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                if ("https".equalsIgnoreCase(url.getScheme()) && ALLOWED_HOST.equalsIgnoreCase(url.getHost())) {
                    return false;
                }
                Toast.makeText(MainActivity.this, "Tautan di luar sistem CBT diblokir oleh Exambro.", Toast.LENGTH_SHORT).show();
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                progress.setVisibility(View.VISIBLE);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                progress.setVisibility(View.GONE);
                hideSystemBars();
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return super.shouldInterceptRequest(view, request);
            }
        });

        if (savedInstanceState == null) {
            loadCbtUrl(DEFAULT_START_URL);
        } else {
            webView.restoreState(savedInstanceState);
        }
    }

    /**
     * Memuat URL CBT dengan menyertakan header cryptographic signature.
     */
    public void loadCbtUrl(String url) {
        long timestamp = System.currentTimeMillis() / 1000L;
        String nonce = securityManager.generateNonce();
        String deviceId = securityManager.getDeviceId();
        String signature = securityManager.createSignature(timestamp, nonce, deviceId);

        Map<String, String> headers = new HashMap<>();
        headers.put("X-Exambro-Signature", signature);
        headers.put("X-Exambro-Timestamp", String.valueOf(timestamp));
        headers.put("X-Exambro-Nonce", nonce);
        headers.put("X-Exambro-Device-Id", deviceId);
        headers.put("X-Exambro-Token", ExambroSecurityManager.EXAMBRO_SECRET_KEY);

        webView.loadUrl(url, headers);
    }

    /**
     * Set status apakah sedang dalam pengerjaan ujian aktif.
     */
    public void setExamActive(boolean active, int examId, String examTitle) {
        this.isExamActive = active;
        this.currentExamId = examId;
        this.currentExamTitle = examTitle;

        if (btnQrScan != null) {
            btnQrScan.setVisibility(active ? View.GONE : View.VISIBLE);
        }

        if (active) {
            startAppPinning();
            Toast.makeText(this, "Mode Ujian Aktif. Layar terkunci.", Toast.LENGTH_SHORT).show();
        } else {
            stopAppPinning();
        }
    }

    /**
     * Minta sistem Android mengunci layar aplikasi (App Pinning / Lock Task).
     */
    public void startAppPinning() {
        try {
            startLockTask();
        } catch (Exception ignored) {
        }
    }

    public void stopAppPinning() {
        try {
            stopLockTask();
        } catch (Exception ignored) {
        }
    }

    /**
     * Sembunyikan system navigation bar dan status bar (Immersive Sticky Mode).
     */
    private void hideSystemBars() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                View decorView = getWindow().peekDecorView();
                WindowInsetsController controller = (decorView != null)
                    ? decorView.getWindowInsetsController()
                    : getWindow().getInsetsController();
                if (controller != null) {
                    controller.hide(WindowInsets.Type.systemBars());
                    controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    );
                }
            } else {
                View decorView = getWindow().getDecorView();
                if (decorView != null) {
                    decorView.setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    );
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void enableKioskWhenManaged() {
        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        if (dpm != null && dpm.isDeviceOwnerApp(getPackageName())) {
            try {
                ComponentName admin = new ComponentName(this, CbtDeviceAdminReceiver.class);
                dpm.setLockTaskPackages(admin, new String[]{getPackageName()});
                startLockTask();
            } catch (Exception ignored) {
            }
        }
    }

    // ===== DETEKSI SPLIT SCREEN LEVEL SISTEM OPERASI ANDROID =====
    @Override
    public void onMultiWindowModeChanged(boolean isInMultiWindowMode, Configuration newConfig) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig);

        if (isInMultiWindowMode) {
            triggerViolation("split_screen", "Terdeteksi mode Split Screen / Multi-Window di perangkat Android");
            new AlertDialog.Builder(this)
                .setTitle("Peringatan Split Screen!")
                .setMessage("Ujian dilarang menggunakan mode layar terbagi (split screen). Pelanggaran telah dicatat.")
                .setPositiveButton("Mengerti", null)
                .setCancelable(false)
                .show();
        }
    }

    // ===== DETEKSI APLIKASI MENGAMBANG (FLOATING OVERLAY) =====
    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);

        if (hasFocus) {
            hideSystemBars();
        } else if (isExamActive) {
            // Jika jendela kehilangan fokus saat ujian berlangsung (misal ada floating calculator / overlay bubble)
            triggerViolation("floating_app", "Terdeteksi aplikasi mengambang (floating window/overlay) atau kehilangan fokus");
        }
    }

    /**
     * Kirim notifikasi pelanggaran langsung ke JavaScript di halaman ujian CBT.
     */
    private void triggerViolation(String type, String message) {
        if (webView != null) {
            webView.post(() -> {
                String script = String.format(
                    "if (typeof window.onExambroViolation === 'function') { window.onExambroViolation('%s', '%s'); }",
                    type, message.replace("'", "\\'")
                );
                webView.evaluateJavascript(script, null);
            });
        }
    }

    private void openQrScanner() {
        Intent intent = new Intent(this, QrScanActivity.class);
        startActivityForResult(intent, REQUEST_QR_SCAN);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_QR_SCAN && resultCode == Activity.RESULT_OK && data != null) {
            String scanned = data.getStringExtra(QrScanActivity.EXTRA_SCANNED_URL);
            if (scanned != null && !scanned.trim().isEmpty()) {
                handleScannedUrl(scanned.trim());
            }
        }
    }

    private void handleScannedUrl(String url) {
        if (url.startsWith("cbt://open?url=")) {
            url = Uri.decode(url.substring("cbt://open?url=".length()));
        }

        Uri parsed = Uri.parse(url);
        if (ALLOWED_HOST.equalsIgnoreCase(parsed.getHost())) {
            loadCbtUrl(url);
        } else {
            Toast.makeText(this, "QR Code bukan milik server CBT resmi: " + parsed.getHost(), Toast.LENGTH_LONG).show();
        }
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null || intent.getData() == null) return;

        Uri data = intent.getData();
        if ("cbt".equalsIgnoreCase(data.getScheme())) {
            String targetUrl = data.getQueryParameter("url");
            if (targetUrl != null && !targetUrl.isEmpty()) {
                handleScannedUrl(targetUrl);
            }
        } else if ("https".equalsIgnoreCase(data.getScheme()) && ALLOWED_HOST.equalsIgnoreCase(data.getHost())) {
            loadCbtUrl(data.toString());
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemBars();
        if (securityManager.isInSplitScreenMode(this)) {
            triggerViolation("split_screen", "Perangkat berada dalam mode Split Screen");
        }
    }

    @Override
    public void onBackPressed() {
        if (isExamActive) {
            showProctorExitPinDialog();
        } else if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            showNormalExitDialog();
        }
    }

    /**
     * Dialog PIN Pengawas jika peserta mencoba keluar saat ujian sedang aktif.
     */
    private void showProctorExitPinDialog() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint("Masukkan PIN Pengawas");
        input.setGravity(Gravity.CENTER);

        new AlertDialog.Builder(this)
            .setTitle("Ujian Sedang Berlangsung!")
            .setMessage("Peserta dilarang keluar dari aplikasi. Masukkan PIN Pengawas untuk membuka kunci keluar:")
            .setView(input)
            .setPositiveButton("Buka Kunci Keluar", (dialog, which) -> {
                String pin = input.getText().toString().trim();
                if (securityManager.getProctorPin().equals(pin)) {
                    setExamActive(false, 0, null);
                    Toast.makeText(MainActivity.this, "Kunci keluar dibuka oleh pengawas.", Toast.LENGTH_SHORT).show();
                    finish();
                } else {
                    Toast.makeText(MainActivity.this, "PIN Pengawas salah!", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Kembali Mengerjakan", null)
            .setCancelable(false)
            .show();
    }

    private void showNormalExitDialog() {
        new AlertDialog.Builder(this)
            .setTitle("Keluar dari Exambro?")
            .setMessage("Apakah Anda yakin ingin menutup aplikasi Exambro CBT?")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Keluar", (dialog, which) -> finish())
            .show();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) {
            webView.saveState(outState);
        }
        super.onSaveInstanceState(outState);
    }
}
