# BandNav — Navigasi Turn-by-Turn untuk Huawei Band 8 & Band 9

Aplikasi Android (Kotlin + Jetpack Compose) yang mereplikasi alur inti **G Navigation** namun dirancang khusus agar **benar-benar berjalan di Huawei Band 8 dan Huawei Band 9** tanpa memerlukan aplikasi pihak ketiga di dalam jam.

## Kenapa Pendekatan Ini?
Huawei Band 8 & Band 9 tidak memiliki AppGallery dan tidak mendukung instalasi aplikasi custom maupun pengiriman peta mini P2P lewat Huawei Wear Engine. **BandNav** mengatasinya dengan:
- **Peta & routing penuh di HP** (OpenStreetMap `osmdroid` + Nominatim + Overpass + OSRM — gratis tanpa API key).
- **Formatter notifikasi khusus layar 1,47" (194×368 px)** dengan panah arah Unicode tegas, mode **Ringkas** & **Lengkap**.
- **Anti-spam milestone alert** (`500 m`, `200 m`, `50 m`, saat belok `≤ 30 m`, reroute, tiba) sehingga Band 8/9 hanya bergetar pada momen penting.
- **Bridge opsional Google Maps / Petal Maps / Waze** (`NotificationListenerService`) dan **panggilan masuk** (WhatsApp, Telegram, Messenger, Viber, Zalo).
- **Panduan suara TTS Bahasa Indonesia** dan **Mode Simulasi Rute** bawaan (Monas → Bundaran HI) untuk menguji Band 8/9 langsung di dalam ruangan.

## Cara Pakai di HP Android + Huawei Band 8 / 9
1. Pasang APK hasil build (`app/build/outputs/apk/debug/app-debug.apk`).
2. Pastikan **Huawei Band 8/9** sudah terhubung di aplikasi **Huawei Health**.
3. Di **Huawei Health** → **Perangkat** → pilih **Huawei Band 8/9** → **Notifikasi** → aktifkan **BandNav**.
4. Buka **BandNav** → tab **Pengaturan** → lengkapi izin **Lokasi**, **Notifikasi**, dan **Bebas Pembatasan Baterai**.
5. Buka tab **Band 8/9** → tekan **Kirim Notifikasi Tes ke Band 8/9** atau **Jalankan Simulasi Rute** untuk memastikan getar & teks muncul rapi di pergelangan tangan.

## Perintah Build & Verifikasi
```bash
gradle testDebugUnitTest assembleDebug lintDebug
```
