# Your Money

Aplikasi pencatat keuangan pribadi Android yang **100% lokal (offline-first)**, gelap-only, tanpa backend, tanpa akun cloud, dan terenkripsi di perangkat.

## Fitur di `v0.2.0-alpha`

- **Beranda (Home)** — Hero card perkiraan total saldo, ringkasan Masuk/Keluar harian dengan animasi rolling digits, dan daftar transaksi dikelompokkan rapi (`Non Tunai` otomatis/manual & `Tunai` manual/otomatis).
- **Catat Transaksi** — Input cepat nominal rupiah dengan keyboard numerik native, pilihan dompet, jenis (`Keluar` / `Masuk` / `Pindah Dompet`), biaya admin opsional (non-tunai), wheel tanggal & jam, dan catatan.
- **Detail & Edit Transaksi** — Bottom sheet untuk edit nominal (manual), biaya admin, dompet, waktu, catatan, hapus transaksi (soft delete), serta **gabung transfer manual** antar dompet.
- **Tangkap Notifikasi Otomatis** — `NotificationListenerService` menangkap notifikasi transaksi dari **BCA, GoPay, OVO, dan ShopeePay**, lalu menjalankan deduplikasi 2-tier dan pencocokan transfer antar dompet secara otomatis.
- **Pengingat Tunai Harian (M4)** — Alarm harian presisi, layanan foreground dengan getar tahan DND, antrean hari tertunggak (auto-close >7 hari), tombol tunda (snooze), serta **tahan getar otomatis** saat membuka aplikasi tertentu (app picker aplikasi terpasang + pencarian).
- **Dompet & Samakan Saldo (M5)** — Daftar perkiraan saldo tiap dompet dengan indikator status sumber otomatis, edit saldo awal, dan wizard **Samakan saldo** (mencatat `KOREKSI_NAIK` / `KOREKSI_TURUN` terpisah dari Masuk/Keluar).
- **Navigasi & Design System** — 4 tab swipeable (`HorizontalPager`), bottom nav khusus ikon animasi kustom, raised tactile FAB dengan shortcut long-press, serta aturan desain terkunci di [docs/DESIGN.md](docs/DESIGN.md).
- **Privasi & Keamanan** — Database Room dienkripsi dengan **SQLCipher** (kunci 256-bit dibungkus Android Keystore AES-GCM), `FLAG_SECURE` aktif, dan notifikasi di luar whitelist tidak pernah disimpan kontennya.

## Roadmap Milestone

- [x] **M0** — Skeleton (Gradle, Hilt, Room + SQLCipher, theme tokens)
- [x] **M1** — Notification Listener + raw capture + Diagnostik
- [x] **M2** — Ledger domain + Beranda + Catat + Transaction Sheet
- [x] **M3** — Parser corpus (BCA, GoPay, OVO, ShopeePay), deduplikasi, transfer matcher
- [x] **M4** — Pengingat tunai harian (alarm, FGS, getar, blacklist app, antrean tertunggak)
- [x] **M5** — Dompet, saldo awal & wizard Samakan saldo
- [ ] **M6** — Riwayat lengkap (search/filter/Paging) + Ringkasan bulanan & ekspor PDF
- [ ] **M7** — Kunci PIN & Pengaturan lanjutan
- [ ] **M8** — Setup wizard
- [ ] **M9** — Backup / restore terenkripsi & rilis stabil

## Tech Stack

- **Kotlin** + **Jetpack Compose** (Material 3, custom Canvas icons & spring physics)
- **Hilt** (DI), **Navigation Compose**, **DataStore Preferences**
- **Room** + **SQLCipher** (encrypted local SQLite)
- `minSdk = 29` (Android 10+), `targetSdk = 37`

## Build Lokal

```bash
./gradlew assembleDebug
# atau APK rilis terkompresi (R8):
./gradlew assembleRelease
```

APK hasil build tersedia di `app/build/outputs/apk/`. Untuk instalasi langsung di HP Android, download APK terbaru dari halaman [Releases](https://github.com/Nijika21/expense-tracker-app/releases).
