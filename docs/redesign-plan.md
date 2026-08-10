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