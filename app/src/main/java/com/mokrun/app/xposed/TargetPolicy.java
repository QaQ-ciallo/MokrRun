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

    /**
     * 目标应用的「GPS 轨迹异常」软提示：跑步中每约 61 秒弹一次，按钮形如
     * 「继续跑步 / 设置运动权限」。这里只自动点掉**继续跑步**这类旁路按钮；
     * 结束时的「直接提交」属于用户的提交决定，模块不代点。
     */
    static final String GPS_WARN_MARKER = "GPS轨迹异常";

    static final String[] GPS_WARN_SAFE_BUTTONS = {"继续跑步"};

    /** 开屏广告 SDK 入口（AdScope/AMPS，类名未混淆，可直接反射取） */
    public static final String SPLASH_AD_CLASS = "xyz.adscope.amps.ad.splash.AMPSSplashAd";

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

    /**
     * 给定弹窗里的全部文案，返回应当自动点击的按钮；没有可安全点击的按钮时返回 null。
     * 只认「GPS 轨迹异常」这一条软提示，且只点旁路按钮（继续跑步）。
     */
    public static String autoDismissButton(String dialogText) {
        if (dialogText == null || !dialogText.contains(GPS_WARN_MARKER)) return null;
        for (int i = 0; i < GPS_WARN_SAFE_BUTTONS.length; i++) {
            if (dialogText.contains(GPS_WARN_SAFE_BUTTONS[i])) return GPS_WARN_SAFE_BUTTONS[i];
        }
        return null;
    }
}
