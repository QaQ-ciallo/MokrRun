package com.mokrun.app.xposed;

/**
 * 目标应用相关的**纯策略表**：不依赖任何 Android 类型，便于在 JVM 侧直接单测。
 *
 * <p>放在这里而不是散落在各个 hook 类里，是为了让「拦哪些包 / 点哪个按钮」
 * 这类判断可以被回归测试固定住。
 */
public final class TargetPolicy {

    /** 启动期广告落地宿主：只丢弃目标应用发往这些包的跳转 */
    private static final String[] AD_PACKAGES = {
            "com.miui.hybrid",
    };

    /** Activity 全名 → 就绪后要自动点击的按钮文案 */
    private static final String[][] AUTO_CONFIRM = {
            {"com.bxkj.student.v2.ui.sports.set.SportsDescriptionActivity", "开始锻炼"},
    };

    private TargetPolicy() {}

    public static boolean isAdPackage(String pkg) {
        if (pkg == null) return false;
        for (int i = 0; i < AD_PACKAGES.length; i++) {
            if (AD_PACKAGES[i].equals(pkg)) return true;
        }
        return false;
    }

    public static String buttonFor(String activityClass) {
        if (activityClass == null) return null;
        for (int i = 0; i < AUTO_CONFIRM.length; i++) {
            if (AUTO_CONFIRM[i][0].equals(activityClass)) return AUTO_CONFIRM[i][1];
        }
        return null;
    }
}
