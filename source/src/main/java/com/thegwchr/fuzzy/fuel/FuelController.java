package com.thegwchr.fuzzy.fuel;

import java.io.File;
import java.io.IOException;

/**
 * Integration-facing facade for a future GTA vehicle telemetry hook.
 *
 * The game integration must call updateVehicle() with real vehicle telemetry.
 * This class does not discover vehicles or hook the game by itself.
 */
public final class FuelController {
    private static final double DEFAULT_CONSUMPTION_L_PER_100KM = 12.0;
    private static final double DEFAULT_IDLE_L_PER_HOUR = 1.0;

    private FuelController() {}

    /** Call once when a vehicle is first identified; keep vehicleId stable across sessions. */
    public static void registerVehicle(long vehicleId, double tankCapacityLitres) {
        if (vehicleId <= 0 || !Double.isFinite(tankCapacityLitres) || tankCapacityLitres <= 0) {
            throw new IllegalArgumentException("Invalid vehicle identity or tank capacity");
        }
        FuelBridge.nativeSetTank(vehicleId, tankCapacityLitres, tankCapacityLitres);
    }

    /**
     * Call from the game's update loop using actual speed and frame elapsed time.
     * Returns remaining fuel in litres, or a negative value if telemetry is invalid.
     */
    public static double updateVehicle(long vehicleId, double speedKmh, double elapsedSeconds,
                                       boolean engineRunning) {
        if (!Double.isFinite(speedKmh) || !Double.isFinite(elapsedSeconds) || elapsedSeconds < 0) {
            return -1.0;
        }
        if (!engineRunning) return FuelBridge.nativeGetFuel(vehicleId);
        if (speedKmh < 1.0) {
            return FuelBridge.nativeUpdateIdle(vehicleId, elapsedSeconds, DEFAULT_IDLE_L_PER_HOUR);
        }
        return FuelBridge.nativeUpdate(vehicleId, speedKmh, elapsedSeconds,
                DEFAULT_CONSUMPTION_L_PER_100KM);
    }

    /** Call only after the game confirms a successful refuelling transaction. */
    public static double addFuel(long vehicleId, double litres) {
        return FuelBridge.nativeRefuel(vehicleId, litres);
    }

    public static double getFuel(long vehicleId) {
        return FuelBridge.nativeGetFuel(vehicleId);
    }

    public static double getCapacity(long vehicleId) {
        return FuelBridge.nativeGetCapacity(vehicleId);
    }

    /** Save in the app's private files directory, supplied by the host application. */
    public static void save(File privateFile) throws IOException {
        FuelBridge.saveTo(privateFile);
    }

    /** Load saved fuel state before vehicle updates begin. */
    public static int load(File privateFile) throws IOException {
        return FuelBridge.loadFrom(privateFile);
    }
}
