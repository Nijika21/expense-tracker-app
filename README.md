# Your Money

Aplikasi pencatat keuangan pribadi Android yang **100% lokal (offline-first)**, gelap-only, tanpa backend, tanpa akun cloud, dan terenkripsi di perangkat.

## Fitur Utama

- **Beranda (Home)** — Hero card perkiraan total saldo, ringkasan Masuk/Keluar harian dengan animasi rolling digits, pembaruan otomatis saat pergantian tengah malam, perbandingan transaksi kembar pada kartu ganda, pintasan tambah dompet baru terdeteksi yang langsung membuka Samakan saldo, serta daftar transaksi dikelompokkan rapi (`Non Tunai` otomatis/manual & `Tunai` manual/otomatis).
- **Catat Transaksi** — Input cepat nominal rupiah dengan keyboard numerik native (auto-fokus + placeholder `0`), pilihan dompet, jenis (`Keluar` / `Masuk` / `Pindah Dompet`), biaya admin opsional (non-tunai), wheel tanggal & jam, dan catatan.
- **Detail & Edit Transaksi** — Bottom sheet untuk edit nominal (manual), biaya admin, dompet, waktu, catatan, edit penuh `Pindah Dompet` manual (`Dari`/`Ke`/`Waktu`/`Keterangan`), hapus transaksi (soft delete), pesan error inline saat gagal simpan, serta **gabung transfer manual** antar dompet.
- **Tangkap Notifikasi Otomatis (3-Tier Engine)** — `NotificationListenerService` menangkap notifikasi dari **15 bank & e-wallet** secara lokal termasuk PayPal (dengan zero-OTP guard sebelum SQLite, allowlist O(1) di thread Binder, deduplikasi 2-tier, penanganan notifikasi *dual-cue*, deteksi pindah antar kantong pada Bank Jago/blu/Jenius, pencocokan transfer, dan **pola notifikasi yang dapat diajarkan sendiri** di `Perlu dicek` — termasuk opsi `Pindah` dan biaya admin — serta uji lengkap 15 parser bawaan dan tombol *Proses ulang* di Diagnostik). Detail lengkap di [docs/NOTIFICATION_ENGINE.md](docs/NOTIFICATION_ENGINE.md).
- **Pengingat Tunai Harian (M4)** — Sakelar utama untuk menonaktifkan pengingat harian bagi pengguna non-tunai, alarm harian presisi, layanan foreground dengan getar tahan DND (tes 15 detik berhenti otomatis), antrean hari tertunggak (auto-close >7 hari), tombol tunda bebas duplikasi, perlindungan `Ya, Rp 0` jika sudah ada pengeluaran tunai, serta **tahan getar otomatis** saat membuka aplikasi tertentu (app picker aplikasi terpasang + pencarian).
- **Dompet & Samakan Saldo (M5)** — Daftar perkiraan saldo dompet aktif dengan indikator status sumber otomatis, edit saldo awal, **Kelola dompet** (aktif/arsip dompet otomatis, tambah/ubah/lepas tautan notifikasi, dan hapus permanen dompet kustom tanpa riwayat), tinjau beruntun notifikasi belum terbaca, serta wizard **Samakan saldo** (mencatat `KOREKSI_NAIK` / `KOREKSI_TURUN` terpisah dari Masuk/Keluar).
- **Riwayat, Ringkasan Bulanan & PDF (M6)** — Riwayat multi-periode (`Hari` / `Minggu` / `Bulan`) dengan pencarian real-time, sheet **Filter & Urutkan** (`Terbaru`/`Terlama`/`Terbesar`/`Terkecil`, filter dompet & jenis termasuk `Koreksi`, pill filter aktif), Paging 3, banner awal bulan, halaman **Ringkasan Bulanan** (rata-rata harian, delta bulan lalu, sorotan, penanda PDF perlu diperbarui), serta ekspor & bagikan **laporan PDF A4** (termasuk tanggal transaksi efektif dan catatan) ke `Documents/Your Money/Riwayat/YYYY-MM.pdf`.
- **Kunci PIN, Biometrik & Pemulihan (M7)** — Keypad PIN 6 angka *fire-on-DOWN* instan (`PBKDF2WithHmacSHA256` 120k iterasi + Keystore AES-256-GCM), lockout progresif anti-tamper, sidik jari perangkat keras opt-in (`BIOMETRIC_STRONG` Android 11+), kunci otomatis (`Langsung` / `30 detik` / `1 menit` / `5 menit`), 3 pertanyaan pemulihan wajib saat memasang PIN, reset darurat 2-langkah, serta menu **Lainnya** terpadu.
- **Onboarding Adaptif & Panduan Interaktif (M8)** — Onboarding swipeable (`HorizontalPager`) dengan pilihan dompet & deteksi otomatis aplikasi terpasang, opsi **Gunakan tunai saja**, izin notifikasi & baterai OEM, PIN 6 digit opsional + pemulihan, dan Saldo Awal khusus dompet terpilih, dilengkapi **panduan sorotan interaktif 6 langkah** dengan opsi putar ulang di `Lainnya`.
- **Backup & Pulihkan Terenkripsi (M9)** — Ekspor dan pulihkan file `.ymbackup` terenkripsi sandi (`AES-256-GCM` + `PBKDF2` + AAD header) via Android SAF dengan pratinjau & validasi penuh sebelum menimpa data secara atomik.
- **Kategori & Aturan Merchant Otomatis** — 8 kategori bawaan ditambah opsi kategori kustom, aturan kata kunci merchant lokal yang dijalankan otomatis saat tangkap notifikasi maupun input manual, serta rincian pengeluaran per kategori di Ringkasan Bulanan dan laporan PDF A4.
- **Budget Bulanan & Aman Hari Ini** — Batas pengeluaran bulanan global dan per kategori, dilengkapi ringkasan satu baris "Aman hari ini" langsung di bawah Hero Card Beranda.
- **Talangan / Piutang** — Tandai pengeluaran patungan atau talangan agar dikecualikan dari statistik pengeluaran bulanan sementara saldo dompet tetap akurat. Dilengkapi daftar "Belum lunas", pelunasan otomatis saat transfer balik masuk dengan nominal cocok tunggal, atau pencocokan manual.
- **Backup Otomatis Terjadwal (SAF)** — Pencadangan berkala harian atau mingguan ke folder SAF pilihan dengan rotasi otomatis 5 berkas `.ymbackup` terakhir dan kata sandi khusus terenkripsi di Android Keystore.
- **Dompet Mata Uang Asing & Kurs Manual** — Mendukung PayPal dan mata uang asing lain (`USD`, `EUR`, `SGD`, `MYR`, `GBP`, `AUD`, `JPY`) dengan kurs manual tanpa izin `INTERNET`. Nilai Rupiah transaksi lama tetap terkunci pada kurs saat dicatat, sementara estimasi total saldo Beranda mengikuti kurs terbaru.
- **Ekspor CSV dari Riwayat** — Ekspor `.csv` langsung dari tab **Riwayat** mengikuti filter periode, dompet, jenis, dan pencarian aktif, dilengkapi perlindungan terhadap formula injection spreadsheet.
- **Langganan & Tagihan Rutin** — Catat komitmen bulanan (Wi-Fi, kuota, langganan aplikasi, cicilan) dengan pengingat jatuh tempo H-1/H-0, aksi satu ketuk **Sudah dibayar**, serta pengurangan otomatis pada perhitungan **Aman hari ini**.
- **Dukungan Multi-Kantong (Bank Jago / blu / Jenius)** — Pemindahan antar kantong dalam satu bank dicatat sebagai `Pindah Dompet` (atau diabaikan jika sub-kantong belum dibuat) agar tidak terhitung sebagai pengeluaran, lengkap dengan sub-dompet dan total gabungan per bank tanpa penghitungan ganda.
- **Widget Layar Utama & Quick Settings Tile** — Widget gelap minimalis dengan tombol sembunyi/tampilkan saldo (tersembunyi otomatis saat PIN aktif) dan tombol **Catat Tunai** satu ketuk, ditambah tile Quick Settings untuk mencatat pengeluaran tunai cepat tanpa membuka saldo atau riwayat saat aplikasi terkunci.
- **Navigasi & Design System** — 4 tab swipeable (`HorizontalPager`), bottom nav khusus ikon animasi kustom, raised tactile FAB dengan shortcut long-press, serta aturan desain terkunci di [docs/DESIGN.md](docs/DESIGN.md).
- **Privasi & Keamanan** — Database Room dienkripsi dengan **SQLCipher** (kunci 256-bit dibungkus Android Keystore AES-GCM), `FLAG_SECURE` aktif, proteksi accessibility tree saat layar terkunci, dan notifikasi di luar whitelist tidak pernah disimpan kontennya.

