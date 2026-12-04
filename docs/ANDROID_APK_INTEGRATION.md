# Android APK integration findings

Target inspected: `GTA_V_NS_TRAINER_V2.3 POSTING.apk` (package `com.thegwchr.fuzzy`).

## Confirmed bridge surface

The APK contains `lib/arm64-v8a/libshv.so`. The DEX class `com.thegwchr.fuzzy.GTAVNativeActivity` declares these methods as public static native:

- `shvQueue(String)`
- `shvReply()`
- `shvEngineReady()`
- `shvOnlineLocked()`
- `shvTickCount()`

The JNI exports in `libshv.so` match those method names. A scan of all DEX code items found no Java invoke-static/invoke-static-range call sites for `shvQueue`, `shvReply`, `shvEngineReady`, or `shvTickCount`. This means the bridge is exposed to Java but is not called by the APK's existing Java bytecode. An added Java integration layer would need to call it explicitly and respect the game's activity/lifecycle.

The DEX method descriptors were independently decoded: `shvQueue(String)` returns `void` (`(Ljava/lang/String;)V`), `shvReply()` returns `String`, `shvEngineReady()` and `shvOnlineLocked()` return `boolean`, and `shvTickCount()` returns `int`. All five methods have DEX access flags `0x109` (public, static, native), so the reflection adapter can invoke them with a null receiver. `shvQueue` returning normally only confirms that the JNI call returned; it is not an acknowledgement that a command was accepted or completed. The APK contains status/error responses including `err native engine not ready`, `err game paused`, `err native trainer unavailable`, `err trainer busy`, and `err offline only`. These confirm asynchronous/stateful command handling, but do not establish the exact command grammar.

## Native command evidence

The native library contains vehicle-related native handlers including `GET_VEHICLE_PED_IS_IN`, `GET_ENTITY_COORDS`, `GET_ENTITY_MODEL`, `GET_ENTITY_HEADING`, and `SET_VEHICLE_ENGINE_ON`. It also contains command/reply strings for existing trainer actions, such as vehicle model usage and queued/unsupported responses.

Static string inspection confirms trainer command families for status/player state, weather/time, teleport/waypoint, vehicle spawn/fix/delete/destroy, engine toggle, and vehicle/player protection. This is evidence of an existing dispatcher, not proof that arbitrary read-only native queries are supported. No command was executed during this inspection.

## Java adapter and lifecycle checks

The APK's DEX also confirms `GTAVNativeActivity.onCreate(Bundle)`, `onResume()`, `onPause()`, and `onDestroy()` are instance lifecycle methods. The current `ShvBridge` adapter resolves the five public static native bridge methods by reflection and deliberately does not invent command strings. It is not yet attached to an activity lifecycle or called by the game, because doing so before queue semantics and thread ownership are known could interfere with gameplay.

## Still unverified

- Exact command grammar, argument encoding, and reply serialization.
- Whether read-only vehicle native results can be returned reliably through the Java queue.
- Direct vehicle speed and reliable engine-running telemetry. Neither has been confirmed as an exposed query.
- Correct Java thread/lifecycle point for polling and consuming replies.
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

## Additional native queue restriction finding

A follow-up AArch64 disassembly traced the literals `status`, `ping`, `pos`, `state`, `player`, and `online` to a native string-comparison branch gated by an internal state flag. The branch returns an allow/deny result after comparing the supplied text against this small set. This is consistent with an online-lock command allowlist, not proof that these are telemetry request commands or that they return vehicle data. In particular, `pos` and `player` must not be treated as vehicle speed/engine queries without observing their dispatcher handlers and reply serialization.

This narrows the next reverse-engineering target to the queue dispatch path and its reply producer. No command has been sent to the game, and no APK modification or runtime test has been performed.

## Follow-up: native parser behavior

Further AArch64 control-flow inspection shows that the allowlist check is used in two paths: a newline-delimited local IPC receive loop and a second internal command-processing path. The command parser splits input on spaces, tabs, and carriage returns before dispatching tokens. Its explicit `ping` branch constructs the literal reply `ok pong`. This confirms that at least one short command/reply exchange exists, but it does not establish a vehicle telemetry command.

The `status` branch enters a separate multi-step status formatter, while the parser also has branches for other short command names. Their output fields and any relationship to vehicle natives remain unverified. Do not send guessed `pos`, `player`, or `state` commands from the fuel integration until their handlers and reply format are traced. No runtime command was sent to the game.

## Correction after dispatcher cross-reference

A further cross-reference check found that the six literals discussed above are referenced by the state-gated allowlist function at approximately `0x1e438`; this function only returns an allow/deny boolean. It does not construct a reply. The separate trainer command dispatcher has a generic `err unknown command:` fallback, but no verified cross-reference connects the allowlist token `ping` to a `pong` reply, or connects `status` to vehicle telemetry. Therefore the earlier interpretation that `ping` had a confirmed `ok pong` response is withdrawn. Treat all six tokens as unverified for telemetry until a direct handler-to-reply path is established. No game command was sent.

## JNI queue/reply ownership confirmed

A direct disassembly of the exported JNI wrappers confirms the bridge mechanics. `shvQueue(String)` obtains the Java UTF string, resolves/calls the native `shv_engine_push` function, then releases the UTF string; the Java method has no return value. `shvReply()` resolves/calls `shv_engine_reply_copy`, converts the returned native C string to a Java string, and frees the copied native buffer. This confirms a push/poll-style interface with copied reply ownership, but it does not reveal whether replies are correlated to individual requests, whether polling consumes them, or the accepted command grammar. Integration must not assume request IDs or one-reply-per-command semantics.

## Loopback IPC evidence

