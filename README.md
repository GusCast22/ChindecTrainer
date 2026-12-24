# Chindec Trainer

Offline Android app (Kotlin, Jetpack Compose, Material 3) for **climbing finger-strength testing and
one-hand no-hang training** with a **WeiHeng WH-C06** hanging scale (BLE name `IF_B7`, MAX 300 kg,
d = 50 g). English and **Spanish** (follows the phone's language; on Android 13+ you can also pick it
per app in system settings).

Force is read **passively from BLE advertising packets**, so there's no pairing and no GATT connection.

## Download the APK

Every push to `main` runs GitHub Actions (**Actions → Android CI → latest run → Artifacts →
`app-debug`**). Unzip it and install `app-debug.apk` on the phone (allow "Install unknown apps" for
your browser or file manager). Updating from 1.x keeps your profiles and history.

The same run also uploads **`screenshots`**: every main screen rendered with sample data, in
English and Spanish.

## How it works

1. **Users.** Tap the name chip in the top bar to switch user or add one. Each user has their own
   body weight, maxes and history.
2. **Warm up**, then **test your max**: on *Train*, tap **Max test** (all three grips) or **Test**
   next to one grip. The test is 2 all-out 5 s pulls per hand, about 2 min apart with the same hand.
   You can also just pull on the *Live* tab: pulls are detected automatically and you tap the hand
   you used.
3. The **best pull of your latest test** for each **grip × hand** becomes that hand's max. Every
   routine's targets are **scaled to each hand's own max**, so both hands train at the same relative
   intensity. Retest whenever you like (the app suggests it after 4 weeks). New maxes apply at once.
4. **Train.** Pick a routine, check the plan (kg targets for each hand), optionally run it at 90 or
   95%, and start. The runner guides countdown → ramp → hold → rest with a live gauge, a target
   zone, beeps, vibration and **voice cues** (hand, grip and target).
5. **Check in** at the end (fresh/fatigued, pain traffic light, notes) and save.

**Asymmetry:** when one hand is more than **10%** weaker on a grip, the app flags it, starts each
set with the weaker hand, and can add one extra set for it (Settings → Training).

## Built-in routines

All training presets assume you **did the specific warm-up first**. Customize any preset by
tapping ✎: the app saves a copy and leaves the original intact.

| Routine | Protocol (per hand) | Purpose |
|---|---|---|
| **Specific warm-up** | 3 × 5 s per grip at 40 → 60 → 80% | Before any test or session (after 5–10 min of general warm-up) |
| **Max strength test** | 2 × 5 s all-out per grip, ~2 min apart with the same hand | Sets the maxes everything scales to |
| **Max holds 10 s** | Half crimp 6 × 10 s at 85–90%, ~2 min apart | Max finger strength |
| **Strength 80–85% · 3 grips** | 7 s pulls: half crimp 4, open hand 3, 3-finger drag 3 (75–85%) | Strength across grips |
| **Intermittent 80% (10:6)** | Half crimp 3 sets × 6 reps of 10 s on / 6 s off at 75–85% | Strength and strength-endurance |
| **Endurance 60% (10:6)** | 12 reps of 10 s on / 6 s off at 55–65%, half crimp + open hand | Finger endurance |
| **Light holds 40% (10:20)** | 3 reps of 10 s on / 20 s off at 35–45% per grip | Easy days, at least 6 h away from hard sessions |

The protocols adapt published two-hand hangboard studies to one-hand pulls on a 20 mm edge. The
hands alternate, so the rest between pulls with the *same* hand matches the studies:

