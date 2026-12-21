# Notification Engine Architecture

Your Money memproses notifikasi transaksi **100% lokal di perangkat** tanpa izin `INTERNET`.

## 1. Privasi & Penyaringan Awal (Sebelum SQLite)

1. **Binder-thread Allowlist (`AllowlistCache`)**: `TxNotificationListenerService` hanya meneruskan paket aplikasi yang aktif di dompet pengguna (atau ditautkan secara manual). Notifikasi chat/sosial ditolak di memori dalam O(1) tanpa menulis ke SQLCipher.
2. **Android Group Summary Guard**: Notifikasi dengan `Notification.FLAG_GROUP_SUMMARY` dilewati agar ringkasan grup tidak menyebabkan catatan ganda.
3. **Zero-OTP Guard (`SensitiveContentGuard`)**: Notifikasi yang mengandung kode OTP, PIN, CVV, atau peringatan login dibuang sebelum menyentuh database lokal.
4. **Failed-Attempt Veto**: Notifikasi gagal bayar / saldo tidak cukup ditolak sebelum dicatat.

## 2. Arsitektur Parser 3-Tier

| Tier | Komponen | Cara Kerja |
| --- | --- | --- |
| **Tier 1** | 15 Built-in Parsers (`ParserRegistry`) | Parser khusus untuk 15 bank & e-wallet (termasuk PayPal). Mendukung format Bahasa Indonesia & Inggris, penyaringan promo, serta ekstraksi `reportedBalance` (saldo dari notifikasi). |
| **Tier 2** | Template Engine (`NotificationTemplateEngine`) | Jika format bank berubah atau pengguna menautkan aplikasi baru, pengguna dapat mengajarkan pola melalui **`Perlu dicek` → `Ingat pola notifikasi ini`**. Hanya menerima placeholder aman (`{NOMINAL}`, `{KETERANGAN}`, `{ABAIKAN}`) yang di-compile lewat `Regex.escape` (bebas ReDoS). |
| **Tier 3** | Generic Fallback (`GenericFallbackExtractor`) | Menyiapkan draf nominal, arah (`Keluar`/`Masuk`), dan keterangan untuk notifikasi `UNRECOGNIZED` agar konfirmasi di **`Perlu dicek`** cukup 1 ketuk. |

## 3. Kesehatan Layanan & Diagnostik

- **Heartbeat & Gap Detection (`CaptureHealthRepository`)**: Mencatat heartbeat setiap 15 menit saat listener terhubung. Jika layanan terputus atau berhenti >3 jam, kartu pengingat muncul di tab **Dompet** agar pengguna dapat menyamakan saldo.
- **Berbagi Sampel Aman (`PayloadRedactor`)**: Di layar **Diagnostik**, tombol **Salin sampel aman** menyensor email, nomor HP, nomor rekening/kartu, dan kode OTP sebelum disalin ke clipboard.

## 4. Referensi & Kredit Open-Source

Pola notifikasi komunitas dan praktik keamanan listener terinspirasi dari proyek open-source berikut:

- **[Adomancer/W-Track](https://github.com/Adomancer/W-Track)** — Pola notifikasi myBCA (EN/ID), Bank Jago (filter Main Pocket vs Sub-Pocket/GoPay Tabungan), DANA, SeaBank, blu, dan penyaringan OTP/login.
- **[suriyadi15/qrishook](https://github.com/suriyadi15/qrishook)** — Referensi paket & struktur notifikasi QRIS/e-wallet Indonesia (DANA, OVO, GoPay, ShopeePay, BRImo, Livin' Mandiri, wondr/BNI).
- **[AvanyRyuqi/sangu-tracker](https://github.com/AvanyRyuqi/sangu-tracker)** — Pola ekstraksi nominal & keterangan transaksi perbankan lokal.
- **[justindaeli/DaelyCampus](https://github.com/justindaeli/DaelyCampus)** — Referensi variasi notifikasi e-wallet dan bank digital Indonesia.
