# Changelog

All notable changes to PadLab are listed here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and PadLab uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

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
- Unit tests for the circularity, polling-rate and orientation calculations.

### Changed

- The side panel is split into tabs (Sticks, Triggers, Motion, Touchpad, Rumble)
  instead of one long scrolling list. Ctrl+1 to Ctrl+5 switch tabs (also in the View
  menu), starting a test opens its tab, and Motion and Touchpad are greyed out for
  controllers without them.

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

[Unreleased]: https://github.com/adriandeleon/padlab/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/adriandeleon/padlab/releases/tag/v0.1.0
