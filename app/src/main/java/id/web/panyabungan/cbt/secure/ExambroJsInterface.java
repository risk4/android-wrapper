package id.web.panyabungan.cbt.secure;

import android.webkit.JavascriptInterface;

/**
 * JavaScript Interface yang diinjeksikan ke WebView dengan nama `ExambroAndroid`.
 *
 * Menghubungkan script frontend Laravel CBT (`session.blade.php`) dengan fungsi
 * native Android (seperti penguncian layar, status ujian, dan notifikasi pelanggaran).
 */
public class ExambroJsInterface {
    private final MainActivity activity;
    private final ExambroSecurityManager securityManager;

    public ExambroJsInterface(MainActivity activity, ExambroSecurityManager securityManager) {
        this.activity = activity;
        this.securityManager = securityManager;
    }

    @JavascriptInterface
    public boolean isExambro() {
        return true;
    }

    @JavascriptInterface
    public String getVersion() {
        return "1.0.0";
    }

    @JavascriptInterface
    public String getDeviceId() {
        return securityManager.getDeviceId();
    }

    /**
     * Dipanggil oleh script CBT saat halaman ujian dimulai.
     * Mengaktifkan proteksi ketat (kunci tombol keluar & minta LockTask / Pinning).
     */
    @JavascriptInterface
    public void initExam(int examId, String examTitle) {
        activity.runOnUiThread(() -> activity.setExamActive(true, examId, examTitle));
    }

    /**
     * Dipanggil oleh script CBT saat ujian telah selesai dikumpulkan.
     * Melepas proteksi ketat sehingga peserta diizinkan keluar aplikasi.
     */
    @JavascriptInterface
    public void onExamFinished() {
        activity.runOnUiThread(() -> activity.setExamActive(false, 0, null));
    }

    /**
     * Minta sistem Android mengunci layar aplikasi (App Pinning / Lock Task).
     */
    @JavascriptInterface
    public void requestLockTask() {
        activity.runOnUiThread(activity::startAppPinning);
    }
}
