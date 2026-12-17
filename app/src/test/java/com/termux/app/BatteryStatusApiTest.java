package com.termux.app;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.BatteryManager;
import android.os.Build;
import android.util.JsonWriter;

import com.termux.api.TermuxApiReceiver;
import com.termux.api.apis.BatteryStatusAPI;
import com.termux.api.util.JsonUtils;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowBatteryManager;

import java.io.StringWriter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = Build.VERSION_CODES.P, application = Application.class)
public class BatteryStatusApiTest {

    @Test
    public void batteryStatusApiAndUtilClassesArePresent() {
        assertNotNull(TermuxApiReceiver.class);
        assertNotNull(BatteryStatusAPI.class);
        assertNotNull(JsonUtils.class);
    }

    @Test
    public void batteryStatusScriptUsesModernApiHelperAndSupportsHelp() {
        String script = TermuxInstaller.getTermuxBatteryStatusScriptContent();
        assertTrue(script.startsWith("#!/data/data/com.termux/files/usr/bin/sh\n"));
        assertTrue(script.contains("Modern Termux"));
        assertTrue(script.contains("SCRIPTNAME=termux-battery-status"));
        assertTrue(script.contains("while getopts :h option"));
        assertTrue(script.contains("exec \"/data/data/com.termux/files/usr/libexec/modern-termux-api\" BatteryStatus"));
    }

    @Test
    public void writesExpectedBatteryStatusJsonAndOmitsCycleBeforeAndroid14() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        BatteryManager batteryManager = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        ShadowBatteryManager shadowBatteryManager = Shadows.shadowOf(batteryManager);
        shadowBatteryManager.setIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW, -450);
        shadowBatteryManager.setIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE, -400000);
        shadowBatteryManager.setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, 82);
        shadowBatteryManager.setIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER, 3650000);
        shadowBatteryManager.setLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER, 123456789L);

        Intent batteryIntent = new Intent(Intent.ACTION_BATTERY_CHANGED);
        batteryIntent.putExtra(BatteryManager.EXTRA_PRESENT, true);
        batteryIntent.putExtra(BatteryManager.EXTRA_TECHNOLOGY, "Li-poly");
        batteryIntent.putExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD);
        batteryIntent.putExtra(BatteryManager.EXTRA_PLUGGED, BatteryManager.BATTERY_PLUGGED_USB);
        batteryIntent.putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_CHARGING);
        batteryIntent.putExtra(BatteryManager.EXTRA_TEMPERATURE, 315);
        batteryIntent.putExtra(BatteryManager.EXTRA_VOLTAGE, 4);
        batteryIntent.putExtra(BatteryManager.EXTRA_LEVEL, 82);
        batteryIntent.putExtra(BatteryManager.EXTRA_SCALE, 100);

        StringWriter sw = new StringWriter();
        try (JsonWriter writer = new JsonWriter(sw)) {
            BatteryStatusAPI.writeBatteryStatusJson(batteryIntent, batteryManager, Build.VERSION_CODES.P, writer);
        }

        JSONObject json = new JSONObject(sw.toString());
        assertTrue(json.getBoolean("present"));
        assertEquals("Li-poly", json.getString("technology"));
        assertEquals("GOOD", json.getString("health"));
        assertEquals("PLUGGED_USB", json.getString("plugged"));
        assertEquals("CHARGING", json.getString("status"));
        assertEquals(31.5d, json.getDouble("temperature"), 0.001d);
        assertEquals(4000, json.getInt("voltage"));
        assertEquals(-450000, json.getInt("current"));
        assertEquals(-400000, json.getInt("current_average"));
        assertEquals(82, json.getInt("percentage"));
        assertEquals(82, json.getInt("level"));
        assertEquals(100, json.getInt("scale"));
        assertEquals(3650000, json.getInt("charge_counter"));
        assertEquals(123456789L, json.getLong("energy"));
        assertFalse("cycle must not be emitted below Android 14", json.has("cycle"));
    }

    @Test
    @Config(sdk = Build.VERSION_CODES.UPSIDE_DOWN_CAKE, application = Application.class)
    public void includesBatteryCycleCountOnAndroid14Plus() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        BatteryManager batteryManager = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);

        Intent batteryIntent = new Intent(Intent.ACTION_BATTERY_CHANGED);
        batteryIntent.putExtra(BatteryManager.EXTRA_PRESENT, true);
        batteryIntent.putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_DISCHARGING);
        batteryIntent.putExtra(BatteryManager.EXTRA_PLUGGED, 0);
        batteryIntent.putExtra(BatteryManager.EXTRA_CYCLE_COUNT, 47);

        StringWriter sw = new StringWriter();
        try (JsonWriter writer = new JsonWriter(sw)) {
            BatteryStatusAPI.writeBatteryStatusJson(batteryIntent, batteryManager, Build.VERSION_CODES.P, writer);
        }

        JSONObject json = new JSONObject(sw.toString());
        assertEquals("DISCHARGING", json.getString("status"));
        assertEquals("UNPLUGGED", json.getString("plugged"));
        assertEquals(47, json.getInt("cycle"));
    }

    @Test
    public void omitsMissingOrInvalidSensorExtrasSafely() throws Exception {
        Intent emptyBatteryIntent = new Intent(Intent.ACTION_BATTERY_CHANGED);
        emptyBatteryIntent.putExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        emptyBatteryIntent.putExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        emptyBatteryIntent.putExtra(BatteryManager.EXTRA_LEVEL, -1);
        emptyBatteryIntent.putExtra(BatteryManager.EXTRA_SCALE, 0);

        StringWriter sw = new StringWriter();
        try (JsonWriter writer = new JsonWriter(sw)) {
            BatteryStatusAPI.writeBatteryStatusJson(emptyBatteryIntent, null, Build.VERSION_CODES.P, writer);
        }

        JSONObject json = new JSONObject(sw.toString());
        assertFalse(json.has("present"));
        assertFalse(json.has("temperature"));
        assertFalse(json.has("voltage"));
        assertFalse(json.has("level"));
        assertFalse(json.has("scale"));
        assertFalse(json.has("current"));
    }

    @Test
    public void contextOverloadReadsBatteryManagerWithoutCrashingWhenStickyIntentAbsent() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        BatteryManager batteryManager = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        Shadows.shadowOf(batteryManager).setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, 64);

        StringWriter sw = new StringWriter();
        try (JsonWriter writer = new JsonWriter(sw)) {
            BatteryStatusAPI.writeBatteryStatusJson(context, writer);
        }

        JSONObject json = new JSONObject(sw.toString());
        assertEquals(64, json.getInt("percentage"));
    }
}
