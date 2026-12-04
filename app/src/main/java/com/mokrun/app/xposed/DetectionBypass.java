package com.mokrun.app.xposed;

import android.content.ContentResolver;

import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 让目标应用自己的「模拟定位 / 开发者选项 / 运行环境」检查全部得出阴性结论。
 *
 * <p>与 {@link AntiDetect} 的分工：
 * <ul>
 *   <li>{@code AntiDetect}：{@code Location.isMock()/isFromMockProvider()} 恒 false，
 *       并从包列表里隐藏已知虚拟定位应用与模块管理器；</li>
 *   <li>本类：设置项读取（开发者选项 / USB 调试）与目标应用**自绘**的安全检查类。</li>
 * </ul>
 *
 * <p>目标应用为 360 加固，业务类在运行时才加载，因此这里不预先 findClass，
 * 而是挂 {@code ClassLoader.loadClass}，命中候选类后再按**方法名**中和返回值。
 * 中和值先按运行时方法的返回类型判定；拿不到方法对象时退回策略声明的类型，
 * 两者都不可用则不拦截，避免把形状不对的值塞回应用。
 */
public final class DetectionBypass {

    private static final String TAG = "MokrRun";

    /** 只处理目标应用自己的类，避免影响框架与第三方 SDK */
    private static final String[] WATCH_PREFIXES = {
            "com.bxkj.student",
            "com.kuaishou.weapon",
    };

    /** 目标应用读这两个键判断「是否开启开发者选项 / USB 调试」，进程内一律读成 0 */
    private static final String[] ZERO_KEYS = {
            "development_settings_enabled",
            "adb_enabled",
    };

    // 中和值类型
    static final int KIND_BOOL_FALSE = 1;
    static final int KIND_INT_ZERO = 2;
    static final int KIND_EMPTY_LIST = 3;
    static final int KIND_EMPTY_STRING = 4;
    static final int KIND_INT_ONE = 5;
    static final int KIND_NULL = 6;

    /**
     * 候选安全检查类 → {方法名, 预期返回类型}。
     * 前半段是「跑步安全检查」（体育成绩判定闸门），后半段是加固壳的运行环境检查。
     */
    private static final Object[][] DETECTION_CLASSES = {
            {"com.bxkj.student.v2.ui.sports.safe.b", new Object[][]{{"b", KIND_BOOL_FALSE}}},
            {"com.bxkj.student.v2.ui.sports.safe.a", new Object[][]{
                    {"a", KIND_BOOL_FALSE}, {"c", KIND_EMPTY_LIST}}},
            {"com.bxkj.student.run.app.utils.n$a", new Object[][]{
                    {"c", KIND_BOOL_FALSE}, {"d", KIND_BOOL_FALSE}}},
            {"com.bxkj.student.v2.common.utils.safe.g", new Object[][]{{"d", KIND_BOOL_FALSE}}},
            {"com.bxkj.student.v2.common.utils.safe.c", new Object[][]{{"d", KIND_BOOL_FALSE}}},
            {"com.bxkj.student.v2.common.utils.safe.d", new Object[][]{{"a", KIND_BOOL_FALSE}}},
            {"com.bxkj.student.v2.common.utils.safe.f", new Object[][]{{"c", KIND_BOOL_FALSE}}},
            {"com.bxkj.student.v2.common.utils.safe.h", new Object[][]{{"a", KIND_BOOL_FALSE}}},
            // 快手联盟风控 SDK 的 root 检测（与外部模块同口径：ro.secure/ro.debuggable 类返回 1）
            {"com.kuaishou.weapon.p0.af", new Object[][]{{"a", KIND_INT_ZERO}}},
            {"com.kuaishou.weapon.p0.aj", new Object[][]{
                    {"a", KIND_INT_ZERO}, {"c", KIND_NULL}, {"d", KIND_INT_ONE},
                    {"e", KIND_INT_ONE}, {"f", KIND_INT_ONE}, {"g", KIND_NULL},
                    {"h", KIND_INT_ZERO}, {"i", KIND_EMPTY_STRING},
                    {"j", KIND_EMPTY_STRING}, {"k", KIND_EMPTY_STRING}}},
    };

    private static final Object NO_CHANGE = new Object();

    private static final Set<String> sHandled =
            Collections.synchronizedSet(new HashSet<String>());
    private static final Map<String, Integer> sLogBudget = new HashMap<String, Integer>();
    private static final int LOG_PER_METHOD = 3;

    private DetectionBypass() {}

    public static void install(ClassLoader cl) {
        hookSettingGetters(cl);
        hookClassLoad();
    }

    // ---- 设置项 -------------------------------------------------------------

    /** 是否是要被读成 0 的键（纯函数，便于单测） */
    static boolean shouldZeroKey(String key) {
        if (key == null) return false;
        for (int i = 0; i < ZERO_KEYS.length; i++) {
            if (ZERO_KEYS[i].equals(key)) return true;
        }
        return false;
    }

    private static void hookSettingGetters(ClassLoader cl) {
        hookIntGetter(cl, "android.provider.Settings$Secure", true);
        hookIntGetter(cl, "android.provider.Settings$Secure", false);
        hookIntGetter(cl, "android.provider.Settings$Global", true);
        hookIntGetter(cl, "android.provider.Settings$Global", false);
    }