## Aplikasi Bank & E-Wallet yang Didukung (15 Built-in)

Semua 15 aplikasi di bawah tersedia sejak hari pertama (dapat dicari & dipilih saat onboarding maupun di **Kelola dompet**). Aplikasi lain juga dapat ditautkan secara manual dan diajarkan polanya melalui **Perlu dicek**.

| Aplikasi | Jenis | Package ID | Deteksi Otomatis | Status Parser |
| --- | --- | --- | --- | --- |
| **BCA / myBCA** | Bank | `com.bca`, `com.bca.mybca.omni.android` | Ya | Terverifikasi perangkat (`com.bca`) + pola myBCA EN/ID |
| **GoPay / Gojek** | E-wallet | `com.gojek.gopay`, `com.gojek.app` | Ya | Terverifikasi perangkat (`com.gojek.gopay`) + Gojek |
| **OVO** | E-wallet | `ovo.id` | Ya | Terverifikasi perangkat |
| **ShopeePay / Shopee** | E-wallet | `com.shopeepay.id`, `com.shopee.id` | Ya | Terverifikasi perangkat (`com.shopeepay.id`) + sisa saldo |
| **DANA** | E-wallet | `id.dana` | Ya | Pola komunitas (filter promo & QRIS) |
| **Bank Jago** | Bank | `com.jago.digitalBanking` | Ya | Pola komunitas (EN/ID, multi-kantong) |
| **Livin' Mandiri** | Bank | `id.bmri.livin` | Ya | Pola komunitas |
| **BRImo** | Bank | `id.co.bri.brimo` | Ya | Pola komunitas |
| **wondr / BNI Mobile** | Bank | `id.bni.wondr`, `src.com.bni` | Ya | Pola komunitas |
| **SeaBank** | Bank | `id.co.seabank.android`, `id.co.bankbkemobile.digitalbank` | Ya | Pola komunitas |
| **blu by BCA** | Bank | `com.bcadigital.blu` | Ya | Pola komunitas (multi-kantong) |
| **Jenius** | Bank | `com.btpn.dc` | Ya | Pola komunitas (multi-kantong) |
| **BSI Mobile / BYOND** | Bank | `com.bsm.activity2`, `co.id.bankbsi.superapp` | Ya | Pola komunitas |
| **LinkAja** | E-wallet | `com.telkom.mwallet` | Ya | Pola komunitas |
| **PayPal** | E-wallet | `com.paypal.android.p2pmobile` | Ya | Pola komunitas (USD default, kurs manual) |

