
# Redesign plan — Home, Catat, Dompet

Scope confirmed by the account holder (2026-08-10): **Home + Catat + Dompet** rebuilt 100%
from scratch against `docs/design-handoff/Your Money App.dc.html`. Real gear icon stays
(§6 item 9). `BottomNav.kt`/`NavGraph.kt`/`NavIcons.kt` untouched — the design's 3-tab nav
is cancelled (§6 item 27). Branch: **`redesign/ui-100`** off `main` (`a9d0ce5`).

That branch is now `2c9c4f1` (the exact-token export landed). Rebase intent unchanged.

---

## 1. Setup (one commit)

1. `git checkout -b redesign/ui-100`, based at `2c9c4f1`.
2. Bundle **Plus Jakarta Sans** variable `.ttf` (OFL, google/fonts) into
   `app/src/main/res/font/`; flip `AppFontFamily` in `Type.kt:18` to use it.
   If the fetch fails: **stop and report**, do not silently fall back to system sans.
3. **Proportional fidelity**: wrap the app in a `LocalDensity` overridden by
   `screenWidthDp / 390f`, so design px render at their exact visual weight on any device.
4. Token work (not UI, shared):
   - `Color.kt` — add missing oklch→sRGB tones (source-oklch in comment):
     otomatis pill `28% 0.06 155` / `78% 0.13 155`; manual pill `30% 0.07 60` /
     `84% 0.13 60`; Non-Tunai hint `24% 0.05 60` / `88% 0.11 60`; Catat minitrack
     `18% 0.018 265`; Tunai dot `80% 0.15 75`.
   - `Type.kt` — full ladder: 40/800 hero (`-0.03em`), 46/800 Catat nominal, 26/800
     title, 19/700 stats, 15.5/700 buttons, 15/700 row amounts, 14 form labels,
     13.5 segments, 12.5 captions, 11/11.5 uppercase headers with `.06–.08em` tracking.
   - `Shapes.kt` — list card 22, wallet card 24, lime CTA 18, segment track 16 / pill 12,
     minitrack 14.
   - `Dimens.kt` — `screenPadding` → 22.
   - Mix into `LocalYourMoneyShapes`/`LocalYourMoneyDimens`.

## 2. Home (design 01)

Rewrite `HomeScreen.kt` against 01:

- `Perkiraan total` header (uppercase 11, tracking) + gear icon (kept).
- Hero `Rp 3.515.000`, 40/800.
- Masuk / Keluar stat cards, 19/700.
- Group separation into two card groups:
  - **Online · otomatis** (lime/green dot + content pill) — the BCA/GoPay/OVO/ShopeePay rows.
  - **Tunai · manual** (amber pill) — Tunai rows.
- `+ Catat tunai` lime button in Home content (design), alongside the kept FAB.
- Pindah rows render muted gray (retire the `pindah` blue).
- Dup-unconfirm/unmatched/empty sections restyled to the new row grammar, same behaviour.

## 3. Catat (design 02 / 02b)

Rewrite `CatatScreen.kt` against 02/02b:

- `Tutup` / `Catat` 14px header row.
- Tunai / Non-Tunai segment track (16r track, 12r pill); Non-Tunai shows the amber hint.
- Nominal as **bare digits + 150×2px lime underline** (no `Rp`), 46/800.
- Details card 20r: Keluar/Masuk minitrack, Dompet row (Non-Tunai only), Jam row,
  Keterangan row.
- `Simpan` button; `Saldo Tunai jadi ≈ …` caption under it (Tunai tab).
- Keypad rebuilt in the design dialect.
- Pindah stays UI-hidden (item 25 — the manual Pindah route on Home's unmatched nudge
  must still work; keep the Pindah save path reachable via that route, just not as a tab).

## 4. Dompet (design 07)

Rewrite `DompetScreen.kt` against 07:

- Drop the Total hero card.
- Wallet card 24r, 8px colored dots, status sublabels (`masuk & keluar aktif` /
  `notif transaksi aktif` / `selalu manual`), `≈` balance 15/700.
- `Samakan saldo sekarang` action row.
- **Pengingat** group (toggles render off — honest state) and **File** group
  (Backup renders "Belum pernah") — these decorate the current tab without pulling in
  M4/M6/M9 scope.

## 5. Shared components (one commit)

Restyle `Common.kt`/`Rows.kt` primitives (CardGroup, SectionHeader, TxRow, buttons,
pills) into the new grammar so Home/Catat/Dompet read as one system. Formatters stay
pinned (`Formatters.kt`, id-ID locals — design strings matched as formats, not literals).

## 6. Verification (per screen, commit as each lands)

1. `:app:compileDebugKotlin` — zero warnings (rule 6).
2. `:app:testDebugUnitTest --offline` — 135 green, 0 failures.
3. Emulator (`yourmoney_test`, `-no-window … swiftshader_indirect`) install +
   `uiautomator dump` + 1–2 `screencap` per screen, compared against the design; nav
   roam across all 5 slots to confirm FAB/nav unaffected.
4. Real device pass (serial `115413745D006029`).
5. No push — ask first (rule 8).

---

## Deferred / flagged

- **Riwayat** styling is M6 scope — not part of this pass.
- Design Reconcile is a 5-step wizard vs the built per-wallet sheet — flagged, not
  decided here.
- Dompet 07 shows reminder default **21:00**; design screens 05/10/14 say **20:00** —
  contradiction belongs to M4, flagged.

## Post-redesign order

