# Exambro CBT Android (Fase 2 Native Client)

Aplikasi Kiosk Klien Android Resmi untuk CBT Panyabungan (`cbt.panyabungan.web.id`).

Dirancang khusus untuk mengamankan jalannya ujian pada perangkat smartphone peserta, memblokir browser umum, serta mendeteksi dan mencegah kecurangan multi-window (*split screen*) dan aplikasi mengambang (*floating app / floating calculator / chat bubbles*).

---

## Fitur & Lapisan Keamanan

1. **Cryptographic Handshake (HMAC-SHA256)**
   - Setiap request ke server CBT diverifikasi menggunakan signature `HMAC-SHA256(timestamp + nonce + device_id, SECRET_KEY)`.
   - Menggagalkan upaya pemalsuan User-Agent di Google Chrome Android atau browser pihak ketiga lainnya.
2. **Anti Split-Screen OS Detection**
   - Mendeteksi saat pengguna mencoba membagi layar ponsel (`onMultiWindowModeChanged` & `isInMultiWindowMode`).
   - Sinyal pelanggaran `split_screen` otomatis dikirim ke server CBT dan dihitung sebagai pelanggaran ujian.
3. **Anti Floating Window & Overlay Detection**
   - Mendeteksi hilangnya fokus jendela aplikasi (`onWindowFocusChanged`) ketika ada aplikasi floating (seperti kalkulator mengambang, bot AI, atau chat bubble) yang muncul di atas layar ujian.
   - Sinyal pelanggaran `floating_app` langsung dikirim via bridge `window.onExambroViolation`.
4. **FLAG_SECURE (Blokir Screenshot & Screen Recording)**
   - Sistem Android otomatis menghitamkan layar saat ada upaya screenshot maupun screen recording dari aplikasi perekam layar.
5. **App Pinning / Lock Task Mode**
   - Mengunci layar aplikasi saat sesi ujian dimulai sehingga tombol Home dan Recent Apps tidak dapat digunakan peserta untuk berpindah aplikasi.
6. **Proctor Exit PIN**
   - Peserta tidak dapat menutup atau keluar dari aplikasi ketika ujian sedang aktif.
   - Tombol kembali (*Back button*) akan meminta **PIN Pengawas** (default: `1234`).
7. **Kamera QR Code Scanner Mandiri**
   - Menggunakan CameraX & ZXing untuk memindai QR Code ujian langsung dari kertas ujian, layar pengawas, atau halaman landing CBT.
8. **Deep Link Intent**
   - Mendukung schema `cbt://open?url=...` dan link web resmi `https://cbt.panyabungan.web.id/` untuk langsung membuka ujian di aplikasi Exambro.
9. **Single Host Whitelisting**
   - Membatasi navigasi hanya ke domain resmi CBT (`cbt.panyabungan.web.id`). Akses ke situs web luar diblokir secara mutlak.

---

## Struktur Kode Sumber

```text
android-cbt-wrapper/
├── app/
│   ├── build.gradle.kts                   # Konfigurasi dependensi (CameraX, ZXing, Material)
│   └── src/main/
│       ├── AndroidManifest.xml             # Permission, deep linking, & activity declaration
│       ├── java/id/web/panyabungan/cbt/secure/
│       │   ├── MainActivity.java           # Activity utama (WebView, Kiosk, Listener Pelanggaran)
│       │   ├── ExambroSecurityManager.java # Logic HMAC SHA256, Device ID, Proctor PIN, Root check
│       │   ├── ExambroJsInterface.java     # Bridge JavaScript window.ExambroAndroid
│       │   ├── QrScanActivity.java         # Scanner QR Code kamera bawaan
│       │   └── CbtDeviceAdminReceiver.java # Device owner / kiosk admin receiver
│       └── res/
│           ├── values/styles.xml           # Tema Material Light NoActionBar
│           └── xml/device_admin.xml        # Konfigurasi Device Admin Kiosk
```

---

## Cara Build APK

### 1. Prasyarat
- **Android Studio** (Koala / Ladybug / Meerkat atau versi terbaru)
- **JDK 17**
- **Android SDK API 35**

### 2. Membuka & Build Proyek
1. Buka folder `android-cbt-wrapper` di Android Studio.
2. Tunggu proses sync Gradle selesai.
3. Untuk build APK pengujian (Debug):
   - Klik menu **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
   - Lokasi berkas hasil build:
     ```text
     app/build/outputs/apk/debug/app-debug.apk
     ```
4. Untuk build APK rilis sekolah (Release):
   - Klik menu **Build > Generate Signed Bundle / APK**.
   - Pilih **APK** dan gunakan keystore resmi sekolah.
   - Salin berkas APK hasil rilis ke direktori server Laravel:
     ```bash
     cp app-release.apk /www/wwwroot/cbt.panyabungan.web.id/public/downloads/exambro.apk
     ```

---

## Mode Kiosk Penuh (Device Owner / Opsional)
Pada perangkat sekolah (tablet/ponsel inventaris), aplikasi dapat dijadikan **Device Owner** untuk penguncian 100% tanpa dialog:

```bash
adb shell dpm set-device-owner id.web.panyabungan.cbt.secure/.CbtDeviceAdminReceiver
```
