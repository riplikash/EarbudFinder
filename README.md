# EarbudFinder

A standalone Android app to locate misplaced wireless earbuds using Bluetooth proximity and acoustic feedback.

![EarbudFinder icon concept](assets/icon.svg)

## Intended experience

- Select an earbud or pair from connected and discoverable Bluetooth audio devices.
- Use Bluetooth signal strength (RSSI), when available, for coarse hot/cold guidance.
- Play an identifiable, repeating multi-frequency rhythmic chirp through the selected connected earbud; listen through the phone's built-in microphone for that exact signature.
- Clearly show whether Bluetooth is detected, whether the acoustic pattern is detected, and the relative strength of each. Distinguish weak signal from unavailable signal.
- Accelerate the earbud's chirp repetitions and phone vibration pulses as the measured signal strengthens. Preserve the signature within each chirp; vary the quiet gap between chirps.
- Support left/right/both when the audio route permits, with a safe volume ramp and a stop button. Stop playback if audio routes unexpectedly back to the phone.
- Process audio locally, transiently; no microphone recordings, accounts, cloud services, or telemetry required.

## Implementation plan

1. Native Android proof of concept: independently request Bluetooth media output and the built-in microphone; verify actual routing on a physical device.
2. Generate a coded, audible chirp and implement a matched detector (frequency bins plus temporal correlation). Track signal confidence and smoothed amplitude separately from background noise. Test with speech, music, appliance noise, and no target signal.
3. Add BLE advertisements/GATT RSSI where supported. Smooth readings, track stale observations, and prioritize acoustic measurements when a confident lock exists. Do not pretend RSSI or loudness gives an exact distance.
4. Add adaptive haptic and audio repetition cadence, avoiding haptic-induced microphone interference by scheduling quiet measurement windows.
5. Add a compact, glanceable interface, launcher icon, and installation behavior as below.

## Installation and launcher requirements

- Real application name, launcher activity (`MAIN`/`LAUNCHER`), and custom adaptive icon with a round/legacy fallback; no stock Android icon.
- Use the icon concept in `assets/icon.svg` as the starting point for native adaptive icon resources; include a monochrome layer for themed launchers if supported.
- Provide a first-launch option to pin EarbudFinder to the home screen when supported (Android's pinned-shortcut API requests launcher/user approval). The launcher controls automatic placement during APK installation; never claim silent placement is guaranteed.
- Verify fresh APK installation, app drawer visibility, launcher icon, and successful home-screen shortcut on physical Galaxy devices. Test the Fold's cover and unfolded postures.

## Constraints

Works only with an earbud that is powered and either emitting a detectable Bluetooth signal or connected for audio playback. Individual radio strength may represent a pair rather than a single bud. Bluetooth signal and acoustic reflections may fluctuate; guidance is relative, not a precise distance. Start at moderate audio volume, ensure the target is out of anyone's ear before increasing it, and never automatically blast maximum volume.

## References

- [Android audio routing](https://developer.android.com/reference/android/media/AudioRouting)
- [Bluetooth GATT RSSI](https://developer.android.com/reference/android/bluetooth/BluetoothGatt#readRemoteRssi())
- [Android adaptive icons](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive)
- [Pinned home-screen shortcuts](https://developer.android.com/develop/ui/compose/system/shortcuts/creating-shortcuts)

## Status

Repository initialized; app code, APK and physical-device testing are not yet complete. See [Project status](PROJECT_STATUS.md).

### Building the prototype

Open the Gradle project in Android Studio (JDK 17 and SDK 35). Alternatively the
self-contained `scripts/build-apk.sh` compiles resources and Java, runs the signal
tests and signs a development APK using SDK build-tools 35.0.0 and either
`ANDROID_HOME` or explicitly supplied `ANDROID_PLATFORM_JAR` and `ANDROID_BUILD_TOOLS`.
Use the same private development keystore for subsequent installations; CI artifacts
use ephemeral signing keys unless a persistent signing configuration is provided.
