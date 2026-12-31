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
