## Player-ID export usability correction

The follow-up DEX string scan found only the five declared bridge names listed above; `shvPlayerId` is absent from `classes.dex`. The native ELF does export a JNI-named `shvPlayerId` wrapper, and its disassembly appears to resolve `PLAYER_ID` and validate a player/ped result, but there is no confirmed Java native declaration on `GTAVNativeActivity` for Java reflection to invoke. Therefore this export is not currently a usable Java bridge without adding a matching DEX declaration or another verified native call path. It still does not provide a vehicle handle, speed, or engine-running state. No runtime call was made and no APK was modified.

## Background worker purpose cross-check

A disassembly of the `pthread_create` site at approximately `0x1daac` shows its worker (`0x1db1c`) sleeps for 12, 10, and 20 seconds, then calls a helper that opens/writes a native-registration report and logs the result. Its output iterates a native-registration table and writes entries; it is not a per-frame vehicle telemetry loop. A separate worker beginning at `0x100f4` repeatedly uses `dl_iterate_phdr` and a 30,000 ms interval while inspecting loaded module metadata, which is consistent with delayed module discovery rather than vehicle telemetry. Neither worker provides a verified speed/engine-state feed or a safe Java tick schedule. No runtime call was made and no APK was modified.

## `shvPlayerId` return semantics traced

The internal routine behind the exported `shvPlayerId` wrapper resolves and calls the game natives `PLAYER_ID` and `IS_PLAYER_PLAYING`. It returns the player index only when the index passes the playing-state check; otherwise it returns `-1`. This confirms it is a player/session index, not a vehicle handle or stable vehicle identity. Combined with the missing DEX declaration, it is not a usable Java-side fuel key in the current APK. No runtime native call was made.

## Expanded read-native inventory

A complete unique-string inventory of the target `libshv.so` shows additional read-side native names: `GET_PLAYER_PED`, `GET_PLAYER_PED_SCRIPT_INDEX`, `GET_ENTITY_TYPE`, `GET_CLOSEST_VEHICLE`, `GET_FIRST_BLIP_INFO_ID`, `GET_BLIP_INFO_ID_COORD`, `GET_GROUND_Z_FOR_3D_COORD`, and `IS_WAYPOINT_ACTIVE`, alongside the previously identified `PLAYER_ID`, `GET_VEHICLE_PED_IS_IN`, `GET_ENTITY_COORDS`, `GET_ENTITY_MODEL`, and `GET_ENTITY_HEADING`. This makes a possible player-ped → current-vehicle lookup path worth tracing, but the string inventory alone does not show how to invoke it or serialize its result to Java. `GET_CLOSEST_VEHICLE` is not a safe substitute for the player's occupied vehicle. No `GET_ENTITY_SPEED`, velocity query, or engine-running query name appears in the inventory; `SET_ENTITY_VELOCITY` is a mutation native, not a speed reader. Next step is to trace the current-vehicle lookup's call sites and determine whether they belong only to trainer actions or can be reached by a read-only API. No runtime calls were made.

## Read-native string region is outside the ELF section table

A follow-up mapping of the read-native strings found that several occurrences (including `GET_PLAYER_PED`, `GET_VEHICLE_PED_IS_IN`, `GET_ENTITY_COORDS`, and `GET_ENTITY_TYPE`) are stored at file offsets around `0x28720`–`0x2a274`. These offsets fall in an additional executable `PT_LOAD` segment (file offset `0x28000`, virtual address `0x78000`) that has no corresponding named section in the ELF section table. The normal `.text` section ends before this region, and the available `llvm-objdump` section-based disassembly does not decode it. This explains why ordinary section/string cross-reference inspection did not reveal call sites. The strings' presence in an executable segment is not, by itself, proof of a callable read API or a Java bridge. Further analysis requires disassembling this raw AArch64 load segment and tracing its references; until then, no current-vehicle/speed/engine-state feed is confirmed. No runtime calls were made and no APK was modified.


## Hidden executable segment disassembly: native dispatch and vehicle reads

The unsectioned executable load segment was extracted into a temporary ELF object and disassembled as AArch64. This exposed real call sites rather than only string occurrences. Several internal routines call the native-dispatch helper at virtual address approximately `0x1d62c`, passing (in registers) a native-name pointer, an argument-buffer pointer, an argument count, a result-buffer pointer, and a result count. The helper validates the argument count, invokes an internal function pointer, and copies returned values into the caller's result buffer. This establishes that the hidden segment contains code actively dispatching game natives; it is not merely a string table.

