package com.mokrun.app.xposed;

import android.app.Activity;
import android.content.ContextWrapper;
import android.content.Intent;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 目标应用的「外部跳转」与「运营位」处理：拦掉启动期快应用广告，并自动确认说明页。
 *
 * <p>去广告的判据是**目标组件**，不是弹窗文案：只丢弃目标应用发往广告宿主的 intent，
 * 其余跳转（高德导航、系统设置等）原样放行。策略表在 {@link TargetPolicy}。
 */
public final class AdHooks {

    private static final String TAG = "MokrRun";

    private AdHooks() {}

    public static void install(ClassLoader cl) {
        hookStartActivity();
        hookAutoConfirm();
        hookGpsWarning();
        hookSplashAd(cl);
    }

    // ---- 去广告 -------------------------------------------------------------

    static boolean isAdTarget(Intent intent) {
        if (intent == null) return false;
        String pkg = null;
        try {
            if (intent.getComponent() != null) pkg = intent.getComponent().getPackageName();
        } catch (Throwable ignored) {
        }
        if (pkg == null) {
            try {
                pkg = intent.getPackage();
            } catch (Throwable ignored) {
            }
        }
        return TargetPolicy.isAdPackage(pkg);
    }

    private static void hookStartActivity() {
        XC_MethodHook cb = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Object a0 = param.args != null && param.args.length > 0 ? param.args[0] : null;
                if (!(a0 instanceof Intent)) return;
                Intent intent = (Intent) a0;
                if (!isAdTarget(intent)) return;
                param.setResult(null);
                XposedBridge.log(TAG + ": ad jump dropped -> " + intent.getComponent());
            }
        };
        String[] methods = {"startActivity", "startActivityForResult"};
        for (int i = 0; i < methods.length; i++) {
            try {
                XposedBridge.hookAllMethods(Activity.class, methods[i], cb);
                XposedBridge.log(TAG + ": ad filter installed on Activity." + methods[i]);
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": ad filter skipped (" + methods[i] + ") " + t);
            }
        }
        try {
            XposedBridge.hookAllMethods(ContextWrapper.class, "startActivity", cb);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": ad filter skipped (ContextWrapper) " + t);
        }
    }

    // ---- 说明页自动确认 -----------------------------------------------------

    private static void hookAutoConfirm() {
        try {
            XposedBridge.hookAllMethods(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object self = param.thisObject;
                    if (!(self instanceof Activity)) return;
                    Activity activity = (Activity) self;
                    String text = TargetPolicy.buttonFor(activity.getClass().getName());
                    if (text == null) return;
                    clickByText(activity, text);
                }
            });
            XposedBridge.log(TAG + ": auto-confirm installed on Activity.onResume");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": auto-confirm skipped " + t);
        }
    }

    private static void clickByText(final Activity activity, final String text) {
        try {
            activity.getWindow().getDecorView().post(new Runnable() {
                @Override
                public void run() {
                    try {
                        android.view.View root = activity.getWindow().getDecorView();
                        if (findAndClick(root, text, 0)) {
                            XposedBridge.log(TAG + ": auto-confirmed \"" + text
                                    + "\" on " + activity.getClass().getSimpleName());
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": auto-confirm click failed " + t);
        }
    }

    private static boolean findAndClick(android.view.View view, String text, int depth) {
        if (view == null || depth > 24) return false;
        CharSequence cs = null;
        try {
            if (view instanceof android.widget.TextView) {
                cs = ((android.widget.TextView) view).getText();
            }
        } catch (Throwable ignored) {
        }
        if (cs != null && text.contentEquals(cs) && view.isShown() && view.isEnabled()) {
            return view.performClick();
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (findAndClick(group.getChildAt(i), text, depth + 1)) return true;
            }
        }
        return false;
    }

    // ---- 开屏广告 -----------------------------------------------------------

    /**
     * 目标应用开屏广告走 AdScope(AMPS)：SplashActivity.O() 里
     * `new AMPSSplashAd(...).loadAd()`，加载成功回调里 show(容器)。
     * 这里把 loadAd/show 都短路掉：广告位不加载、不展示，也就不存在
     * 「加载后跳快应用」那条链路；界面自身的 5 秒倒计时照常，到点进入主页。
     *
     * 激励视频（H5 触发、带奖励）不动，避免把用户主动触发的功能弄坏。
     */
    private static void hookSplashAd(final ClassLoader cl) {
        final String[] done = new String[1];
        XC_MethodHook watcher = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    Object arg = param.args != null && param.args.length > 0 ? param.args[0] : null;
                    if (!(arg instanceof String)) return;
                    if (!TargetPolicy.SPLASH_AD_CLASS.equals(arg)) return;
                    if (done[0] != null) return;
                    Object r = param.getResult();
                    if (!(r instanceof Class)) return;
                    done[0] = "1";
                    neutralizeSplash((Class<?>) r);
                } catch (Throwable ignored) {
                }
            }
        };
        try {
            XposedBridge.hookAllMethods(ClassLoader.class, "loadClass", watcher);
            XposedBridge.log(TAG + ": splash ad watcher installed on ClassLoader.loadClass");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": splash ad watcher failed " + t);
        }
        // 类若已加载过（例如模块晚于 SDK 初始化），直接补挂一次
        try {
            neutralizeSplash(XposedHelpers.findClass(TargetPolicy.SPLASH_AD_CLASS, cl));
        } catch (Throwable ignored) {
        }
    }

    private static void neutralizeSplash(Class<?> clazz) {
        String[] methods = {"loadAd", "show"};
        for (int i = 0; i < methods.length; i++) {
            final String m = methods[i];
            try {
                XposedBridge.hookAllMethods(clazz, m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        param.setResult(null);
                        XposedBridge.log(TAG + ": splash ad skipped -> " + m);
                    }
                });
                XposedBridge.log(TAG + ": splash ad blocked -> " + m);
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": splash ad hook skipped (" + m + ") " + t);
            }
        }
    }
    // ---- 「GPS 轨迹异常」软提示自动旁路 -------------------------------------

    /**
     * 目标应用在跑步中约每 61 秒做一次质量巡检，失败就弹「注意 / 当前GPS轨迹异常」，
     * 其中一定有「继续跑步」这个旁路按钮。模块自动点掉它，避免打断跑步；
     * 结束时的「直接提交」不代点——提交属于用户的决定。
     */
    private static void hookGpsWarning() {
        try {
            XposedBridge.hookAllMethods(android.app.Dialog.class, "show", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object self = param.thisObject;
                    if (!(self instanceof android.app.Dialog)) return;
                    final android.app.Dialog dialog = (android.app.Dialog) self;
                    String button = TargetPolicy.autoDismissButton(collectText(dialog));
                    if (button == null) return;
                    postClick(dialog, button);
                }
            });
            XposedBridge.log(TAG + ": gps-warning auto-dismiss installed on Dialog.show");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": gps-warning hook skipped " + t);
        }
    }

    private static void postClick(final android.app.Dialog dialog, final String button) {
        try {
            dialog.getWindow().getDecorView().post(new Runnable() {
                @Override
                public void run() {
                    try {
                        android.view.View root = dialog.getWindow().getDecorView();
                        if (findAndClick(root, button, 0)) {
                            XposedBridge.log(TAG + ": gps-warning bypassed (clicked \"" + button + "\")");
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": gps-warning click failed " + t);
        }
    }

    /** 收集弹窗里的可见文案（带深度与长度上限，避免大列表页开销） */
    private static String collectText(android.app.Dialog dialog) {
        StringBuilder sb = new StringBuilder();
        try {
            appendText(dialog.getWindow().getDecorView(), sb, 0);
        } catch (Throwable ignored) {
        }
        return sb.toString();
    }

    private static void appendText(android.view.View view, StringBuilder sb, int depth) {
        if (view == null || depth > 24 || sb.length() > 2000) return;
        try {
            if (view instanceof android.widget.TextView) {
                CharSequence cs = ((android.widget.TextView) view).getText();
                if (cs != null) sb.append(cs).append('\n');
            }
        } catch (Throwable ignored) {
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                appendText(group.getChildAt(i), sb, depth + 1);
            }
        }
    }
}