package com.test.batterymonitor;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private TextView txtElapsed, txtBatteryDrop, txtTempPeak, txtTempZone;
    private TextView txtRamDetail, txtCpuCores, txtCpuUnavailable;
    private GraphView graphBattery, graphTemp, graphRam, graphCpu;
    private Button btnStartStop;

    private boolean running = false;
    private long startTimeMs = 0;
    private int startBatteryPct = -1;
    private float peakTempC = -1f;

    private int currentBatteryPct = -1;
    private float currentTempC = -1f;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private Runnable metricsTicker;
    private BroadcastReceiver batteryReceiver;

    private CpuUsageReader cpuUsageReader;
    private ActivityManager activityManager;

    private static final float TEMP_WARM = 38f;
    private static final float TEMP_HOT = 42f;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        txtElapsed = findViewById(R.id.txtElapsed);
        txtBatteryDrop = findViewById(R.id.txtBatteryDrop);
        txtTempPeak = findViewById(R.id.txtTempPeak);
        txtTempZone = findViewById(R.id.txtTempZone);
        txtRamDetail = findViewById(R.id.txtRamDetail);
        txtCpuCores = findViewById(R.id.txtCpuCores);
        txtCpuUnavailable = findViewById(R.id.txtCpuUnavailable);

        graphBattery = findViewById(R.id.graphBattery);
        graphTemp = findViewById(R.id.graphTemp);
        graphRam = findViewById(R.id.graphRam);
        graphCpu = findViewById(R.id.graphCpu);

        btnStartStop = findViewById(R.id.btnStartStop);

        cpuUsageReader = new CpuUsageReader();
        activityManager = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);

        setupGraphs();

        batteryReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                int tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);

                if (level >= 0 && scale > 0) {
                    currentBatteryPct = Math.round((level / (float) scale) * 100f);
                }
                if (tempTenths >= 0) {
                    currentTempC = tempTenths / 10f;
                }
            }
        };
        registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));

        btnStartStop.setOnClickListener(v -> {
            if (!running) {
                startSession();
            } else {
                stopSession();
            }
        });
    }

    private void setupGraphs() {
        graphBattery.setMaxPoints(120);
        graphBattery.setFixedRange(0, 100);
        graphBattery.setLineColor(Color.parseColor("#007AFF"));
        graphBattery.setUnitLabel("%");

        graphTemp.setMaxPoints(120);
        graphTemp.setFixedRange(25, 50);
        graphTemp.setUnitLabel("°C");
        graphTemp.setColorFunction(this::colorForTemp);

        graphRam.setMaxPoints(120);
        graphRam.setFixedRange(0, 100);
        graphRam.setLineColor(Color.parseColor("#AF52DE"));
        graphRam.setUnitLabel("%");

        graphCpu.setMaxPoints(120);
        graphCpu.setFixedRange(0, 100);
        graphCpu.setLineColor(Color.parseColor("#FF9500"));
        graphCpu.setUnitLabel("%");

        txtCpuCores.setText(cpuUsageReader.getCoreCount() + " cores");
    }

    private int colorForTemp(float tempC) {
        if (tempC >= TEMP_HOT) return Color.parseColor("#FF3B30"); // red
        if (tempC >= TEMP_WARM) return Color.parseColor("#FF9500"); // orange
        return Color.parseColor("#34C759"); // green
    }

    private void startSession() {
        running = true;
        startTimeMs = System.currentTimeMillis();
        startBatteryPct = currentBatteryPct;
        peakTempC = currentTempC;

        graphBattery.clear();
        graphTemp.clear();
        graphRam.clear();
        graphCpu.clear();
        cpuUsageReader = new CpuUsageReader(); // reset delta baseline

        btnStartStop.setText("STOP MONITORING");
        btnStartStop.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(Color.parseColor("#FF3B30")));

        metricsTicker = new Runnable() {
            @Override
            public void run() {
                if (!running) return;
                tick();
                uiHandler.postDelayed(this, 1000);
            }
        };
        uiHandler.post(metricsTicker);
    }

    private void stopSession() {
        running = false;
        btnStartStop.setText("START MONITORING");
        btnStartStop.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(Color.parseColor("#34C759")));
    }

    private void tick() {
        long elapsed = System.currentTimeMillis() - startTimeMs;
        long mins = (elapsed / 1000) / 60;
        long secs = (elapsed / 1000) % 60;
        txtElapsed.setText(String.format("Elapsed: %02d:%02d", mins, secs));

        // Battery
        if (currentBatteryPct >= 0) {
            graphBattery.addValue(currentBatteryPct);
            if (startBatteryPct >= 0) {
                int drop = startBatteryPct - currentBatteryPct;
                txtBatteryDrop.setText("Δ " + drop + "%");
            }
        }

        // Temperature
        if (currentTempC >= 0) {
            graphTemp.addValue(currentTempC);
            if (currentTempC > peakTempC) peakTempC = currentTempC;
            txtTempPeak.setText(String.format("Peak: %.1f °C", peakTempC));

            if (currentTempC >= TEMP_HOT) {
                txtTempZone.setText("Hot - thermal throttling likely");
                txtTempZone.setTextColor(Color.parseColor("#FF3B30"));
            } else if (currentTempC >= TEMP_WARM) {
                txtTempZone.setText("Warm");
                txtTempZone.setTextColor(Color.parseColor("#FF9500"));
            } else {
                txtTempZone.setText("Normal");
                txtTempZone.setTextColor(Color.parseColor("#34C759"));
            }
        }

        // RAM
        ActivityManager.MemoryInfo memInfo = new ActivityManager.MemoryInfo();
        activityManager.getMemoryInfo(memInfo);
        long totalMem = memInfo.totalMem;
        long availMem = memInfo.availMem;
        long usedMem = totalMem - availMem;
        float usedPct = (usedMem / (float) totalMem) * 100f;

        graphRam.addValue(usedPct);
        txtRamDetail.setText(String.format("%.1f / %.1f GB",
                usedMem / 1073741824f, totalMem / 1073741824f));

        // CPU
        float cpuUsage = cpuUsageReader.readUsagePercent();
        if (cpuUsage >= 0) {
            graphCpu.addValue(cpuUsage);
            txtCpuUnavailable.setText("");
        } else {
            txtCpuUnavailable.setText("CPU stats restricted on this device/Android version");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (batteryReceiver != null) {
            unregisterReceiver(batteryReceiver);
        }
    }
}
