# PadLab

<img src="src/main/resources/icons/padlab-128.png" alt="PadLab icon" width="96" align="right">

A cross-platform game controller tester: JavaFX 27 + AtlantaFX for the UI, SDL3 for
controller input (called directly through Java's FFM API, no JNI), and StaticFX to
build a single native executable with GraalVM, with SDL3 linked in.

By Adrián Arturo De León Saldivar · [editora-project.dev](https://editora-project.dev)

MIT-licensed; see [LICENSE](LICENSE) and [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
What changed in each release is in [CHANGELOG.md](CHANGELOG.md).

What it does today:

- Lists connected controllers (USB or Bluetooth) and shows type, VID:PID and battery
- Live view of every button, both sticks, the triggers and back paddles
- Dead-zone slider with the dead zone drawn on each stick
- Graph view (Ctrl+G): both sticks and the triggers over the last 2–20 seconds, from SDL's
  timestamped axis events. Each pixel column spans the lowest to highest value in its slice
  of time, so even a single-report glitch shows. Zoom ×10 shows noise near rest, and Pause
  freezes it to look closer
- Raw inputs (Ctrl+I): every axis, hat and button by number, as the device sends them before
  SDL maps them to a gamepad, with the range each axis has covered and the buttons that have
  worked. Devices SDL has no gamepad mapping for, such as wheels, flight sticks and some
  arcade boards, are listed after the gamepads and open in this view
- Mapping wizard (Ctrl+M): teaches SDL a controller it doesn't know, or fixes a wrong mapping.
  It lights up each control in turn and waits for you to press it, works out triggers,
  reversed axes and D-pads by itself, and lets you try the result before saving. Every other
  test then works with the controller. See
  [Settings and mappings](#settings-and-mappings)
- 3-second stick drift test that suggests a dead zone for each stick: the drift it measured
  plus 3 points, at least 5%. "Copy dead zones" copies them as percentages and raw axis
  values for a game's settings. Above 25% it suggests none and says the stick is too far off
- Stick circularity test: rotate each stick around its edge and see the traced outline,
  the average error against a perfect circle and the shortest and longest reach
- Polling-rate measurement: how often the controller sends input reports (for example
  125, 250 or 1000 Hz), with the range and jitter
- Button test: a checklist of every button and trigger the controller has, ticked off as
  you press them, and a log of each press and release with timestamps and how long it
  was held. It flags chatter: a press less than 20 ms after the same button's release,
  which usually means a worn switch registering one press as several
- Test report (Ctrl+S to save, Ctrl+Shift+C to copy): everything measured for a controller
  as Markdown, with problems first and any test you skipped listed as not tested. It has no
  file paths or serial numbers, so it's safe to share
- Trigger range with peak markers (does a full press reach 100%?)
- Trigger test (Ctrl+E): pull each trigger slowly three times, and see whether it skips part of
  its travel, jumps, stops partway or doesn't return to 0. See [Testing triggers](#testing-triggers)
- Rumble test for the main motors and the Xbox trigger motors
- Motion sensors (PlayStation, Switch Pro and others with a gyroscope or accelerometer):
  live rotation rates and acceleration, plus a 3D view of the controller's orientation.
  Gravity keeps tilt accurate; yaw drifts slowly and has a reset button
- Touchpad (PlayStation): each finger drawn on the controller, with position and pressure
- Compare tests: save a controller's results, test it again after a repair or a few months, and
  see what got better or worse (Ctrl+H). See [Comparing tests](#comparing-tests)
- Remembers the window size, view, tab, dead zone, graph options, rumble strengths and
  "Always on top" between runs. See [Settings and mappings](#settings-and-mappings)
- Integrated title bar (JavaFX `StageStyle.EXTENDED` + `HeaderBar`) with File,
  Controller, View and Help menus; on macOS the menus go to the system menu bar
- Side panel in tabs: Sticks, Buttons, Motion, Touchpad and Rumble. Motion and
  Touchpad are greyed out for controllers that don't have them
- About window with versions, environment ("Copy details" for bug reports) and licenses

Keyboard shortcuts: Ctrl+1 to Ctrl+5 switch tabs, Ctrl+R rumble, Ctrl+D drift test,
Ctrl+T circularity test, Ctrl+E trigger test, Ctrl+P polling rate, Ctrl+B restart the button
test, Ctrl+G graph, Ctrl+I raw inputs, Ctrl+M map the controller, Ctrl+S save the test report,
Ctrl+Shift+C copy it, Ctrl+H save or compare results, F11 full screen, F1 About, Ctrl+Q quit
(Cmd on macOS). Starting a test from the menu or a shortcut opens its tab.

The polling rate comes from the timestamps SDL gives each input event, and SDL only
sends events when something changes, so keep the sticks moving while it measures. On
Linux, controllers that use the kernel driver (evdev) get kernel timestamps. Other
drivers are timestamped when SDL reads them, so PadLab polls every 0.25 ms during the
measurement to keep those timestamps close to when each report arrived.

### Testing triggers

PadLab can't see your finger, so one pull can't tell a worn trigger from an uneven pull. It takes
three slow ones for each trigger, at least a second each, and looks for:

- **Skips**: at least 5% of the travel that none of the pulls reported.
- **Jumps**: a change of 8% or more between two reports, far too sudden for a slow pull. One is
  enough, since a loose contact doesn't fail every time.
- **Stops**: the value stands still for a moment at the same place in every pull. That's a flat
  spot, or a stiff point where your finger stops too.
- **Resting above 0**: it stays more than 2% pressed after you let go.

Triggers that only report 0% or 100%, such as those on Switch controllers, are recognised and
don't count as a fault.

### Comparing tests

"Save or compare results…" in the File menu saves the results so far with a note. Later, it shows
them next to new ones, or next to any other saved test of the same model.

- No measurement comes out exactly the same twice, so small differences count as about the same:
  up to 1.5 points of drift, 1 of circularity error, 2 of stick reach, 1 of trigger travel or
  resting position, 3 of skipped trigger travel, and 5% of the polling rate.
- Something tested only once is listed, but never counted as better or worse. The same goes for
  circularity when a stick covered less than 90% of the directions.
- A controller is recognised by its model, so two of the same model share one list. Use the note to
  tell them apart.

### Settings and mappings

PadLab keeps its files in one folder:

| System | Folder |
|---|---|
| Linux | `~/.config/padlab` (or `$XDG_CONFIG_HOME/padlab`) |
| macOS | `~/Library/Application Support/PadLab` |
| Windows | `%APPDATA%\PadLab` |

`settings.properties` holds what PadLab remembers between runs. It's saved a second after a
change and when PadLab closes. Delete it while PadLab is closed to go back to the defaults.

The `tests` folder holds the saved tests, one file each.

`gamecontrollerdb.txt` holds the mappings you make, one per line in SDL's own format. PadLab
loads them at startup, and uses them for every controller of the same model. Lines from the
community [SDL_GameControllerDB](https://github.com/mdqinc/SDL_GameControllerDB) work there too.
In the Controller menu, "Copy mapping" copies the one in use, for games and tools that take SDL
mappings, for example in the `SDL_GAMECONTROLLERCONFIG` environment variable, and "Forget my
mapping" goes back to SDL's own. A mapping set in that variable takes priority over PadLab's;
the wizard says so instead of saving one that would do nothing.

## Requirements

| | Linux (Debian/Ubuntu) | macOS | Windows |
|---|---|---|---|
| JDK 25+ and Maven | ✓ | ✓ | ✓ |
| SDL3 for JVM runs | `sudo apt install libsdl3-0` | `brew install sdl3` | put `SDL3.dll` next to the app |
| SDL3 for native builds | linked in | loaded like JVM runs | loaded like JVM runs |

When SDL3 isn't linked in, it is looked up in this order: the
`-Dpadlab.sdl3=/path/to/lib` system property, a copy next to the executable, then
the platform's usual library names.

## Run on the JVM (day-to-day development)

```bash
mvn javafx:run
```

## Build a native executable (StaticFX + GraalVM)

Needs Oracle GraalVM 25.0.1 or later as `JAVA_HOME`, plus on Linux:

```bash
sudo apt install build-essential zlib1g-dev libgtk-3-dev libxtst-dev libgl1-mesa-dev cmake ninja-build git
```

Then:

```bash
export GRAALVM_HOME=~/.local/opt/graalvm-jdk-25.0.4+7.1
JAVA_HOME=$GRAALVM_HOME PATH=$GRAALVM_HOME/bin:$PATH mvn -Pnative package
./target/padlab
```

Build on each OS you want to ship for; GraalVM does not cross-compile.

### How SDL3 gets linked in (Linux)

1. `scripts/build-sdl3.sh` (run automatically by `-Pnative`) clones SDL 3.4.22 into
   `build/` and builds a small static library with only joystick/gamepad, HIDAPI,
   haptics, sensors and power. No video or audio, so it needs nothing beyond libc
   at link time. Optional system pieces (udev, libusb, D-Bus) are loaded at runtime.
   It is built once and reused; delete `build/sdl3` to rebuild.
2. The same script compiles `src/main/c/padlab_sdl_table.c`, a table of the SDL
   functions PadLab uses and their addresses.
3. GraalVM links both into the executable. Because GraalVM only exports its own
   symbols, `BuiltInSdl` asks the table for addresses (via `@CFunction`) instead of
   looking SDL up by name.

**Adding an SDL function** means three places: the `fn(...)` binding in `Sdl3.java`,
the table in `padlab_sdl_table.c`, and (if it's a new call shape) the downcall list
in `src/main/resources/META-INF/native-image/dev.padlab/padlab/reachability-metadata.json`.

macOS and Windows native builds are set up to load SDL3 dynamically for now; linking
it in there needs the same static build plus each platform's linker flags.

## Install

Each [release](https://github.com/adriandeleon/padlab/releases) from 0.2.0 on has:

| System | File | Signed |
|---|---|---|
| Debian, Ubuntu (x64) | `padlab-linux-x64.deb` | OpenPGP |
| Fedora, openSUSE (x64) | `padlab-linux-x64.rpm` | OpenPGP |
| macOS (Apple Silicon) | `padlab-macos-arm64.dmg` | Developer ID, notarized by Apple |
| Windows (x64) | `padlab-windows-x64.msi` | no: SmartScreen warns, choose More info → Run anyway |

There is also the app without an installer, as `padlab-linux-x64.tar.gz` and
`padlab-windows-x64.zip`. To check a Linux download, get its `.asc` file and
`padlab-signing-key.asc` from the same release:

```bash
gpg --import padlab-signing-key.asc
gpg --verify padlab-linux-x64.deb.asc padlab-linux-x64.deb
```

## CI and releases

[`.github/workflows/build.yml`](.github/workflows/build.yml) builds the native app and its
installers on Linux (x64), macOS (Apple Silicon) and Windows (x64) for every push to `main`
and every pull request, starts what it built, and uploads the files as workflow artifacts.
Those builds are not signed.

[`.github/workflows/release.yml`](.github/workflows/release.yml) runs the same build for a
release, signs the `.dmg`, `.deb` and `.rpm`, and publishes. Run it by hand first: that is a
dry run, which does everything except publish.

```bash
gh workflow run release.yml
```

To publish a release, move the `Unreleased` entries in [CHANGELOG.md](CHANGELOG.md)
under a new version heading, set the same version in `pom.xml`, commit, then push a
version tag (the workflow stops if the three disagree):

```bash
git tag v0.2.0
git push origin v0.2.0
```

### Signing

The workflow reads these repository secrets. A tag fails without them; a dry run signs with
throwaway keys instead and skips notarization.

| Secrets | For |
|---|---|
| `MACOS_CERT_P12`, `MACOS_CERT_PASSWORD` | Developer ID signature of the `.dmg` |
| `APPLE_API_KEY_P8`, `APPLE_API_KEY_ID`, `APPLE_API_ISSUER` | Apple notarization |
| `LINUX_GPG_KEY`, `LINUX_GPG_PASSPHRASE` | `.deb` and `.rpm`; must be the key in `packaging/linux/signing-key.asc` |

The startup warning `Unsupported JavaFX configuration: classes were loaded from
'unnamed module'` is expected when JavaFX runs from the class path, and is harmless.

## Layout

```
src/main/java/dev/padlab/
  Launcher.java        main class (keeps JavaFX happy on the class path)
  PadLabApp.java       window, title bar + menus, side panel, per-frame updates
  ControllerView.java  canvas drawing of the controller
  GraphView.java       scrolling graph of the sticks and triggers
  AxisHistory.java     recent axis values per controller, as min/max per pixel column
  AboutWindow.java     About dialog: versions, environment, licenses
  AppInfo.java         version and environment details
  GamepadService.java  owns SDL3; polls all controllers at 250 Hz on one thread
  GamepadState.java    immutable snapshot the UI reads
  JoystickState.java   the same for a device's raw inputs
  ButtonTest.java      button checklist and press log, with chatter detection
  DriftResult.java     drift test outcome and verdict
  TestReport.java      Markdown report of a controller's results
  CircularityTest.java furthest stick reach per direction, error against a circle
  TriggerTest.java     finds skips, jumps and stops in slow trigger pulls
  TriggerResult.java   what it found for one trigger
  PollingRate.java     report rate and jitter from event timestamps
  Orientation.java     orientation from gyroscope + accelerometer (quaternion)
  MotionView.java      3D view of the controller's orientation
  RawView.java         draws a device's axes, hats and buttons by number
  RawActivity.java     how far each raw axis went and which buttons were used
  MappingWindow.java   mapping wizard
  MappingRecorder.java works out which input is meant for each control
  MappingTarget.java   the controls the wizard asks for
  Binding.java         one raw input, as a mapping refers to it
  MappingKey.java      which devices a mapping is for, and SDL's text format
  MappingFile.java     the mappings kept between runs
  SavedTest.java       one controller's results, kept to compare later, and its file
  TestHistory.java     the saved tests
  Comparison.java      two tests side by side: what got better or worse
  CompareWindow.java   the window that saves and compares them
  Settings.java        what else is kept between runs, and its file
  SettingsFolder.java  where those files are on each system
  sdl/Sdl3.java        hand-written FFM bindings for the SDL3 functions used
  sdl/BuiltInSdl.java  address lookup for SDL3 linked into native builds
  sdl/SdlLinkage.java  build-time switch for the linked-in path
src/main/c/padlab_sdl_table.c   SDL function address table (native builds)
src/main/resources/icons/       app icon, 16–512 px (rendered from branding/padlab.svg)
src/test/java/dev/padlab/       unit tests (mvn test), plus VirtualMotionPad, a manual
                                test with a simulated motion controller (see its Javadoc)
scripts/build-sdl3.sh           static SDL3 + table build
scripts/render-icons.sh         re-renders the app and installer icons after editing the SVG
scripts/build-app-image.sh      puts the native executable in a jpackage app image
scripts/build-installers.sh     wraps the app image into .deb and .rpm, .dmg or .msi
scripts/sign-*.sh, notarize-mac.sh, check-linux-signatures.sh   release signing
scripts/smoke-test.sh           starts a packaged app and checks that it comes up
packaging/                      menu entry, install scripts, entitlements, installer icons
```

All SDL calls happen on the `sdl-gamepad-poller` thread. The UI reads the latest
snapshot in an `AnimationTimer`. Commands such as rumble are queued to the poller.
