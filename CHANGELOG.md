# Changelog

All notable changes to PadLab are listed here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and PadLab uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Raw inputs view (Ctrl+I, or the Raw switch above the drawing): every axis, hat and
  button by number, as the device sends them, with the range each axis has covered and
  the buttons that have worked.
- Devices SDL has no gamepad mapping for, such as wheels, flight sticks and some arcade
  boards, are now listed too, and open in the raw inputs view.
- Mapping wizard (Ctrl+M, or "Map as a gamepad…" next to the raw inputs): press each control
  as it lights up, try the result, and save it. Controllers SDL doesn't know then work with
  every test, and wrong mappings can be fixed one control at a time. Mappings are kept in
  SDL's `gamecontrollerdb.txt` format in PadLab's settings folder.
- "Copy mapping" and "Forget my mapping" in the Controller menu.
- PadLab remembers the window size, view, tab, dead zone, graph options, rumble strengths and
  "Always on top" between runs.
- Compare tests (Ctrl+H, or "Save or compare results…" in the File menu): save a controller's
  results with a note, test it again later, and see what got better, worse or stayed the same.
  The comparison can be copied as Markdown.
- Trigger test (Ctrl+E): pull each trigger slowly three times to find parts of the travel it
  skips, sudden jumps, places where it stops, and a trigger that doesn't return to 0. The results
  are in the test report and the comparison.

### Changed

- If the Motion or Touchpad tab was open when its controller is unplugged, it opens again when
  a controller that has it is connected.

## [0.2.0] - 2026-12-22

### Added

- Stick circularity test (Ctrl+T): rotate each stick around its edge to trace its
  outer range. Shows the outline on the stick, the average error against a perfect
  circle, the shortest and longest reach, and a warning when a stick falls short of
  full travel in some directions.
- Polling-rate measurement (Ctrl+P): how often the controller sends input reports,
  measured over 4 seconds from SDL's event timestamps, with the range and jitter.
- Motion section for controllers with a gyroscope or accelerometer: rotation rates,
  acceleration, the sensors' report rates, and a 3D view of the controller's
  orientation. Tilt is corrected by gravity; yaw drifts slowly, and "Reset orientation"
  (also in the Controller menu) zeroes it.
- Touchpad section: each finger on a PlayStation touchpad is drawn on the controller
  and listed with its position and pressure.
- Button test, in a new Buttons tab: a checklist of every button and trigger the
  controller has, ticked off as you press them, and a log of each press and release
  with its time and how long it was held. Presses less than 20 ms after the same
  button's release are flagged as chatter, the sign of a worn switch. Each connected
  controller keeps its own results; "Restart button test" (Ctrl+B) clears them.
- Graph view (Ctrl+G, or the Controller | Graph switch above the drawing): both sticks
  and the triggers over the last 2, 5, 10 or 20 seconds, with the dead zone shaded.
  It is drawn from SDL's timestamped axis events, and each pixel column covers the
  lowest to highest value in its slice of time, so a glitch lasting a single report
  still shows. Zoom ×10 shows noise near rest; Pause freezes the graph.
- Test report (File menu; Ctrl+S to save, Ctrl+Shift+C to copy): a Markdown summary of
  everything measured for the selected controller, with problems listed first and
  skipped tests marked as not tested.
- Suggested dead zones: the drift test now recommends one for each stick, from the drift
  it measured plus a margin, with a button to copy them. If a stick rests too far off
  centre for a dead zone to help, it says so instead. The test report has them too.
- Installers: `.deb` and `.rpm` for Linux, `.dmg` for macOS and `.msi` for Windows. The
  Linux packages are signed with an OpenPGP key, and the `.dmg` is signed and notarized,
  so macOS opens it without a warning. The `.msi` is not signed. The `.dmg` replaces the
  macOS `.tar.gz`.
- The Windows app has its icon and includes the Visual C++ runtime, so it also starts on
  a PC that doesn't have that installed.
- Unit tests for the circularity, polling-rate, orientation, button-test and graph
  calculations, and for the test report.

### Changed

- The side panel is split into tabs (Sticks, Buttons, Motion, Touchpad, Rumble)
  instead of one long scrolling list. Ctrl+1 to Ctrl+5 switch tabs (also in the View
  menu), starting a test opens its tab, and Motion and Touchpad are greyed out for
  controllers without them. The trigger readouts and peaks are on the Buttons tab.

### Fixed

- Drift and polling-rate results are cleared when you switch controllers, instead of
  staying on screen as if they belonged to the new one.

## [0.1.0] - 2026-12-21

The first release.

### Added

- Controller list for USB and Bluetooth controllers, showing type, USB VID:PID and
  battery level.
- Live view of every button, both sticks, both triggers and the back paddles.
- Stick dead-zone slider, with the dead zone drawn on each stick.
- 3-second stick drift test (Ctrl+D).
- Trigger range with peak markers, to check that a full press reaches 100%.
- Rumble test for the main motors (Ctrl+R) and the Xbox trigger motors.
- Integrated title bar with File, Controller, View and Help menus. On macOS the menus
  use the system menu bar.
- About window with versions, environment details, licenses and a "Copy details"
  button for bug reports (F1).
- App icon.
- Native executables for Linux (x64), macOS (Apple Silicon) and Windows (x64), built
  with GraalVM and StaticFX. The Linux executable has SDL 3.4.22 built in; the macOS
  and Windows archives ship the SDL3 library next to the executable.
- GitHub Actions builds for every push and pull request, with releases published
  from version tags.

[Unreleased]: https://github.com/adriandeleon/padlab/compare/v0.2.0...HEAD
[0.2.0]: https://github.com/adriandeleon/padlab/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/adriandeleon/padlab/releases/tag/v0.1.0
