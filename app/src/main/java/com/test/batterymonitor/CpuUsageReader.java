package com.test.batterymonitor;

import android.util.Log;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;

/**
 * Reads system-wide CPU utilization from /proc/stat.
 * This file is world-readable on most Android versions (no root needed),
 * though some OEM builds or newer Android versions may restrict it -
 * in that case readUsagePercent() returns -1 and the UI should show "Unavailable".
 */
public class CpuUsageReader {

    private static final String TAG = "CpuUsageReader";

    private long prevIdle = -1;
    private long prevTotal = -1;

    /**
     * Returns CPU usage as a percentage (0-100), or -1 if unreadable on this device.
     * Must be called repeatedly (e.g. once per second) since it computes delta between calls.
     */
    public float readUsagePercent() {
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/stat"))) {
            String line = reader.readLine(); // first line is aggregate "cpu  ..." stats
            if (line == null || !line.startsWith("cpu ")) return -1;

            String[] parts = line.trim().split("\\s+");
            // Fields: user nice system idle iowait irq softirq steal guest guest_nice
            long user = Long.parseLong(parts[1]);
            long nice = Long.parseLong(parts[2]);
            long system = Long.parseLong(parts[3]);
            long idle = Long.parseLong(parts[4]);
            long iowait = parts.length > 5 ? Long.parseLong(parts[5]) : 0;
            long irq = parts.length > 6 ? Long.parseLong(parts[6]) : 0;
            long softirq = parts.length > 7 ? Long.parseLong(parts[7]) : 0;
            long steal = parts.length > 8 ? Long.parseLong(parts[8]) : 0;

            long totalIdle = idle + iowait;
            long totalNonIdle = user + nice + system + irq + softirq + steal;
            long total = totalIdle + totalNonIdle;

            if (prevTotal < 0) {
                // first reading, nothing to diff against yet
                prevIdle = totalIdle;
                prevTotal = total;
                return -1;
            }

            long deltaTotal = total - prevTotal;
            long deltaIdle = totalIdle - prevIdle;

            prevIdle = totalIdle;
            prevTotal = total;

            if (deltaTotal <= 0) return -1;

            float usage = (1f - ((float) deltaIdle / (float) deltaTotal)) * 100f;
            return Math.max(0f, Math.min(100f, usage));

        } catch (IOException | NumberFormatException | ArrayIndexOutOfBoundsException e) {
            Log.d(TAG, "/proc/stat unreadable on this device: " + e.getMessage());
            return -1;
        }
    }

    public int getCoreCount() {
        return Runtime.getRuntime().availableProcessors();
    }
}
