# Project status

2026-12-31: Public repository created. Initial product requirements and launcher icon concept recorded.

## Next step

Build a small native Android experimental app that can transmit the repeating target chirp to a connected earbud and simultaneously capture from the phone microphone. Verify both routes and detection confidence on a real device before adding the full UI. Then add Bluetooth proximity, adaptive cadence, haptics, and a home-screen shortcut.

## Acceptance checks

- [ ] Correct Bluetooth output and built-in microphone route verified.
- [ ] Recognize the target pattern in quiet/noisy rooms and show explicit no-lock state when missing.
- [ ] Strength and direction-of-change indicators follow the target, not ambient noise.
- [ ] Adaptive chirp rate and haptic feedback; stop on routing change.
- [ ] Bluetooth RSSI where supported; explicit fallback when unavailable.
- [ ] Custom adaptive app icon and launcher activity.
- [ ] Fresh install and user-approved home-screen pinning tested on Samsung launcher.
- [ ] Cover and unfolded layouts verified.
- [ ] Build reproducibly and deliver APK.

No app build or device install yet.

## 0.1.0 prototype

Implemented native Android screen, audio routing guards, coded chirp generation and recognition,
relative signal meters, BLE scan and optional radio target, left/right playback, adaptive
cadence, haptics, native launcher resources and home-screen pin request. Build workflow and
standalone DSP test harness included. BLE radio feedback depends on advertisements; GATT RSSI
polling is a future compatibility improvement. No persistent background microphone capture.

Physical test is still required: independently confirm microphone and Bluetooth routes on Samsung,
test with a real misplaced earbud and both sides of a pair, then check icon/pin behavior.

Local verification: standalone Java DSP harness passes clean/quiet/noisy chirp,
lock expiry, constant-tone and noise rejection, and cadence/RSSI monotonicity checks.
SDK 35 resource linking, Java compilation, D8 dexing, ZIP alignment and APK signing
completed successfully; APK signature verified and manifest confirms min SDK 28,
target 35, version 0.1.0, launchable MainActivity and custom adaptive icon.
First CI attempt failed because the runner had no sdkmanager; workflow now downloads
the required SDK zips and invokes the same self-contained build script.
No physical device was attached, so Bluetooth/acoustic routing, real-world results,
and launcher pinning remain unverified. Keep the delivered development signing key
private and reuse it for future APK builds; CI APKs have different signing keys.
