# Notification corpus

Real notifications captured on the device, one JSON file each. TDD §11 calls
these the highest-value tests in the project: every parser in M3 is written
against this directory, and every bug report becomes a new file here permanently.

## Rules

- **Captured, never invented.** A file only lands here after the string was seen
  on hardware. Guessed formats are what the M1-before-M3 ordering exists to
  avoid.
- **`text` and `bigText` are verbatim**, including typos, emoji, marketing voice
  and inconsistent separators. Tidying them defeats the purpose.
- **One redaction only: personal names.** The account holder's own name is
  replaced with `NAMA PENERIMA` / `NAMA PENGIRIM`, keeping length and word count
  plausible so the parser still faces the same shape. Amounts, merchant names,
  timestamps and bank-side masking (`***PET **AK ***GSA`) are untouched — they
  are what the parser has to read. Unredacted dumps stay in the gitignored
  `corpus-raw/` at the repo root.
- **`expectedSignal`** is the `TransactionSignal` verdict, asserted today by
  `TransactionSignalTest`. **`expectedParse`** is the registry's verdict, added
  in M3 once there was a shape to record — `outcome` is `PARSED`, `IGNORED` or
  `NOT_MINE`, plus the fields of the resulting row. `ParserCorpusTest` runs the
  whole directory against it, so **a new bank wording is a new file here and
  never a change to the test**.

  The two verdicts are independent and may disagree. `bca/2026-08-08-setor-tunai-berhasil`
  parses into a real transaction while classifying as `BUKAN`, because
  `TransactionSignal` needs an `Rp`/`IDR` marker to see an amount and that
  wording has none. That is harmless: the classifier gates neither storage nor
  parsing, and only decides what happens to notifications *no* parser claims.

- **Two tiers of evidence, and the difference is recorded per file.** Most
  fixtures are verbatim adb dumps. The `2026-08-08` BCA ones are
  **user-reported** — read off the phone and typed into a session, with no
  channel or template captured. Their `notes` say so on the first line, and
  `handoff.md` §6 item 12 tracks confirming them properly. Nothing below that
  tier belongs here at all.

## What the first four files already taught us

- **BCA and GoPay disagree on everything.** BCA writes `IDR 8,127.00` — comma
  thousands, two decimals, English currency code. GoPay writes `Rp26.374` — dot
  thousands, no decimals. One amount normaliser has to swallow both, and the
  separators mean opposite things between them.
- **GoPay's channel is useless for filtering.** Receipts and ads both arrive on
  `promotional_notifications`. Only the text can tell them apart.
- **BCA prefixes with `Financial Diary:`** and appends `di kategori <X>` — BCA's
  own categorisation, worth keeping out of `keterangan`.
- **There is a live transfer pair in here** (§3.5): `gopay/2026-08-06-transfer-keluar`
  at 23:58:32.0 and `bca/2026-08-06-pemasukan-transfer` at 23:58:34.6 are the two
  sides of the same Rp8.127 — 2.6 seconds apart, one wallet's `KELUAR` and
  another's `MASUK` that must collapse into a single `PINDAH_DOMPET`. This is the
  matcher's first real fixture, and it says the time window can be tight.
- **BCA identifies the sender by masked name, not by bank.** `***PET **AK ***GSA`
  is *Dompet Anak Bangsa* — GoPay's legal entity. So the BCA side of a GoPay
  topup is recognisable by that mask, which is a stronger matching hint than the
  amount alone.
- **One ATM operation fires two notifications** (added 2026-08-08). A cardless
  setor tunai sends `Berhasil - Setor tunai 150,000` *and* `Financial Diary:
  Pemasukan sebesar IDR 150,000 di kategori Setoran Tunai`, seconds apart, for
  the same 150.000. Read at face value that is a `PINDAH_DOMPET` plus a `MASUK`
  — the deposit booked twice. `BcaParser` reads the **category** instead of
  stripping it: a category mentioning *tunai* means the diary line is describing
  the same cash movement, so both wordings emit a byte-identical row and
  `Deduplicator` collapses them inside its 10 s auto-merge tier. The two ATM
  fixtures exist precisely to keep that true.
- **The same wording carries an amount marker in one notification and not in
  the other.** `Berhasil - Setor tunai 150,000` has no `Rp`/`IDR` at all, which
  is why `AmountNormalizer` accepts a bare number and the *parser* supplies the
  safety by anchoring on the phrase in front of it. Nothing may hand that
  function a number pulled out of arbitrary prose.
