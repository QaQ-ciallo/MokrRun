package com.mokrun.app.xposed;

import android.app.Activity;
import android.content.ContextWrapper;
import android.content.Intent;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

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
}