M4 (reminders) → M6 (Riwayat + PDF) → M7 (PIN) → M8 (setup) → M9 (backup).

---

## 8. UX/UI Refinements & Future Logs

Feedback session 2026-08-10 (account holder). Runs after §1–§6 as a dedicated
follow-up; Button/nav shell unchanged. Branch continues `redesign/ui-100`.
**Account-holder decisions already locked** (§8.3 storage/figures, section split,
picker shape, dirty-dismiss handling) — do not re-ask.

### 8.1 Catat — exit transition, keypad gap, IME

- **Exit desync.** `NavHost` transitions are already `None`, so the "form first,
  keypad a beat later" is the IME, not the nav: the Keterangan field disposes on
  pop, the keyboard closes *after*, and `imePadding` reflows Keypad+Simpan upward
  as it goes. Fix: `LocalSoftwareKeyboardController.hide()` before `onBatal()`,
  before the post-save pop, and in a `DisposableEffect` `onDispose` (covers the
  system back). Keypad stays hidden through the pop (`mengetik` stays true).
- **Keypad gap.** Bottom keypad row (`000`/`0`/`⌫`) sits flush against the Simpan
  bar. Add a spacer (≈ `gapM`) between `Keypad` and `BottomActionBar`.
- **IME covers Keterangan.** Root `imePadding` lifts Simpan correctly, but
  `verticalScroll` never brings the focused field above the keyboard. Replace the
  scrollable `Column` with a `LazyColumn` (built-in bring-into-view), identical
  items/callbacks.

### 8.2 Wheel date/time picker (replaces the Material3 dialogs)

- One modal sheet instead of the `DatePickerDialog`→`TimePickerDialog` chain:
  **Jam → Menit** snap wheels (`LazyColumn` + `snapFlingBehavior`) shown first,
  **Tanggal/Bulan/Tahun** wheels beneath — time-first, single integrated form,
  one `Pilih` confirms both. "Otomatis" time reset preserved (`null`).
- `DateTimePickers.kt`'s theme-scoping trick carries over to the sheet.

### 8.3 Relative-date badges & visibility (schema 3)

- **Schema 3 (MIGRATION_2_3):** one nullable `tanggalTransaksi` (epoch day) on
  `transaction`. Back up + verify before migrating (same procedure as schema 2).
- **Catat save semantics:**
  - Past date: `waktu` = **today** (counts today, shows today, drops off Home on
    the next rollover automatically); `tanggalTransaksi` = chosen day.
  - Future date: `waktu` = **true date** (counts its own day, persists on Home);
    `tanggalTransaksi` = null.
  - Today: as now; no badge.
- **Home visibility:** today-window rows + MANUAL (`Sumber.MANUAL`) rows dated in
  the future, whose badge counts down live (`besok` → `3 hari lagi` → …); badge
  removed once the date is today; row leaves Home the day after its date passes.
  Past-dated rows appear on the day they're logged, then roll off. Badge derives:
  `tanggalTransaksi` vs today for past labels (`kemarin`, `2 hari yang lalu`), day
  difference vs today for future labels.
- **Sections split by wallet type** (Non-Tunai = BCA/GoPay/OVO/ShopeePay even when
  hand-logged; Tunai = Tunai wallet only). Section pills stay.
- **Row badges (yellow):** hand-logged non-tunai rows get `manual`;
  `diedit` when `editedAt != null`; relative date when off-day. Meta line wraps to
  fit them (relax the "two lines, never three" rule for the chip row); nothing
  clipped. Yellow = reuse the amber pill tokens (or a dedicated chip token).
- **Figures (decision):** past-dated entries count in **today's** Masuk/Keluar;
  future entries count in their **own** day's. Wallet balances unaffected.

### 8.4 Edit sheet — dirty-state button morphing

- Manual rows: **Catatan, Dompet, Waktu** all editable. Auto rows: note-only
  (wallet/waktu stay read-only), button stays "Hapus Transaksi".
- Dirty = draft ≠ DB snapshot across catatan/walletId/waktu. Default button
  **"Hapus Transaksi"** morphs to **"Simpan Perubahan"** on edit; reverting to the
  exact original morphs back.
- New repo write `updateUserEdits(id, walletId?, waktu?, catatan?)` — column-scoped,
  stamps `editedAt`, guarded on `deletedAt IS NULL`. Sheet gains a wallet picker
  and the §8.2 wheel for Waktu.
- **Dirty dismiss:** closing while dirty asks **"Simpan perubahan ini?"** →
  **Ya, simpan** (commit) / **Buang perubahan** (danger) / tapping outside =
  **Edit kembali**. The discard path confirms first — **"Yakin ingin membuang
  perubahan ini?"** → **Ya, buang** (danger) / **Batal** (back to editing) — so
  a stray tap can never throw edits away. Clean close when not dirty.
- Catatan/Keterangan input already exists in the Catat form — nothing to add.

### 8.5 Global polish

- Roam all screens (Home/Catat/Dompet/sheets) — no clipped cards, tables, fields.
- Title-case sweep of every user-facing string: `Hapus transaksi` → `Hapus
  Transaksi`, `Simpan perubahan` → `Simpan Perubahan`, and any others.

### 8.6 Verification

Per step: `:app:compileDebugKotlin` zero-warning, `:app:testDebugUnitTest
--offline` green (new cases: badge derivation, save semantics, dirty morph,
`updateUserEdits`), emulator (`yourmoney_test`) + real device walk, schema-3
migration on real data, no push without asking (rule 8).