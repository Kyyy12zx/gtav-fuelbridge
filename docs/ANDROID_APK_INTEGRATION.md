# Android APK integration findings

Target inspected: `GTA_V_NS_TRAINER_V2.3 POSTING.apk` (package `com.thegwchr.fuzzy`).

## Confirmed bridge surface

The APK contains `lib/arm64-v8a/libshv.so`. Exported JNI methods include:

- `GTAVNativeActivity.shvQueue(String)`
- `GTAVNativeActivity.shvReply()`
- `GTAVNativeActivity.shvEngineReady()`
- `GTAVNativeActivity.shvOnlineLocked()`
- `GTAVNativeActivity.shvTickCount()`

The `shvQueue` JNI method accepts a Java string and passes it into the native SHV engine bridge. The APK contains status/error responses including `err native engine not ready`, `err game paused`, `err native trainer unavailable`, `err trainer busy`, and `err offline only`. These confirm asynchronous/stateful command handling, but do not establish the exact command grammar.

The native library contains vehicle-related native handlers including `GET_VEHICLE_PED_IS_IN`, `GET_ENTITY_COORDS`, `GET_ENTITY_MODEL`, `GET_ENTITY_HEADING`, and `SET_VEHICLE_ENGINE_ON`.

## Additional binary evidence

Static string inspection confirms trainer command families for status/player state, weather/time, teleport/waypoint, vehicle spawn/fix/delete/destroy, engine toggle, and vehicle/player protection. Replies include coordinate and vehicle identifiers for some existing trainer actions.

This is evidence that the APK has an existing command dispatcher, not proof that arbitrary native queries are supported. No command was executed during this inspection.

## Still unverified

- Exact command grammar, argument encoding, and reply serialization.
- Whether read-only vehicle native results can be returned reliably through the Java queue.
- Direct vehicle speed and reliable engine-running telemetry. Neither has been confirmed as an exposed query.
- Actual APK repacking, signing, and runtime compatibility.

The fuel library remains a standalone model: it does not yet read game telemetry or call the SHV queue. The target APK has not been modified.

## Recent source improvement

Vehicle tank registration now uses `nativeEnsureTank`, which creates a tank only once. Repeated registration no longer refills an existing vehicle to full. The explicit `nativeSetTank` method remains available for deliberate resets.

## Next integration sequence

1. Establish queue grammar and response behavior from the app's existing command path.
2. Validate read-only vehicle identity/model/position telemetry.
3. Add guarded telemetry calls before enabling fuel consumption.
4. Integrate the fuel HUD only after telemetry works; avoid duplicate gauges.
5. Package and sign a separate APK copy, then test it without overwriting the original.
