# CBT Secure Android Wrapper

Aplikasi Android native ringan untuk membuka CBT dalam `WebView` yang dibatasi.

## Perlindungan yang diberikan

- `FLAG_SECURE`: Android memblokir screenshot dan perekaman layar ketika aplikasi terbuka.
- Fullscreen immersive: system bar disembunyikan saat fokus kembali.
- Navigasi hanya boleh ke host CBT yang ditentukan.
- **LockTask/kiosk mode** aktif otomatis bila perangkat telah diprovisikan sebagai **device owner**. Pada mode ini Android dapat membatasi recent apps, home, dan multi-window/split-screen.

> `FLAG_SECURE` berlaku pada Android. Tidak dapat mencegah foto yang diambil memakai perangkat lain. Web browser/PWA tidak bisa menerapkan proteksi ini sendiri.

## Konfigurasi wajib

Sebelum build, edit dua nilai di `app/src/main/java/id/web/panyabungan/cbt/secure/MainActivity.kt`:

```java
private static final String ALLOWED_HOST = "cbt.panyabungan.web.id";
private static final String START_URL = "https://" + ALLOWED_HOST + "/";
```

Gunakan domain produksi HTTPS yang sama dengan aplikasi CBT. Semua tautan menuju domain lain akan diblokir oleh wrapper.

## Build APK

1. Buka folder `android-cbt-wrapper` melalui **Android Studio** (JDK 17 dan Android SDK API 35).
2. Tunggu Gradle melakukan sync.
3. Untuk pengujian pilih **Build > Build APK(s)**.
4. Untuk distribusi resmi pilih **Build > Generate Signed Bundle / APK**, lalu gunakan keystore organisasi.

APK debug berada di:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Kiosk mode (disarankan untuk ujian resmi)

Agar LockTask benar-benar mencegah split-screen/recent apps, perangkat harus menjadi dedicated device (device owner). Ini hanya bisa dilakukan pada perangkat baru / sesudah factory reset dan sebaiknya dikelola oleh admin TI/MDM.

Contoh provisioning ADB **pada perangkat yang sudah factory reset**:

```bash
adb shell dpm set-device-owner id.web.panyabungan.cbt.secure/.CbtDeviceAdminReceiver
```

Project ini belum menyertakan `DeviceAdminReceiver` karena provisioning organisasi berbeda-beda. Untuk produksi, gunakan Android Enterprise/MDM untuk menetapkan aplikasi sebagai kiosk/allowlist dan device owner. Setelah diprovisikan, implementasikan receiver serta policy allowlist sesuai MDM yang dipakai.

Tanpa device owner, aplikasi tetap memblokir screenshot/rekam layar melalui `FLAG_SECURE`, tetapi Android tidak mengizinkan aplikasi biasa memblokir tombol Home, recent apps, atau split-screen secara mutlak.
