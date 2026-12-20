# Presensi Desa Mojokerto — APK Android Universal (Perbup No. 23/2023 + Layanan Mandiri)

1 file APK yang dapat dipakai untuk seluruh 240+ desa OpenSID di Kabupaten Mojokerto:
- **Mode Perangkat Desa**: otomatis membuka `https://<domain-desa>/absensi_app` (GPS Native Android + Kamera Selfie Depan Native + Pengajuan Izin/Cuti/DL/Pemberitahuan + Riwayat).
- **Mode Layanan Mandiri Warga**: otomatis membuka `https://<domain-desa>/layanan-mandiri` (siap untuk pengembangan layanan warga fase berikutnya tanpa ganti APK!).

## 2 Cara Mendapatkan File `.apk` Siap Instal
1. **Tanpa Instal Android Studio (Gratis via GitHub Actions — 2 Menit)**:
   - Buat repository GitHub baru, unggah seluruh isi folder `PresensiDesa-Android` ini.
   - Buka tab **Actions** → klik **Build APK Presensi Desa Mojokerto** → **Run workflow**.
   - Unduh file `PresensiDesa-Mojokerto-APK.zip` di bagian **Artifacts** → di dalamnya ada `app-debug.apk` siap instal di HP Android!
2. **Lewat Android Studio (Lokal)**:
   - Buka folder `PresensiDesa-Android` di Android Studio.
   - Klik menu **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

## Tanpa APK Juga Langsung Jalan! (PWA Instan)
Perangkat desa cukup buka `https://<domain-desa>/absensi_app` lewat Google Chrome di HP Android → klik banner **"Pasang ke Layar Utama"** → langsung terpasang ikon aplikasi berlogo desa di layar HP!