* Devise M, Lechaptois C, Berton E, Vigouroux L. *Effects of different hangboard training intensities
  on finger grip strength, stamina, and endurance.* Front Sports Act Living 2022;4:862782
  (10 s on / 6 s off at 100, 80 or 60% of max).
  [doi:10.3389/fspor.2022.862782](https://doi.org/10.3389/fspor.2022.862782)
* López-Rivera E, González-Badillo JJ. *Comparison of the effects of three hangboard strength and
  endurance training programs on grip endurance in sport climbers.* J Hum Kinet 2019;66:183–195.
  [doi:10.2478/hukin-2018-0057](https://doi.org/10.2478/hukin-2018-0057)
* Gilmore NK, Klimek P, Abrahamsson E, Baar K. *Effects of different loading programs on finger
  strength in rock climbers.* Sports Med Open 2024;10:125 (Max Hangs: 6 × 10 s at 85–95%, 2 min
  rest; Abrahangs: ~40% of max, 10 s on / 20 s off).
  [doi:10.1186/s40798-024-00793-7](https://doi.org/10.1186/s40798-024-00793-7)

## Phone setup

1. **Do not pair the WH-C06** in Android Bluetooth settings. Pairing isn't needed and can get in the
   way. Just switch the scale on.
2. Grant **Nearby devices** (Android 12+) and **Location → Precise** when asked. Android only
   delivers BLE scan results with precise location, because the app does not assert
   `neverForLocation` (that flag can make Android drop some advertisements).
3. Keep **Bluetooth on**. On many phones **Location services** must be on too. A banner with a fix
   button appears when anything is missing.
4. The pill in the top bar shows the scale's status: *Searching*, the packet rate (e.g. *10 Hz*)
   while receiving, *No data*, *Off*, … Tap it to open the BLE inspector.
5. Keep the scale's unit in **kg** (UNIT button). The broadcast value may follow the selected unit.
6. Set each user's **body weight** so % BW works.

## Verify / adjust decoding (BLE inspector)

The inspector shows the device name, address, RSSI, company ID, the Manufacturer Data bytes with
indices (the decoded field is highlighted), the sampling rate and the decoded kg, or the reason a
packet was rejected.

1. Hang a known load (or pull) and compare the app's kg with the scale's LCD.
2. If they don't match, use the **Offset finder**: tap the value that matches the LCD to apply that
   offset/endianness.
3. Settings → **Advanced decoding** exposes everything: byte offset, length (1–4), endianness,
   signed/unsigned, divisor, "offset counts the 2-byte company ID", preferred company ID, device-name
   filter, min/max kg guard, spike filter and the tare offset. No rebuild needed.
4. If your unit advertises under another name, pick it in the inspector's device list.

### Protocol assumptions

* Default: **bytes 10–11, unsigned big-endian, ÷ 100 = kg**, company ID **0x0100**.
* **Offsets exclude the 2-byte company ID.** Android's `ScanRecord.getManufacturerSpecificData()`
  returns the payload *after* the company ID. The open-source Grip Connect WH-C06 driver uses the
  same convention (Web Bluetooth `manufacturerData`, offset 10, company 0x0100). If a tool counts
  from the raw AD field instead, the same bytes sit at 12–13: enable *"Offset counts the 2-byte
  company ID"*.
* `0xFFFF` (and `0x8000` when signed) is rejected as an initialization value. Readings outside
  −50…330 kg are rejected (label MAX 300 kg). Isolated jumps > 100 kg are dropped unless the next
  packet confirms them.
* The 50 g resolution (d = 50 g) means readings move in 0.05 kg steps.

## More features

* **Live:** big kg and % BW readout, live chart, peak, instant **Tare**. Each pull is detected
  automatically, analysed (peak, and a sustained average that excludes the ramp and the release)
  and saved to the hand you tap.
* **Progress:** current max per grip and hand (kg and % BW), max trend per grip (peak or average,
  kg or % BW), asymmetry over time, and a session list with details.
* **CSV export** (share sheet or save to a file): UTF-8 with BOM, RFC 4180 quoting, formulas
  neutralized. Columns stay in English.
* **Custom grips and routines:** sets, reps per set with "off" time, % targets (low/high or a
  per-set progression like `40,60,80`), optional manual max, ramp, hold, rest, hand-switch time and
  hand order.

## Project layout

```
app/src/main/java/com/chindec/trainer/
  ChindecApp.kt / MainActivity.kt   app container (manual DI), permissions, scan lifecycle
  ble/        BleScanner (passive low-latency scan, supervisor/restart), ForceRepository
              (device match, decode, spike filter, trace, link state), CuePlayer (beeps, vibration, TTS)
  domain/     ForceDecoder, AdParser, ForceAnalysis, PullDetector, StrengthMath, Baselines,
              RoutinePlanner, Protocols, CsvExporter (pure Kotlin, unit-tested)
  data/       Room entities/DAOs/AppDatabase (+ v1→v2 migration), SeedData (presets), TrainingRepository,
              SettingsRepository (DataStore)
  ui/         Compose: train (home, runner, editor), live, progress, settings (+ inspector), theme
app/src/main/res/values(-es)/strings.xml   English / Spanish
app/src/test/  JUnit: decoding, analysis, pull detection, baselines, planner, presets, CSV;
               Robolectric: database migration; Roborazzi: screenshots
.github/workflows/android-build.yml   JDK 17, assembleDebug, unit + screenshot tests, artifacts
```

## Build locally (optional)

```bash
./gradlew assembleDebug testDebugUnitTest
```

Requires JDK 17 and the Android SDK (compileSdk 35). minSdk is 26 (Android 8.0). Screenshots are
written to `app/build/outputs/roborazzi/`.

*Not medical advice. Stop on sharp pain and get injuries assessed.*