One internal routine calls `GET_PLAYER_PED`, passes the returned ped into `GET_VEHICLE_PED_IS_IN`, then checks the returned entity and invokes other vehicle-related natives. Another routine invokes `GET_ENTITY_COORDS` with a three-value result buffer. These are internal trainer/action code paths in the hidden segment. No exported JNI method or existing DEX call site was found that exposes these results to Java, so this does not yet provide the fuel system with a safe telemetry interface. No `GET_ENTITY_SPEED` or engine-running read was established. The temporary disassembly was analysis-only; no APK or runtime state was modified.

## Android application integration audit

The current repository tree contains the standalone fuel library sources and a CI workflow, but no Android application module, Gradle settings/build files, manifest, or source for `GTAVNativeActivity`. The existing `ShvBridge` class is therefore only an adapter source file; it is not compiled into or called by the target APK.

The current workflow compiles Java sources for validation, syntax-checks C++, builds `libfuelbridge.so`, and uploads that shared library. It does not package an APK, merge DEX, add a `System.loadLibrary` call, modify the activity lifecycle, or sign an APK. A successful workflow run proves only that the standalone ARM64 library builds.

Consequently, the remaining integration cannot be completed safely from this repository alone. It requires the original Android app project (preferred), or a reproducible APK modification pipeline with DEX editing/building and signing, plus a verified main-thread/game-tick path that can expose current vehicle identity, speed, and engine state. The hidden SHV native-dispatch routines found above are internal trainer paths, not an established Java telemetry API. No command grammar or native call has been guessed, and no APK was modified.


## APK-only route when the developer does not publish source

The absence of the developer's Android source does not make all modification impossible. The remaining route is reverse-engineering and rebuilding the supplied APK, while preserving its package identity and native ABI:

1. Keep the original APK private and verify its SHA-256 before analysis.
2. Use a pinned APK inspection/decompilation toolchain (Android build-tools, apktool, and smali/baksmali) in an isolated CI job.
3. Identify the actual activity lifecycle and a safe game-thread/tick callback from DEX/native evidence before adding any polling or game-native calls.
4. Add the fuel library and Java bridge only after the telemetry interface is proven. Avoid guessing SHV command syntax or calling native functions from an arbitrary thread.
5. Rebuild, align, sign with a new test key, then verify APK structure, ARM64 library placement, DEX references, and signature. The modified APK will not retain the developer's original signing identity, so it may not install as an update over the original; a separate install or uninstall/reinstall may be required.

The public repository must not be used to store the user's original APK or private download credentials. A future CI workflow needs a private, authorized way to supply the APK (for example, a private artifact store or a temporary authenticated download), and must never print credentials into logs.

This is a feasible investigation path, not a completed integration. The current environment has not yet established a verified game-tick hook or vehicle speed/engine-state feed. Until those are proven, a rebuilt APK would not honestly qualify as a working fuel-system port. No APK was modified by this documentation update.


## Re-uploaded target APK integrity and inventory (2026-12-04)

A fresh user-provided copy of `GTA_V_NS_TRAINER_V2.3 POSTING.apk` was inspected read-only. SHA-256: `f60b4fa8217d688b36096b9ed9847b0a5d5670c1993b7c88827f43622a6bcb24`. The file is 80 MiB and passes ZIP integrity testing. It contains five DEX files (`classes.dex` through `classes5.dex`) and ARM64 native libraries including `libshv.so` (174,780 bytes) and `libgtav.so` (70,896,712 bytes). The extracted `libshv.so` SHA-256 is `c027739aafde271720a958b7f653037383660d3b79d7d35ca0820766ea21c8ca`.

The five expected SHV bridge method names (`shvQueue`, `shvReply`, `shvEngineReady`, `shvOnlineLocked`, `shvTickCount`) are present in DEX strings, and corresponding JNI exports are present in `libshv.so`. This is consistent with the earlier static audit. The APK has no `META-INF/` signature entries in its ZIP listing; this observation alone is not a complete signature verification. The local environment still has no apktool, smali/baksmali, apksigner, or zipalign executable, so no safe DEX edit, APK rebuild, or signing was performed. The APK remains unchanged.
