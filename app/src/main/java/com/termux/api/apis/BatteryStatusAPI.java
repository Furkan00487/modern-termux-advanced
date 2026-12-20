/*
 * Adapted from termux/termux-api (GPL-3.0-only).
 * Modified for Modern Termux Advanced (2026-12-17).
 */
package com.termux.api.apis;

import static com.termux.api.util.JsonUtils.putBooleanValueIfSet;
import static com.termux.api.util.JsonUtils.putDoubleIfSet;
import static com.termux.api.util.JsonUtils.putIntegerIfSet;
import static com.termux.api.util.JsonUtils.putLongIfSet;
import static com.termux.api.util.JsonUtils.putStringIfSet;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.util.JsonWriter;

import com.termux.api.TermuxApiReceiver;
import com.termux.api.util.ResultReturner;
import com.termux.api.util.ResultReturner.ResultJsonWriter;
import com.termux.shared.logger.Logger;

import java.io.IOException;

/**
 * Reads current battery state from sticky {@link Intent#ACTION_BATTERY_CHANGED} and
 * {@link BatteryManager} and writes an upstream-compatible JSON object.
 */
public class BatteryStatusAPI {

    private static final String LOG_TAG = "BatteryStatusAPI";

    public static void onReceive(TermuxApiReceiver apiReceiver, final Context context, Intent intent) {
        Logger.logDebug(LOG_TAG, "onReceive");

        ResultReturner.returnData(apiReceiver, intent, new ResultJsonWriter() {
            @Override
            public void writeJson(JsonWriter out) throws Exception {
                writeBatteryStatusJson(context, out);
            }
        });
    }

    public static void writeBatteryStatusJson(Context context, JsonWriter out) throws IOException {
        if (context == null || out == null) return;

        Context appContext = context.getApplicationContext();
        ApplicationInfo appInfo = appContext != null ? appContext.getApplicationInfo() : context.getApplicationInfo();
        int targetSdkVersion = appInfo != null ? appInfo.targetSdkVersion : Build.VERSION_CODES.P;

        Intent batteryStatus = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        BatteryManager batteryManager = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);

