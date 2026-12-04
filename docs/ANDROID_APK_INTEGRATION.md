## Player-ID export usability correction

The follow-up DEX string scan found only the five declared bridge names listed above; `shvPlayerId` is absent from `classes.dex`. The native ELF does export a JNI-named `shvPlayerId` wrapper, and its disassembly appears to resolve `PLAYER_ID` and validate a player/ped result, but there is no confirmed Java native declaration on `GTAVNativeActivity` for Java reflection to invoke. Therefore this export is not currently a usable Java bridge without adding a matching DEX declaration or another verified native call path. It still does not provide a vehicle handle, speed, or engine-running state. No runtime call was made and no APK was modified.

## Background worker purpose cross-check

A disassembly of the `pthread_create` site at approximately `0x1daac` shows its worker (`0x1db1c`) sleeps for 12, 10, and 20 seconds, then calls a helper that opens/writes a native-registration report and logs the result. Its output iterates a native-registration table and writes entries; it is not a per-frame vehicle telemetry loop. A separate worker beginning at `0x100f4` repeatedly uses `dl_iterate_phdr` and a 30,000 ms interval while inspecting loaded module metadata, which is consistent with delayed module discovery rather than vehicle telemetry. Neither worker provides a verified speed/engine-state feed or a safe Java tick schedule. No runtime call was made and no APK was modified.

## `shvPlayerId` return semantics traced

The internal routine behind the exported `shvPlayerId` wrapper resolves and calls the game natives `PLAYER_ID` and `IS_PLAYER_PLAYING`. It returns the player index only when the index passes the playing-state check; otherwise it returns `-1`. This confirms it is a player/session index, not a vehicle handle or stable vehicle identity. Combined with the missing DEX declaration, it is not a usable Java-side fuel key in the current APK. No runtime native call was made.
