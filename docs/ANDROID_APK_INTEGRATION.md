# Android APK integration findings

Target inspected: `GTA_V_NS_TRAINER_V2.3 POSTING.apk` (package `com.thegwchr.fuzzy`).

## Confirmed bridge surface

The APK contains `lib/arm64-v8a/libshv.so`. Its exported JNI entry points include:

- `GTAVNativeActivity.shvQueue(String)`
- `GTAVNativeActivity.shvReply()`
- `GTAVNativeActivity.shvEngineReady()`
- `GTAVNativeActivity.shvOnlineLocked()`
- `GTAVNativeActivity.shvTickCount()`

The native library contains a command dispatcher and vehicle-related native handlers, including `GET_VEHICLE_PED_IS_IN`, `GET_ENTITY_COORDS`, `GET_ENTITY_MODEL`, `GET_ENTITY_HEADING`, and `SET_VEHICLE_ENGINE_ON`.

## Important unknowns / blockers

- The exact command grammar accepted by `shvQueue` and the reply serialization have not yet been verified.
- A direct vehicle speed getter and a reliable engine-running getter were not found in the inspected native symbol strings. Position deltas may be a future fallback for speed, but this is not implemented or validated.
- The current FuelBridge library only models fuel values. It does not read game telemetry or call the APK's SHV queue.
- The uploaded APK is a binary, not an Android source project. Repacking requires a controlled patch, correct placement of the ARM64 library, manifest/class integration, and signing. None of those steps has been performed.

## Safe integration sequence

1. Verify the existing SHV queue command syntax and response behavior using the app's own existing command path.
2. Verify read-only player-vehicle identity/model/position data before enabling fuel drain.
3. Add validated telemetry calls to FuelController, with guards for unavailable engine, paused game, and online mode.
4. Integrate the HUD only after telemetry works; keep the original HUD and avoid duplicate fuel gauges.
5. Build, sign, and test a separate APK copy. Never overwrite the user's original APK.

No game binary or APK has been modified by this repository change.
