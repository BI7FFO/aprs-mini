package com.dsh.aprsmini;

import android.content.ComponentName;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Vendor power-manager screens.
 *
 * <p>The platform intent {@code ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS}
 * does nothing on several Chinese ROMs, and the useful switch ("耗电异常优化" /
 * "耗电管理" / "应用智能省电") lives in the OEM's own battery app. This class
 * lists the per-ROM components to try, most specific first. Callers attempt a
 * normal start and fall back to root for components the ROM keeps unexported.
 */
final class PowerPage {

    private PowerPage() {
    }

    static List<ComponentName> candidates() {
        List<ComponentName> list = new ArrayList<>();
        String brand = (Build.BRAND + " " + Build.MANUFACTURER).toLowerCase(Locale.US);
        if (brand.contains("oneplus") || brand.contains("oppo")
                || brand.contains("realme") || brand.contains("oplus")) {
            // Settings > Battery > Advanced settings (ColorOS 11+, OOS 12+).
            add(list, "com.oplus.battery",
                    "com.oplus.powermanager.fuelgaue.IntellPowerSaveScence");
            add(list, "com.coloros.oppoguardelf",
                    "com.coloros.powermanager.fuelgaue.IntellPowerSaveScence");
            // Older ColorOS battery-detail page.
            add(list, "com.oplus.battery",
                    "com.oplus.powermanager.fuelgaue.PowerConsumptionActivity");
            add(list, "com.coloros.oppoguardelf",
                    "com.coloros.powermanager.fuelgaue.PowerConsumptionActivity");
        } else if (brand.contains("xiaomi") || brand.contains("redmi")
                || brand.contains("poco")) {
            add(list, "com.miui.powerkeeper",
                    "com.miui.powerkeeper.ui.HiddenAppsConfigActivity");
            add(list, "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity");
        } else if (brand.contains("huawei") || brand.contains("honor")) {
            add(list, "com.huawei.systemmanager",
                    "com.huawei.systemmanager.power.ui.HwPowerManagerActivity");
            add(list, "com.hihonor.systemmanager",
                    "com.hihonor.systemmanager.power.ui.HwPowerManagerActivity");
        } else if (brand.contains("vivo") || brand.contains("iqoo")) {
            add(list, "com.iqoo.secure",
                    "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager");
            add(list, "com.vivo.abe", "com.vivo.abe.ui.phoneoptimize.BgStartUpManager");
        } else if (brand.contains("samsung")) {
            add(list, "com.samsung.android.lool",
                    "com.samsung.android.sm.ui.battery.BatteryActivity");
            add(list, "com.samsung.android.sm",
                    "com.samsung.android.sm.ui.battery.BatteryActivity");
        } else if (brand.contains("meizu")) {
            add(list, "com.meizu.safe", "com.meizu.safe.security.SafeMainActivity");
        }
        return list;
    }

    private static void add(List<ComponentName> list, String pkg, String cls) {
        list.add(new ComponentName(pkg, cls));
    }
}
