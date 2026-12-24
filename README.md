# Chindec Trainer

Offline Android app (Kotlin, Jetpack Compose, Material 3) for **climbing finger-strength testing and
no-hang training** with a **WeiHeng WH-C06** hanging scale (BLE name `IF_B7`, MAX 300 kg, d = 50 g).

Force is read **passively from BLE advertising packets**, so there's no pairing and no GATT connection.

## Download the APK

Every push to `main` runs GitHub Actions (**Actions → Android CI → latest run → Artifacts →
`app-debug`**). Unzip it and install `app-debug.apk` on the phone (allow "Install unknown apps" for
your browser or file manager).

## Phone setup

1. **Do not pair the WH-C06** in Android Bluetooth settings. Pairing isn't needed and can get in the way.
   Just switch the scale on.
2. Open the app and grant **Nearby devices** (Android 12+) and **Location → Precise**. Android only
   delivers BLE scan results with precise location, because the app does not assert
   `neverForLocation` (that flag can make Android drop some advertisements).
3. Keep **Bluetooth on**. On many phones **Location services** must be on too. The status bar
   shows a button when anything is missing.
4. The status bar at the top of every screen shows one of: *Scanning*, *Receiving* (with Hz and
   RSSI), *Stale – no packets*, *Permission missing*, *Bluetooth off*, *Scan error*.
5. Keep the scale's unit in **kg** (UNIT button). The broadcast value may follow the selected unit.
6. Settings → Profiles: set your **body weight** so % BW works.

The screen stays awake on the Test, Session and Inspector screens.

## Verify / adjust decoding (Hex Inspector)

Settings → **Open raw BLE hex inspector** shows the device name, address, RSSI, company ID, the
Manufacturer Data bytes with indices (the decoded field is highlighted), sampling rate (Hz) and the
decoded kg (or the reason a packet was rejected).

1. Hang a known load (or pull) and compare the app's kg with the scale's LCD.
2. If they don't match, use the **Offset finder**: it lists every 2-byte window as big- and
   little-endian ÷ divisor. Tap the value that matches the LCD to apply that offset/endianness.
3. Settings → **Packet decoding** exposes everything: byte offset, length (1–4), endianness,
   signed/unsigned, divisor, "offset counts the 2-byte company ID", preferred company ID, device-name
   filter, min/max kg guard, spike filter, sentinel rejection and the tare offset. No rebuild
   needed.
4. If your unit advertises under another name, tap it in **Nearby BLE devices** to use it as the
   source.

### Protocol assumptions

* Default: **bytes 10–11, unsigned big-endian, ÷ 100 = kg**, company ID **0x0100**.
* **Offsets exclude the 2-byte company ID.** Android's `ScanRecord.getManufacturerSpecificData()`
  returns the payload *after* the company ID. The same convention (Web Bluetooth
  `manufacturerData`, offset 10, company 0x0100) is used by the open-source Grip Connect WH-C06
  driver. If a tool counts from the raw AD field instead, the same bytes sit at 12–13: enable
  *"Offset counts the 2-byte company ID"*.
* `0xFFFF` (and `0x8000` when signed) is rejected as an initialization value. Readings outside
  −50…330 kg are rejected (label MAX 300 kg). Isolated jumps > 100 kg are dropped unless the next
  packet confirms them.
* Byte 14 (upper/lower nibble) is shown as *experimental* stability/unit info.
* The 50 g resolution (d = 50 g) means readings move in 0.05 kg steps.

## Features

* **Test mode:** big kg and % BW readout, live force chart, instant **Tare/Zero**. Arm a test and
  the pull is auto-detected (threshold, default 2 kg). **Peak** and **sustained average** are saved;
  the average excludes the initial ramp (default 1.5 s) and the release tail, with an optional hold
  window. Sessions can be tagged fresh/fatigued, with a pain check-in and notes.
* **Asymmetry:** per grip, L/R difference relative to the stronger hand. Above **10%** it
  recommends starting with the weaker hand and matching reps/load, or adding one gentle extra set on
  the weak side.
* **Routines:** grip order, sets, target % (low/high or a per-set progression like `40,60,80`),
  optional manual max, ramp, hold, rest, hand-switch time and hand sequence (weaker first, L/R
  first, single hand). Targets come from the latest baseline test.
* **Default template "20 mm No-Hang":** a specific warm-up of 3 progressive pulls per hand/grip at
  40/60/80%, then Half Crimp 4×7 s @ 80–85%, Open-Hand 3×7 s @ 80–85% and 3-Finger Drag 3×7 s
  @ 75–85%, with a 1.5 s ramp and 2 min rest. Skip the last set if quality drops.
* **Session runner:** countdown → smooth ramp → hold → rest, with beeps and vibration at each step.
  The live force is plotted against a shaded **target zone**, and time-in-zone % is recorded.
* **Pain check-in (traffic light):** Green proceeds. Amber suggests a 20–30% load cut and can apply
  a 25% reduction. Red shows a stop banner and blocks or halts the session.
* **History:** filter by profile, grip and hand. Trends for test peak, sustained average (kg or
  % BW) and asymmetry over time.
* **CSV export** through the system file picker (Storage Access Framework) or the share sheet. UTF-8
  with BOM, RFC 4180 quoting, and formulas neutralized.

## Project layout

```
app/src/main/java/com/chindec/trainer/
  ChindecApp.kt / MainActivity.kt   app container (manual DI), permissions, scan lifecycle
  ble/        BleScanner (passive low-latency scan, supervisor/restart), ForceRepository
              (device match, decode, spike filter, trace, link status), CuePlayer, BlePermissions
  domain/     ForceDecoder + DecoderConfig + SpikeFilter, AdParser, ForceAnalysis, StrengthMath,
              RoutinePlanner, CsvExporter (pure Kotlin, unit-tested)
  data/       Room entities/DAOs/AppDatabase, SeedData, TrainingRepository, SettingsRepository (DataStore)
  ui/         Compose screens: test, train (routines, editor, runner), history, settings (+ inspector)
app/src/test/  JUnit tests for decoding, analysis, %BW/asymmetry, planner, CSV
.github/workflows/android-build.yml   JDK 17, wrapper validation, unit tests, assembleDebug, APK artifact
```

## Build locally (optional)

```bash
./gradlew testDebugUnitTest assembleDebug
```

Requires JDK 17 and the Android SDK (compileSdk 35). minSdk is 26 (Android 8.0).

*Not medical advice. Stop on sharp pain and get injuries assessed.*