        writeBatteryStatusJson(batteryStatus, batteryManager, targetSdkVersion, out);
    }

    public static void writeBatteryStatusJson(Intent batteryStatus, BatteryManager batteryManager,
                                              int targetSdkVersion, JsonWriter out) throws IOException {
        out.beginObject();

        if (batteryStatus != null) {
            if (batteryStatus.hasExtra(BatteryManager.EXTRA_PRESENT)) {
                putBooleanValueIfSet(out, "present", batteryStatus.getBooleanExtra(BatteryManager.EXTRA_PRESENT, false));
            }

            String technology = batteryStatus.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
            if (technology != null && !technology.isEmpty()) {
                putStringIfSet(out, "technology", technology);
            }

            if (batteryStatus.hasExtra(BatteryManager.EXTRA_HEALTH)) {
                putStringIfSet(out, "health", mapHealth(batteryStatus.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)));
            }

            if (batteryStatus.hasExtra(BatteryManager.EXTRA_PLUGGED)) {
                putStringIfSet(out, "plugged", mapPlugged(batteryStatus.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)));
            }

            if (batteryStatus.hasExtra(BatteryManager.EXTRA_STATUS)) {
                putStringIfSet(out, "status", mapStatus(batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1)));
            }

            if (batteryStatus.hasExtra(BatteryManager.EXTRA_TEMPERATURE)) {
                int rawTemp = batteryStatus.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
                if (rawTemp != Integer.MIN_VALUE) {
                    double batteryTemperature = Math.round(((double) rawTemp / 10.0d) * 10.0d) / 10.0d;
                    putDoubleIfSet(out, "temperature", batteryTemperature);
                }
            }

            if (batteryStatus.hasExtra(BatteryManager.EXTRA_VOLTAGE)) {
                int batteryVoltage = batteryStatus.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
                if (batteryVoltage >= 0) {
                    // Some devices report voltage in V instead of mV.
                    if (batteryVoltage < 100) {
                        Logger.logVerbose(LOG_TAG, "Fixing voltage from " + batteryVoltage + " to " + (batteryVoltage * 1000));
                        batteryVoltage = batteryVoltage * 1000;
                    }
                    putIntegerIfSet(out, "voltage", batteryVoltage);
                }
            }
        }

        Integer batteryCurrentNow = getIntProperty(batteryManager, targetSdkVersion, BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        if (batteryCurrentNow != null && Math.abs(batteryCurrentNow / 1000) < 1) {
            Logger.logVerbose(LOG_TAG, "Fixing current_now from " + batteryCurrentNow + " to " + (batteryCurrentNow * 1000));
            batteryCurrentNow = batteryCurrentNow * 1000;
        }

        putIntegerIfSet(out, "current", batteryCurrentNow);
        putIntegerIfSet(out, "current_average", getIntProperty(batteryManager, targetSdkVersion, BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE));
        putIntegerIfSet(out, "percentage", getIntProperty(batteryManager, targetSdkVersion, BatteryManager.BATTERY_PROPERTY_CAPACITY));

        if (batteryStatus != null) {
            if (batteryStatus.hasExtra(BatteryManager.EXTRA_LEVEL)) {
                int batteryLevel = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                if (batteryLevel >= 0) {
                    putIntegerIfSet(out, "level", batteryLevel);
                }
            }

            if (batteryStatus.hasExtra(BatteryManager.EXTRA_SCALE)) {
                int batteryScale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (batteryScale > 0) {
                    putIntegerIfSet(out, "scale", batteryScale);
                }
            }
        }

        putIntegerIfSet(out, "charge_counter", getIntProperty(batteryManager, targetSdkVersion, BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER));
        putLongIfSet(out, "energy", getLongProperty(batteryManager, BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                batteryStatus != null && batteryStatus.hasExtra(BatteryManager.EXTRA_CYCLE_COUNT)) {
            int batteryCycle = batteryStatus.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1);
            putIntegerIfSet(out, "cycle", batteryCycle >= 0 ? batteryCycle : null);
        }

        out.endObject();
    }

    private static String mapHealth(int health) {
        switch (health) {
            case BatteryManager.BATTERY_HEALTH_COLD:
                return "COLD";
            case BatteryManager.BATTERY_HEALTH_DEAD:
                return "DEAD";
            case BatteryManager.BATTERY_HEALTH_GOOD:
                return "GOOD";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT:
                return "OVERHEAT";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE:
                return "OVER_VOLTAGE";
            case BatteryManager.BATTERY_HEALTH_UNKNOWN:
                return "UNKNOWN";
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE:
                return "UNSPECIFIED_FAILURE";
            default:
                return Integer.toString(health);
        }
    }

    private static String mapPlugged(int pluggedInt) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                pluggedInt == BatteryManager.BATTERY_PLUGGED_DOCK) {
            return "PLUGGED_DOCK";
        }
        switch (pluggedInt) {
            case 0:
                return "UNPLUGGED";
            case BatteryManager.BATTERY_PLUGGED_AC:
                return "PLUGGED_AC";
            case BatteryManager.BATTERY_PLUGGED_USB:
                return "PLUGGED_USB";
            case BatteryManager.BATTERY_PLUGGED_WIRELESS:
                return "PLUGGED_WIRELESS";
            default:
                return "PLUGGED_" + pluggedInt;
        }
    }

    private static String mapStatus(int status) {
        switch (status) {
            case BatteryManager.BATTERY_STATUS_CHARGING:
                return "CHARGING";
            case BatteryManager.BATTERY_STATUS_DISCHARGING:
                return "DISCHARGING";
            case BatteryManager.BATTERY_STATUS_FULL:
                return "FULL";
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING:
                return "NOT_CHARGING";
            case BatteryManager.BATTERY_STATUS_UNKNOWN:
                return "UNKNOWN";
            default:
                Logger.logError(LOG_TAG, "Invalid BatteryManager.EXTRA_STATUS value: " + status);
                return "UNKNOWN";
        }
    }

    private static Integer getIntProperty(BatteryManager batteryManager, int targetSdkVersion, int id) {
        if (batteryManager == null) return null;
        int value = batteryManager.getIntProperty(id);
        if (targetSdkVersion < Build.VERSION_CODES.P)
            return value != 0 ? value : null;
        else
            return value != Integer.MIN_VALUE ? value : null;
    }

    private static Long getLongProperty(BatteryManager batteryManager, int id) {
        if (batteryManager == null) return null;
        long value = batteryManager.getLongProperty(id);
        return value != Long.MIN_VALUE ? value : null;
    }

}
