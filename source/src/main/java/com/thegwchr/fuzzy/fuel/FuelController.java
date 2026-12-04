package com.thegwchr.fuzzy.fuel;

import java.io.File;
import java.io.IOException;

/** Facade for a future GTA vehicle telemetry hook; does not hook the game itself. */
public final class FuelController {
    private static final double DEFAULT_CONSUMPTION_L_PER_100KM = 12.0;
    private static final double DEFAULT_IDLE_L_PER_HOUR = 1.0;

    private FuelController() {}

    /** Safe to call repeatedly: an existing vehicle tank is not reset. */
    public static void registerVehicle(long vehicleId, double tankCapacityLitres) {
        if (vehicleId <= 0 || !Double.isFinite(tankCapacityLitres) || tankCapacityLitres <= 0) {
            throw new IllegalArgumentException("Invalid vehicle identity or tank capacity");
        }
        FuelBridge.nativeEnsureTank(vehicleId, tankCapacityLitres);
    }

    public static double updateVehicle(long vehicleId, double speedKmh, double elapsedSeconds,
                                       boolean engineRunning) {
        if (vehicleId <= 0 || !Double.isFinite(speedKmh) || !Double.isFinite(elapsedSeconds) || elapsedSeconds < 0) {
            return -1.0;
        }
        if (!engineRunning) return FuelBridge.nativeGetFuel(vehicleId);
        if (speedKmh < 1.0) {
            return FuelBridge.nativeUpdateIdle(vehicleId, elapsedSeconds, DEFAULT_IDLE_L_PER_HOUR);
        }
        return FuelBridge.nativeUpdate(vehicleId, speedKmh, elapsedSeconds,
                DEFAULT_CONSUMPTION_L_PER_100KM);
    }

    public static double addFuel(long vehicleId, double litres) {
        return FuelBridge.nativeRefuel(vehicleId, litres);
    }

    public static double getFuel(long vehicleId) { return FuelBridge.nativeGetFuel(vehicleId); }
    public static double getCapacity(long vehicleId) { return FuelBridge.nativeGetCapacity(vehicleId); }
    public static void save(File privateFile) throws IOException { FuelBridge.saveTo(privateFile); }
    public static int load(File privateFile) throws IOException { return FuelBridge.loadFrom(privateFile); }
}