    private static void hookIntGetter(ClassLoader cl, String className, boolean withDefault) {
        XC_MethodHook cb = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Object key = param.args != null && param.args.length > 1 ? param.args[1] : null;
                if (!(key instanceof String)) return;
                if (!shouldZeroKey((String) key)) return;
                param.setResult(Integer.valueOf(0));
                log("setting " + key + " -> 0");
            }
        };
        try {
            if (withDefault) {
                XposedHelpers.findAndHookMethod(className, cl, "getInt",
                        ContentResolver.class, String.class, int.class, cb);
            } else {
                XposedHelpers.findAndHookMethod(className, cl, "getInt",
                        ContentResolver.class, String.class, cb);
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": bypass settings hook skipped (" + className
                    + (withDefault ? "#getInt(3)" : "#getInt(2)") + ") " + t);
        }
    }

    // ---- 目标应用自绘的安全检查类 -------------------------------------------

    private static void hookClassLoad() {
        XC_MethodHook cb = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    Object arg = param.args != null && param.args.length > 0 ? param.args[0] : null;
                    if (!(arg instanceof String)) return;
                    String name = (String) arg;
                    if (!watched(name)) return;
                    if (policyFor(name) == null) return;
                    Object result = param.getResult();
                    if (!(result instanceof Class)) return;
                    neutralize((Class<?>) result, name);
                } catch (Throwable ignored) {
                }
            }
        };
        try {
            XposedBridge.hookAllMethods(ClassLoader.class, "loadClass", cb);
            XposedBridge.log(TAG + ": bypass watching ClassLoader.loadClass");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": bypass classloader hook failed " + t);
        }
    }

    /** 是否属于要监视的包（目标应用自身 + 快手风控 SDK） */
    static boolean watched(String className) {
        if (className == null) return false;
        for (int i = 0; i < WATCH_PREFIXES.length; i++) {
            if (className.startsWith(WATCH_PREFIXES[i])) return true;
        }
        return false;
    }

    /** 类名 → 策略（{方法名, 期望类型}[]）；不在表内返回 null（纯函数） */
    static Object[][] policyFor(String className) {
        if (className == null) return null;
        for (int i = 0; i < DETECTION_CLASSES.length; i++) {
            if (DETECTION_CLASSES[i][0].equals(className)) {
                return (Object[][]) DETECTION_CLASSES[i][1];
            }
        }
        return null;
    }

    private static void neutralize(Class<?> clazz, String className) {
        if (!sHandled.add(className)) return;
        Object[][] policy = policyFor(className);
        if (policy == null) return;
        int hooked = 0;
        for (int i = 0; i < policy.length; i++) {
            String method = (String) policy[i][0];
            final int kind = ((Integer) policy[i][1]).intValue();
            try {
                XposedBridge.hookAllMethods(clazz, method, neutralizer(kind, className + "#" + method));
                hooked++;
                XposedBridge.log(TAG + ": bypass hooked " + className + "#" + method);
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": bypass hook failed " + className + "#" + method + " " + t);
            }
        }
        if (hooked == 0) {
            XposedBridge.log(TAG + ": bypass matched " + className + " but no method hooked");
        }
    }

    private static XC_MethodHook neutralizer(final int kind, final String label) {
        return new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object value = valueFor(param, kind);
                if (value == NO_CHANGE) return;
                Object original = param.getResult();
                param.setResult(value);
                log("bypass " + label + " " + brief(original) + " -> " + brief(value));
            }
        };
    }

    /**
     * 优先按运行时方法的真实返回类型取值（避免把形状不对的值塞回应用）；
     * 取不到方法对象时退回策略声明。
     */
    static Object valueFor(Object param, int kind) {
        // 这些是「必须是特定值」的判据（如 ro.secure/ro.debuggable 要报 1），不按返回类型推导
        if (kind == KIND_INT_ONE || kind == KIND_NULL) return valueForKind(kind);
        Method m = methodOf(param);
        if (m != null) {
            Object byType = valueForType(m.getReturnType());
            return byType;
        }
        return valueForKind(kind);
    }

    /** 按返回类型给出「阴性」值；无法安全中和的类型原样放行 */
    static Object valueForType(Class<?> ret) {
        if (ret == null) return NO_CHANGE;
        if (ret == boolean.class || ret == Boolean.class) return Boolean.FALSE;
        if (ret == int.class || ret == Integer.class) return Integer.valueOf(0);
        if (ret == long.class || ret == Long.class) return Long.valueOf(0L);
        if (ret == String.class) return "";
        if (List.class.isAssignableFrom(ret)) return new ArrayList<Object>();
        return NO_CHANGE;
    }

    static Object valueForKind(int kind) {
        if (kind == KIND_BOOL_FALSE) return Boolean.FALSE;
        if (kind == KIND_INT_ZERO) return Integer.valueOf(0);
        if (kind == KIND_EMPTY_LIST) return new ArrayList<Object>();
        if (kind == KIND_EMPTY_STRING) return "";
        if (kind == KIND_INT_ONE) return Integer.valueOf(1);
        if (kind == KIND_NULL) return null;
        return NO_CHANGE;
    }

    /** 反射取 XC_MethodHook.MethodHookParam.method（各框架实现均带此字段） */
    private static Method methodOf(Object param) {
        if (param == null) return null;
        try {
            Field f = param.getClass().getField("method");
            Object v = f.get(param);
            if (v instanceof Method) return (Method) v;
            if (v instanceof Member) return null;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String brief(Object v) {
        if (v == null) return "null";
        String s = String.valueOf(v);
        return s.length() > 40 ? s.substring(0, 40) + "…" : s;
    }

    /** 同一位置最多记 {@link #LOG_PER_METHOD} 条，避免检查类被每 tick 调用时刷屏 */
    private static void log(String message) {
        int n;
        synchronized (sLogBudget) {
            Integer c = sLogBudget.get(message);
            n = c == null ? 0 : c.intValue();
            if (n >= LOG_PER_METHOD) return;
            sLogBudget.put(message, Integer.valueOf(n + 1));
        }
        XposedBridge.log(TAG + ": " + message);
    }
}