The APK's `libshv.so` imports the socket APIs `socket`, `setsockopt`, `bind`, `listen`, `accept`, `recvfrom`, and `sendto`. Its strings include `ipc: listening on 127.0.0.1:%d`, plus a listen-failure diagnostic. This is strong static evidence that SHV has a loopback-only IPC listener in addition to its JNI queue/reply surface. The actual runtime port, transport used by each JNI method, message framing, and relationship between this listener and the trainer dispatcher are not yet established. No socket connection or command was attempted.

This provides a more concrete next target: trace the listener's bind/receive/send call sites and determine whether the Java JNI queue forwards to that same IPC channel, without guessing a port or sending test commands to the running game.

## Loopback IPC details confirmed by AArch64 call-site analysis

The socket setup in `JNI_OnLoad` is now traceable, not merely inferred from imported symbols:

- `socket(2, 1, 0)` creates an IPv4 TCP stream socket.
- The `sockaddr_in` bytes encode `127.0.0.1:27015` (port 27015 / 0x6987), followed by `listen(fd, 4)`.
- The accept loop receives data into a 4096-byte buffer, searches for newline delimiters, and handles one line at a time.
- A response is sent on the accepted connection with a newline terminator.
- Before dispatch, the server checks the state-gated allowlist; the earlier six-token list is therefore a server-side gate, not evidence of a vehicle-query API.

The JNI `shvQueue(String)` wrapper independently resolves and calls `shv_engine_push`; `shvReply()` independently resolves and calls `shv_engine_reply_copy`. Static evidence does not yet prove that this JNI queue is the same path as the TCP listener, nor whether a command pushed through JNI is processed by the same dispatcher. The port and framing are documented for analysis only; no client connection or command has been attempted against the game.

## Vehicle telemetry native coverage check

A targeted string-table scan of the target `libshv.so` confirms registrations/resolution names for `GET_VEHICLE_PED_IS_IN`, `GET_ENTITY_COORDS`, `GET_ENTITY_MODEL`, and `GET_ENTITY_HEADING`, alongside many vehicle mutation natives. It does not contain the expected query names `GET_ENTITY_SPEED`, `GET_ENTITY_VELOCITY`, or `GET_IS_VEHICLE_ENGINE_RUNNING`. The presence of the first group only shows those native names are referenced by SHV; it does not establish a public read-only command or a serialized reply for Java. The absence of the latter names in this library's strings is not proof the underlying game engine lacks those natives, only that this SHV binary does not visibly resolve them by those names.

Current consequence: the fuel model's required inputs (stable current vehicle handle, speed, and engine-running state) still have no verified read path. Do not call `FuelController.updateVehicle` from a timer with guessed/default values; doing so would create incorrect fuel loss or associate fuel with the wrong vehicle. The standalone ARM64 library remains a model only, not a functioning game integration.

## Existing vehicle command scope cross-check

A second targeted string-table pass found trainer-facing command/error text for vehicle operations such as `veh <model>`, `vehfix`, `vehdelete`, `vehkill`, and engine toggle responses (including `ok engine on`). The associated native-name strings include vehicle lookup/model/coordinate functions, but the discovered command strings describe trainer actions, not a documented telemetry API. In particular, the presence of an engine-toggle action does not provide the current engine-running state. These strings are not sufficient to infer a safe query command or reply schema. No command was sent and no game state was changed.

Integration remains blocked on a verified read-only telemetry path. The next valid implementation step is to obtain reliable vehicle ID, speed, and engine state from an existing game callback/native API, or from a documented SHV query response; do not repurpose mutation commands or guess command arguments.

## SHV tick entry-point cross-reference

A further disassembly cross-reference found that the exported JNI method `shvTick()` branches into an internal routine that drains a native work queue, extracts queued records, applies the state-gated command check, and dispatches accepted records through the trainer parser. The same internal routine is also reached from another native call site. This provides evidence of a native queue-processing/tick path in addition to the JNI push/poll wrappers.

What remains unproven: whether Java calls `shvTick()` on a reliable game-frame schedule, whether the queue consumed there is exactly the queue populated by `shvQueue()`, and whether any accepted command returns structured vehicle telemetry. The exported JNI method's existence alone does not establish a safe polling schedule. Do not attach it to an arbitrary Java timer or Activity callback without confirming its thread contract and lifecycle. No command was sent and no APK was modified.

## JNI tick entry implementation cross-check

The exported `Java_com_thegwchr_fuzzy_GTAVNativeActivity_shvTick` symbol is a four-byte AArch64 unconditional branch into the native queue-processing routine at approximately `0x1ad14`; it is not an empty stub. That routine performs queue synchronization, extracts queued records, applies the allowlist, and dispatches accepted records. Separate `pthread_create` call sites also exist elsewhere in the library, but this inspection has not established that they schedule this exact routine or that Java invokes `shvTick` once per rendered frame.

Consequently, the JNI method is a callable entry into queue processing, not evidence of a safe Java timer/frame callback contract. Do not add an arbitrary periodic caller: doing so could race the library's own worker or violate its expected thread ownership. A verified Activity/native lifecycle call site and thread contract are still required before wiring it into the fuel controller. No runtime call was made and no APK was modified.

## Additional JNI identity surface: player ID

The native library exports `Java_com_thegwchr_fuzzy_GTAVNativeActivity_shvPlayerId` as a four-byte branch to an internal getter (around `0x15c84`). This is a distinct JNI surface beyond the five methods previously listed. It provides a player-ID value, not a confirmed vehicle handle or persistent per-vehicle identifier. It may help correlate player/session state, but it cannot safely key fuel tanks or substitute for current-vehicle telemetry. The DEX declaration/call-site and getter semantics still need independent confirmation before use. No runtime call was made and no APK was modified.
