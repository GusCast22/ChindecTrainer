# Chindec Trainer

Offline Android app (Kotlin, Jetpack Compose, Material 3) for **climbing finger-strength testing and
one-hand no-hang training** with a **WeiHeng WH-C06** hanging scale (BLE name `IF_B7`, MAX 300 kg,
d = 50 g). English and **Spanish** (follows the phone's language; on Android 13+ you can also pick it
per app in system settings).

Force is read **passively from BLE advertising packets**, so there's no pairing and no GATT connection.

## Download the APK

Every push to `main` runs GitHub Actions (**Actions → Android CI → latest run → Artifacts →
`app-debug`**). Unzip it and install `app-debug.apk` on the phone (allow "Install unknown apps" for
your browser or file manager).

**Installing 2.2 over an older build:** each build before 2.2 was signed with a throwaway key, so
Android refuses to install a newer build over it ("App not installed"). Uninstall the old app once,
then install 2.2. Older builds can't make backups: if you want a record of your history, export a
CSV from Progress first. From 2.2 on, every build is signed with the same key
(`app/signing/debug.p12`), so updates install over the old app and keep all your data.

**New in 2.7:** how closely each hold matched its target. After every pull, the rest screen shows
its accuracy, whether it sat over or under the target and how steady it was, and the voice reads
the accuracy out during rests. The report and Progress follow accuracy from session to session,
and a session held clearly over or under target says what that means for your max (see
[Accuracy](#accuracy)). The force bar marks the exact target. Saved sessions get their accuracy
too, worked out from the force they saved. Also more humour where you'll actually see it. The
update installs over 2.6 and keeps all your data (no database change).

**New in 2.6:** after every session, a report with its key numbers, each against the time before
on the same routine with its recent trend, and every pull drawn per grip and hand. Saved sessions
open the same report from Progress, which also charts each routine's history (see
[Session report](#session-report)). And a little humour here and there. The update installs over
2.5 and keeps all your data (no database change).

**New in 2.5:** a daily streak, badges, records, training stats and looks to unlock, with optional
reminders (see [Streaks and badges](#streaks-and-badges)). The built-in routines now run both
hands back to back, then rest (see [Built-in routines](#built-in-routines)). The update installs
over 2.4 and keeps all your data; the badges you already earned unlock on the first start.

**New in 2.4:** the scale no longer stops reading until the app is restarted (see
[Phone setup](#phone-setup)), and the standalone **Specific warm-up** routine is back, first in the
list (see [Built-in routines](#built-in-routines)).

**Upgrading to 2.1:** the default grips changed (see [Grips](#grips)). *Open hand* is no longer a
built-in grip: it is switched off, with its maxes and history kept (switch it back on in
Settings → Grips). The old *Specific warm-up* routine (with the open hand) was removed; 2.4 brings
it back on the new grips. Every routine also offers its own warm-up on its plan screen.

The same run also uploads **`screenshots`**: every main screen rendered with sample data, in
English and Spanish.

## Backup and restore

Settings → **Backup**:

* **Back up** saves everything (users, maxes, history, custom grips and routines, settings) in one
  `.chindec` file, wherever you choose: Google Drive, Downloads…
* **Restore** opens a backup and shows what it holds (date, users, sessions). After you confirm, it
  replaces everything on the phone with the backup, and the app restarts.

A backup from an older version restores into a newer one (it is upgraded like an installed
database). A backup from a newer version asks you to update the app first. Back up before
changing phones or uninstalling.

## How it works

1. **Users.** Tap the name chip in the top bar to switch user or add one. Each user has their own
   body weight, maxes and history.
2. **Test your max**: on *Train*, tap **Test main grips** (half crimp, full crimp, 3-finger drag),
   **Test 2 fingers** (the four two-finger grips) or **Test** next to one grip. The test is 2 all-out
   5 s pulls per hand, about 2 min apart with the same hand, after the built-in warm-up. You can
   also just pull on the *Live* tab: pulls are detected automatically and you tap the hand you used.
3. The **best pull of your latest test** for each **grip × hand** becomes that hand's max. Every
   routine's targets are **scaled to each hand's own max**, so both hands train at the same relative
   intensity. Retest whenever you like (the app suggests it after 4 weeks). New maxes apply at once.
4. **Train.** Pick a routine, check the plan (kg targets for each hand), optionally run it at 90 or
   95%, and start. Routines work without a max too (the gauge then shows force only), and the plan
   tells you which grips still need a test. The runner guides countdown → ramp → hold → rest with a live gauge, a target
   zone, beeps, vibration and **voice cues** (hand, grip and target). The screen itself is the timer: it fills
   with the hand's color while you get ready and with the zone color while you pull (green in range, amber
   short, red over), and drains as the phase runs out, with the force and the seconds left big enough to
   read from the floor.
5. **Check in** at the end (fresh/fatigued, pain traffic light, notes) and save.

**Asymmetry:** when one hand is more than **10%** weaker on a grip, the app flags it, starts each
set with the weaker hand, and can add one extra set for it (Settings → Training).

## Grips

All on a 20 mm edge, each with its own max per hand:

| Grip | Spanish |
|---|---|
| Half crimp (4 fingers) | Semiarqueo (4 dedos) |
| Full crimp | Arqueo completo |
| 3-finger drag | Tridedo extensión |
| 2-finger open · index–middle | Bidedo extensión · índice–corazón |
| 2-finger open · middle–ring | Bidedo extensión · corazón–anular |
| 2-finger crimp · index–middle | Bidedo arqueo · índice–corazón |
| 2-finger crimp · middle–ring | Bidedo arqueo · corazón–anular |

Add your own in Settings → Grips. Switching a grip off hides it and makes the built-in routines skip
it (custom routines keep what you chose).

## Built-in routines

Customize any preset by tapping ✎: the app saves a copy and leaves the original intact.

| Routine | Protocol (per hand) | Purpose |
|---|---|---|
| **Specific warm-up** | 3 × 5 s pulls at 40 → 60 → 80% of max on half crimp, 3-finger drag and full crimp, 25 s rest after both hands (~7 min) | Before climbing or training, after 5–10 min of general warm-up |
| **Max test · main grips** | 2 × 5 s all-out on half crimp, full crimp and 3-finger drag, ~2 min apart with the same hand | Sets the maxes everything scales to |
| **Max test · two fingers** | The same on the four two-finger grips | Maxes for the two-finger work |
| **Max holds 10 s** | 10 s at 85–90%: half crimp × 4, then full crimp × 2 at 80–85%, ~2 min apart | Max finger strength |
| **Strength · 3 grips** | 7 s pulls: half crimp 3 × 80–85%, full crimp 2 × 75–80%, 3-finger drag 3 × 75–85% | Strength across grips |
| **Two-finger strength** | 7 s pulls, 2 per grip: open 70–80%, crimp 65–75%, both finger pairs | Pocket strength, low volume |
| **Intermittent 80% (10:6)** | Half crimp 3 sets × 6 reps of 10 s on / 6 s off at 75–85% | Strength and strength-endurance |
| **Endurance 60% (10:6)** | 12 reps of 10 s on / 6 s off at 55–65%, half crimp + 3-finger drag | Finger endurance |
| **Light holds 40% (10:20)** | 10 s at 35–45%, hands alternating (~10 s on / 20 s off each): 6 on half crimp and 3-finger drag, 2 on each two-finger grip | Easy days, at least 6 h away from hard sessions |

**Both hands back to back.** Each set is done with one hand and straight away with the other (only
the countdown between), then both hands rest together. Each hand gets the same rest as when they
alternated with a rest in between (~2 min for max and strength work). Light holds still alternate
pull by pull. Your own routines keep their hand-switch time; set it to 0 to do the same.

**Less volume for crimps and two fingers.** Crimped and two-finger positions load the finger
pulleys far more than half crimp or an open drag, and two-finger pockets are a classic cause of
lumbrical injuries. So full crimp gets 2 sets instead of 3–4, and every two-finger grip gets
2 pulls per hand at 5–15% lower intensity (as in Gilmore et al., where two-finger grips get 2 hangs
against 6). Percentages are of each grip's own max, so run **Test 2 fingers** before the
two-finger work. Build up slowly and skip two-finger days when the fingers feel tweaky.

**Built-in warm-up.** The plan screen has a **Warm-up** switch, on by default (off for Light holds,
which is a warm-up in itself). It adds 3 × 5 s pulls per grip and hand at 40 → 60 → 80% of max
(2 × 5 s at 50 → 70% on two-finger grips), then a 1 min break before the session. Without a max it
asks for ~40 / 60 / 80% effort. Do 5–10 min of general warm-up first (easy climbing, bands).

**No warm-up twice.** A grip stays warm for 30 min after a hard pull on it: a max effort, the top
warm-up pull, or any pull at 70% of max or more. Sessions leave warm grips out of their warm-up. So
right after the *Specific warm-up* (or another session on the same grips) the switch starts off, and
a session that adds a new grip (e.g. two-finger work) warms up only that one. Switch it on to warm
up everything again. This is kept per user, in memory only.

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

Why crimps and two-finger grips get less volume:

* Schweizer A. *Biomechanical properties of the crimp grip position in rock climbers.* J Biomech
  2001;34(2):217–223. [doi:10.1016/s0021-9290(00)00184-6](https://doi.org/10.1016/s0021-9290(00)00184-6)
* Vigouroux L, Quaine F, Labarre-Vila A, Moutet F. *Estimation of finger muscle tendon tensions and
  pulley forces during specific sport-climbing grip techniques.* J Biomech 2006;39(14):2583–2592.
  [doi:10.1016/j.jbiomech.2005.08.027](https://doi.org/10.1016/j.jbiomech.2005.08.027)
* Vigouroux L, Quaine F, Paclet F, Colloud F, Moutet F. *Middle and ring fingers are more exposed to
  pulley rupture than index and little during sport-climbing.* Clin Biomech 2008;23(5):562–570.
  [doi:10.1016/j.clinbiomech.2007.12.009](https://doi.org/10.1016/j.clinbiomech.2007.12.009)
* Schweizer A. *Lumbrical tears in rock climbers.* J Hand Surg Br 2003;28(2):187–189.
  [doi:10.1016/s0266-7681(02)00250-4](https://doi.org/10.1016/s0266-7681(02)00250-4)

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
7. **Readings stopped?** Android sometimes stops delivering scan results without telling the app
   (after a Bluetooth restart, or the screen going off). The app now restarts the scan by itself
   when the scale has been silent for 4 s, then less often while the scale stays off (every 16 s at
   most), within Android's limit of 5 scan starts per 30 s. There is no need to close the app; if
   the pill stays on *No data*, check that the scale is on and close by.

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

## Session report

Shown when a session ends (before saving) and when you open a saved session from Progress. The
warm-up is left out, unless that is all there was.

* **The numbers:** duration, pulls and intensity (hold force as % of your max). For training also
  average force, accuracy (or time in the target zone, for sessions saved without their force),
  time under tension and load (force × time over all pulls, kg·s). Each one shows its change against the time before on the same routine and a small
  line of the last sessions, ending with this one.
* **Pull by pull:** each grip with one chart per hand, every pull drawn over the others (the first
  ones lighter) on the same scale for both hands, with the target zone as a band. Below, each
  hand's average and its change, accuracy, over or under, steadiness, time in zone and how the last
  set compares with the first (taken against its target, so a planned change isn't counted). For a max test: the best pull against
  the max it tried to beat, and every attempt.
* **Progress:** tap a session for its report, every pull and Delete. *Routine history* charts any
  routine you trained over time (force, accuracy, time in zone or load).

## Accuracy

How closely a hold matched its target (the middle of the zone), measured over the hold itself,
the ramp up left out:

* **Accuracy** = 100 − the typical distance from the target (root mean square), as % of it. 97 or
  more is on target (typically within 3 %, about half a usual zone); under 94 missed it.
* **vs target:** the average force minus the target, kg: over (+) or under (−).
* **Steadiness:** how much the force wandered around its own average (standard deviation, ±kg).

The typical distance splits exactly into the two: error² = bias² + wobble² (the constant and
variable error of motor-learning studies). Time in zone stays alongside: it counts how long you
were inside the band, accuracy how far from the target you were. When a session's holds sit more
than 5 % over target on average, the report suggests a max test (you've probably got stronger);
more than 5 % under, lowering today's load or retesting.

## Streaks and badges

Everything here is worked out from the sessions you saved, so it needs no setup and nothing leaves
the phone.

* **Streak:** every day counts, rest days too, as long as you train at least every third day.
  Three days in a row without a session end it. Train shows it with the last seven days.
* **Stats (Progress):** the streak and the best one, sessions, pulls, time under tension and time in
  the target zone, this week's numbers, and a calendar of the last 18 weeks.
* **Badges:** 25 in five groups (streak, sessions, volume, strength, habits). Tap one to see what it
  takes and how far along you are. A green dot on Progress marks the ones you haven't looked at.
* **Records:** the best max test of each grip and hand, and how much it grew since the first one.
* **After a session:** what it earned (the streak, new records, badges and looks) before you close
  the runner.
* **Looks:** six more color schemes named after climbing rock, each unlocked by a badge. Pick one in
  Settings → Look or in the badges screen. Hands and force zones keep their colors in every look.
* **Reminders (optional, Settings → Reminders):** at the hour you choose, a heads-up on the last day
  to keep your streak, the badges a rest day unlocked, and a Sunday recap of the week. Android 13+
  asks for permission once.

## More features

* **Live:** big kg and % BW readout, live chart, peak, instant **Tare**. Each pull is detected
  automatically, analysed (peak, and a sustained average that excludes the ramp and the release)
  and saved to the hand you tap.
* **Progress:** current max per grip and hand (kg and % BW), max trend per grip (peak or average,
  kg or % BW), asymmetry over time, routine history, and the sessions, each with its report.
* **CSV export** (share sheet or save to a file): UTF-8 with BOM, RFC 4180 quoting, formulas
  neutralized. Columns stay in English.
* **Custom grips and routines:** sets, reps per set with "off" time, % targets (low/high or a
  per-set progression like `40,60,80`), optional manual max, ramp, hold, rest, hand-switch time and
  hand order.

## Project layout

```
app/src/main/java/com/chindec/trainer/
  ChindecApp.kt / MainActivity.kt   app container (manual DI), permissions, scan lifecycle
  ble/        BleScanner (passive low-latency scan, supervisor), ScanPolicy (start budget, restarts a
              quiet scan, unit-tested), ForceRepository
              (device match, decode, spike filter, trace, link state), CuePlayer (beeps, vibration, TTS)
  domain/     ForceDecoder, AdParser, ForceAnalysis, PullDetector, StrengthMath, Baselines,
              RoutinePlanner, Protocols, WarmGrips, SessionReport (KPIs, comparisons), HoldAccuracy,
              CsvExporter (pure Kotlin, unit-tested)
  data/       Room entities/DAOs/AppDatabase (+ v1→v2→v3 migrations), SeedData (presets), TrainingRepository,
              SettingsRepository (DataStore), Backup (backup file = database copy + settings)
  ui/         Compose: train (home, runner, editor), report (session report), live, progress,
              settings (+ inspector, backup), theme
app/src/main/res/values(-es)/strings.xml   English / Spanish
app/src/test/  JUnit: decoding, analysis, pull detection, baselines, planner, warm-up, presets, CSV,
               scan restarts, session report;
               Robolectric: database migrations, backup/restore, every routine run end to end (EN + ES),
               string resources; Roborazzi: screenshots
app/signing/debug.p12   the debug signing key (password "android") shared by all builds
.github/workflows/android-build.yml   JDK 17, assembleDebug, signing check, unit + screenshot tests, artifacts
```

The signing key in `app/signing/` is a debug key with a public password: fine for installing your
own builds, not for a store release (sign those with a separate key kept secret).

## Build locally (optional)

```bash
./gradlew assembleDebug testDebugUnitTest
```

Requires JDK 17 and the Android SDK (compileSdk 35). minSdk is 26 (Android 8.0). Screenshots are
written to `app/build/outputs/roborazzi/`.

*Not medical advice. Stop on sharp pain and get injuries assessed.*
