package com.mokrun.app.xposed;

import java.io.File;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 目标应用的「运行环境」类检查：Root 文件 / Root 命令 / 通知权限。
 *
 * <p>这些 hook 全部只装了目标进程内，且带白名单或路径前缀过滤，
 * 避免影响目标应用自身的正常功能与第三方 SDK。
 */
public final class EnvironmentHooks {

    private static final String TAG = "MokrRun";

    /** 命中即认为「疑似 Root 特征」的路径关键字（小写比较） */
    /** 命中即认为「疑似 Root 特征」的关键字（su 按路径段单独判断，避免 /system/usr 误伤） */
    private static final String[] ROOT_TOKENS = {"magisk", "superuser.apk", "frida-server"};

    /** 这些前缀下的路径不做任何改写，避免影响应用自己的文件读写 */
    private static final String[] SAFE_PREFIXES = {"/data/user/", "/storage/", "/data/data/"};

    private EnvironmentHooks() {}

    public static void install(ClassLoader cl) {
        hookFileExists();
        hookRuntimeExec();
        hookNotificationPermission(cl);
    }

    // ---- Root 文件检测 -------------------------------------------------------

    static boolean isRootLikePath(String path) {
        if (path == null) return false;
        String lower = path.toLowerCase();
        for (int i = 0; i < SAFE_PREFIXES.length; i++) {
            if (lower.startsWith(SAFE_PREFIXES[i])) return false;
        }
        // su 必须是完整路径段：/system/bin/su 命中，/system/usr/... 不命中
        String[] segs = lower.split("/");
        for (int i = 0; i < segs.length; i++) {
            if ("su".equals(segs[i])) return true;
        }
        for (int i = 0; i < ROOT_TOKENS.length; i++) {
            if (lower.contains(ROOT_TOKENS[i])) return true;
        }
        return false;
    }

    private static void hookFileExists() {
        try {
            XposedHelpers.findAndHookMethod("java.io.File", null, "exists", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Object self = param.thisObject;
                    if (!(self instanceof File)) return;
                    String path;
                    try {
                        path = ((File) self).getAbsolutePath();
                    } catch (Throwable t) {
                        return;
                    }
                    if (!isRootLikePath(path)) return;
                    param.setResult(Boolean.FALSE);
                    XposedBridge.log(TAG + ": root file check hidden -> " + path);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": root file hook skipped " + t);
        }
    }

    // ---- Root 命令检测 -------------------------------------------------------

    static boolean isRootLikeCommand(String command) {
        if (command == null) return false;
        String lower = command.toLowerCase();
        return lower.contains("su ") || lower.endsWith("su") || lower.contains("which su")
                || lower.contains("busybox") || lower.contains("magisk");
    }

    private static void hookRuntimeExec() {
        XC_MethodHook cb = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                String joined = join(param.args);
                if (joined == null || !isRootLikeCommand(joined)) return;
                // 直接抛出：目标应用拿到的效果与「命令不存在」一致（非受检异常，避免改 hook 签名）
                XposedBridge.log(TAG + ": root command blocked -> " + joined);
                throw new RuntimeException("Command not found");
            }
        };
        try {
            XposedHelpers.findAndHookMethod("java.lang.Runtime", null, "exec", String.class, cb);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": Runtime.exec(String) hook skipped " + t);
        }
        try {
            XposedHelpers.findAndHookMethod("java.lang.Runtime", null, "exec", String[].class, cb);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": Runtime.exec(String[]) hook skipped " + t);
        }
    }

    private static String join(Object[] args) {
        if (args == null || args.length == 0) return null;
        Object a0 = args[0];
        if (a0 instanceof String) return (String) a0;
        if (a0 instanceof String[]) {
            StringBuilder sb = new StringBuilder();
            String[] arr = (String[]) a0;
            for (int i = 0; i < arr.length; i++) {
                if (i > 0) sb.append(' ');
                sb.append(arr[i]);
            }
            return sb.toString();
        }
        return null;
    }

    // ---- 通知权限 -----------------------------------------------------------

    /** 目标应用会检查通知是否开启，否则每次跑步都提示去设置；这里恒报「已开启」 */
    private static void hookNotificationPermission(ClassLoader cl) {
        String[] classes = {
                "androidx.core.app.NotificationManagerCompat",
                "android.app.NotificationManager",
        };
        for (int i = 0; i < classes.length; i++) {
            try {
                XposedHelpers.findAndHookMethod(classes[i], cl, "areNotificationsEnabled",
                        new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                param.setResult(Boolean.TRUE);
                            }
                        });
                XposedBridge.log(TAG + ": notifications always enabled via " + classes[i]);
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": notification hook skipped (" + classes[i] + ") " + t);
            }
        }
    }
}
