package id.web.panyabungan.cbt.secure;

import android.app.admin.DeviceAdminReceiver;

/**
 * Receiver administrasi perangkat: hanya aktif bila aplikasi diprovisikan
 * sebagai device owner oleh institusi / MDM untuk mode kiosk penuh.
 */
public class CbtDeviceAdminReceiver extends DeviceAdminReceiver {
}
