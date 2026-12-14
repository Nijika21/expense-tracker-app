# Your Money — Design System Laws (`DESIGN.md`)

Authoritative visual, spatial, typographic, motion, icon, and microcopy specification for **Your Money** (dark-only native Android personal finance app).

---

## 1. Non-Negotiable Laws

1. **One Scale (Strict 4dp Grid):** Every spacing, padding, gap, and component metric is a multiple of `4.dp` (`4, 8, 12, 16, 20, 24, 32, 48, 56`). The sole exception is `hairline = 1.dp`. Zero off-grid magic literals (`5, 7, 9, 10, 11, 14, 18, 22, 26` dp).
2. **3 Size Max (Per Screen):** Global type scale uses **4 integer sizes (`12 / 16 / 24 / 40` sp)**. `40.sp` (Hero) and `24.sp` (Title) are mutually exclusive per screen, guaranteeing **at most 3 distinct font sizes** on every screen. Visual hierarchy is carried by weight (`W400/W500/W600/W700/W800`), color contrast, case, and `tnum`.
3. **Group Close (Law of Proximity — 3:1 Ratio):**
   `intra-group (8dp) < sibling (12dp) < container padding (16dp) < inter-section (24dp)`.
   `SectionHeader` sits `8dp` above its card; distinct sections separate by `24dp`; sub-groups (`manual` / `otomatis`) sit `16dp` below their sibling card and `8dp` above their own card.
4. **Big Pad Text:** Text never crowds borders or edges.
   - Buttons (`Primary`, `Secondary`, `Danger`): `16dp` horizontal, `12dp` vertical text padding.
   - Cards & inputs: `16dp` padding.
   - Sheet picker rows & interactive rows: `12dp` horizontal, `12dp` vertical padding inside the press surface.
   - Chips / badges: minimum `12dp` horizontal, `4dp` vertical (`16h / 8v` when interactive).
   - Standard row minimum height: `56dp`. Hard touch target floor: `48dp`.
5. **Concentric Radius (`R_inner = max(0, R_outer - padding)`):**
   - `sheet` (`28.dp` top) / `dialog` (`28.dp` all 4 corners) − `16.dp` pad → **`12.dp`** (`controlCompact`) inner fields, rows, and buttons.
   - `card` (`24.dp`) − `0.dp` pad → **`24.dp`** (`cardTop`/`cardBottom`) flush rows.
   - `card` (`24.dp`) − `12.dp` pad → **`12.dp`** (`controlCompact`) embedded controls (`Minitrack`, `DuplicateRow` buttons).
   - `Minitrack` (`12.dp`) − `4.dp` pad → **`8.dp`** (`pillInner`) active sliding thumb.
   - `SegmentedControl` (`16.dp`) − `4.dp` pad → **`12.dp`** (`controlCompact`) active sliding thumb.
   - Standalone CTAs / standalone inputs: **`16.dp`** (`control`).
   - Chips / pills / dots / FAB: **`CircleShape`**.
6. **Tonal Surface Hierarchy (No Box-in-Box):** Dark-only palette (`#0C0F17` canvas → `#10141C` surface → `#161B23` card → `#292E38` cardElevated). `CardGroup` defaults to `bordered = false` on canvas — luminance separates cards without perimeter box borders. `1dp` `#22262F` hairlines belong strictly inside cards (`RowDivider`), on inputs over `surface`, and beneath docked collapsing headers.
7. **Clamped Proportional Scaling:** Density scales by `(min(screenWidthDp, screenHeightDp) / 390f).coerceIn(1.0f, 1.12f)` — prevents landscape blowup and guarantees `48dp` touch targets never shrink on `360dp` phones.
8. **Unified `24u` Custom Vector Icons:** Every icon lives in `ui/icons/` on a `24×24` optical grid (`20u` live area, `1.9dp` round stroke, `StrokeCap.Round`, `StrokeJoin.Round`). Zero unicode arrow/check hacks (`←`, `→`, `✓`, `+`, `−`), zero per-frame `Path` allocations on static icons.
9. **Icon-Only Animated Bottom Nav (`56dp`) + Swipe Tabs:** 4 tabs (`Home`, `Riwayat`, `Dompet`, `Lainnya`) inside a single `HorizontalPager` (`Destination.MAIN`), synced bidirectionally with an overlay `56dp` icon-only bar with custom spring-animated Canvas icons and a continuous pager-tracked lime indicator.
10. **FAB Tactile Tap + Long-Press Shortcuts:** Raised center `+` FAB preserves `4dp` tactile push-down on tap (`<300ms`) → Catat Tunai Keluar. Long-press (`≥300ms`) triggers `LONG_PRESS` haptic, morphs `+ → ×`, and opens a unified `24dp` elevated popup card (`248dp` wide, `RowDivider` rows, left-aligned icon column) with 4 drag-or-tap shortcuts (`Non-tunai`, `Uang masuk`, `Samakan saldo`, `Jawab pengingat`) in the same window.
11. **Collapsing Big Title on Scroll:** Every scrollable top-level and sub-screen uses `CollapsingScreenScaffold` — large title smoothly shrinks/recedes and docks into a `52dp` top bar with a scroll-faded `1dp` hairline. On Home, scrolling docks the compact `totalSaldo` balance cleanly in the top bar.
12. **Asymmetric Keycap Physics + Odometer Numbers + Semantic Haptics:**
    - `TactileSurface`: `85ms` deliberate press-down onto `4dp` ledge, smooth spring rebound (`dampingRatio = 0.62f, stiffness = 340f`), fixed height when disabled.
    - `RollingMoneyText`: Right-aligned per-digit vertical rolling on Home hero & Masuk/Keluar (`tnum` zero-jitter, skipped on cold start).
    - `YourMoneyHaptics`: `tabTick`, `wheelTick`, `buttonPress`, `confirm`, `reject`, `longPress` respecting system touch-feedback settings.
13. **Quiet, Confident Indonesian Microcopy:**
    - Zero defensive footnotes, zero dev jargon (`M3`, `listener`, `doze`, `blacklist`, `packageName`), zero word spam (`ubah`, `Buka`, `dipakai`, `terbukti` → use `ChevronRight` / `Check` / `Close`).
    - Hide inert/empty states (hide `Izin` when all granted, hide `Gabung transfer` when 0 candidates).
    - Single dictionary: `Masuk` / `Keluar` / `Pindah dompet` / `Koreksi` · `Otomatis` / `Manual` · `Tunai` / `Non-tunai` · `Waktu` · `Biaya` · `Samakan`.