> Detail arsitektur parser 3-tier, penyaringan privasi, dan kredit repositori referensi (`W-Track`, `qrishook`, `sangu-tracker`, `DaelyCampus`) terdokumentasi di [docs/NOTIFICATION_ENGINE.md](docs/NOTIFICATION_ENGINE.md).

## Roadmap Milestone

- [x] **M0** — Skeleton (Gradle, Hilt, Room + SQLCipher, theme tokens)
- [x] **M1** — Notification Listener + raw capture + Diagnostik
- [x] **M2** — Ledger domain + Beranda + Catat + Transaction Sheet
- [x] **M3** — Parser corpus (BCA, GoPay, OVO, ShopeePay), deduplikasi, transfer matcher
- [x] **M4** — Pengingat tunai harian (alarm, FGS, getar, blacklist app, antrean tertunggak)
- [x] **M5** — Dompet, saldo awal & wizard Samakan saldo
- [x] **M6** — Riwayat lengkap (search/filter/Paging) + Ringkasan bulanan & ekspor PDF
- [x] **M7** — Kunci PIN, biometrik perangkat keras, pemulihan & Pengaturan terpadu
- [x] **M8** — Setup wizard & panduan baterai OEM
- [x] **M9** — Backup / restore terenkripsi (`.ymbackup`) & kesiapan rilis

## Tech Stack

- **Kotlin** + **Jetpack Compose** (Material 3, custom Canvas icons & spring physics)
- **Hilt** (DI), **Navigation Compose**, **Paging 3**, **DataStore Preferences**, **WorkManager**, **Jetpack Glance**
- **Room** + **SQLCipher** (encrypted local SQLite) + **Android Keystore**
- `minSdk = 29` (Android 10+), `targetSdk = 37`

## Build Lokal

```bash
./gradlew assembleDebug
# atau APK rilis terkompresi (R8):
./gradlew assembleRelease
```

Untuk signing rilis produksi, buat file lokal `keystore.properties` (sudah di-gitignore) berisi `storeFile`, `storePassword`, `keyAlias`, dan `keyPassword`.

APK hasil build tersedia di `app/build/outputs/apk/`. Untuk instalasi langsung di HP Android, download APK terbaru dari halaman [Releases](https://github.com/Nijika21/expense-tracker-app/releases).
