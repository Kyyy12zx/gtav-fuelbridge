package com.thegwchr.fuzzy.fuel;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Java-side contract for libfuelbridge.so. All vehicle IDs must be stable and positive. */
public final class FuelBridge {
    static { System.loadLibrary("fuelbridge"); }
    private FuelBridge() {}

    public static native double nativeUpdate(long vehicleId, double speedKmh, double elapsedSeconds, double litresPer100Km);
    public static native double nativeUpdateIdle(long vehicleId, double elapsedSeconds, double litresPerHour);
    public static native double nativeRefuel(long vehicleId, double amountLitres);
    public static native void nativeSetTank(long vehicleId, double capacityLitres, double currentLitres);
    public static native double nativeGetFuel(long vehicleId);
    public static native double nativeGetCapacity(long vehicleId);
    public static native String nativeSaveData();
    public static native int nativeLoadData(String snapshot);

    public static void saveTo(File file) throws IOException {
        if (file == null) throw new IllegalArgumentException("file == null");
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create parent directory");
        byte[] bytes = nativeSaveData().getBytes(StandardCharsets.UTF_8);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
            out.getFD().sync();
        }
    }

    public static int loadFrom(File file) throws IOException {
        if (file == null || !file.isFile()) return 0;
        long length = file.length();
        if (length > 4 * 1024 * 1024) throw new IOException("Fuel data file too large");
        byte[] bytes = new byte[(int) length];
        try (FileInputStream in = new FileInputStream(file)) {
            int offset = 0;
            while (offset < bytes.length) {
                int count = in.read(bytes, offset, bytes.length - offset);
                if (count < 0) throw new IOException("Unexpected end of fuel data");
                offset += count;
            }
        }
        int result = nativeLoadData(new String(bytes, StandardCharsets.UTF_8));
        if (result < 0) throw new IOException("Invalid fuel data snapshot: " + result);
        return result;
    }
}
