"""检测绕过与运营位策略回归（1.0.159）。

目标：目标应用报「疑似模拟定位 / 请关闭开发者选项」的闸门由本模块自己覆盖，
不依赖外部模块；同时固定去广告与说明页自动确认的判据，避免扩成「无差别拦截」。

断言：
1. 设置项只中和 development_settings_enabled / adb_enabled，不碰 mock_location 等其它键；
2. 命中表只覆盖已知安全检查类，未列入的类不得被处理；
3. 中和值按返回类型给出（boolean→false、int→0、List→空表），未知类型不拦截；
4. Root 文件/命令判据不误伤应用自己的数据目录与 sdcard；
5. 广告只拦目标宿主，地图等其它包必须放行；自动确认只针对说明页。

Run: python tests/test_detection_bypass.py --jdk C:/mokrtools/jdk/jdk-21.0.13+9
"""
import argparse
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))

import jvm_fakes  # noqa: E402

PRODUCTION = ["xposed.DetectionBypass", "xposed.EnvironmentHooks", "xposed.TargetPolicy"]

HARNESS = r"""
package com.mokrun.app.xposed;

import java.util.List;

public class DetectionBypassRegression {

    static void check(boolean ok, String msg) { if (!ok) throw new AssertionError(msg); }

    public static void main(String[] args) {

        // 1) 设置项：只中和开发者选项 / USB 调试
        check(DetectionBypass.shouldZeroKey("development_settings_enabled"), "dev options 必须被中和");
        check(DetectionBypass.shouldZeroKey("adb_enabled"), "adb 必须被中和");
        check(!DetectionBypass.shouldZeroKey("mock_location"), "mock_location 不应被改写");
        check(!DetectionBypass.shouldZeroKey("some_other_key"), "无关键不应被改写");
        check(!DetectionBypass.shouldZeroKey(null), "null 键必须安全");

        // 2) 命中表：只处理已知类
        Object[][] safeB = DetectionBypass.policyFor("com.bxkj.student.v2.ui.sports.safe.b");
        check(safeB != null && safeB.length == 1, "safe.b 策略缺失");
        check("b".equals(safeB[0][0]), "safe.b 方法名应为 b");
        Object[][] safeA = DetectionBypass.policyFor("com.bxkj.student.v2.ui.sports.safe.a");
        check(safeA != null && safeA.length == 2, "safe.a 应有两个方法");
        Object[][] n = DetectionBypass.policyFor("com.bxkj.student.run.app.utils.n$a");
        check(n != null && n.length == 2, "n$a 应有两个方法");
        check(DetectionBypass.policyFor("com.bxkj.student.v2.ui.MainActivity") == null,
                "未列入的类不得被处理");
        check(DetectionBypass.policyFor(null) == null, "null 类名必须安全");

        // 3) 中和值按返回类型
        check(Boolean.FALSE.equals(DetectionBypass.valueForType(boolean.class)), "boolean 应中和为 false");
        check(Integer.valueOf(0).equals(DetectionBypass.valueForType(int.class)), "int 应中和为 0");
        check(DetectionBypass.valueForType(List.class) instanceof List, "List 应中和为空表");
        check(((List<?>) DetectionBypass.valueForType(List.class)).isEmpty(), "空表必须是空");
        check(Boolean.FALSE.equals(DetectionBypass.valueForKind(DetectionBypass.KIND_BOOL_FALSE)),
                "策略回退值：boolean");
        check(DetectionBypass.valueForType(void.class) != Boolean.FALSE, "void 不应被当成 boolean");
        check(DetectionBypass.valueForType(double.class) != Boolean.FALSE, "未知数值类型不应被改成 boolean");

        // 4) Root 判据不误伤
        check(EnvironmentHooks.isRootLikePath("/system/bin/su"), "su 路径应命中");
        check(EnvironmentHooks.isRootLikePath("/sbin/magisk"), "magisk 应命中");
        check(EnvironmentHooks.isRootLikePath("/system/app/Superuser.apk"), "Superuser 应命中");
        check(!EnvironmentHooks.isRootLikePath("/data/data/com.bxkj.student/files/su.cfg"),
                "应用私有目录不得被改写");
        check(!EnvironmentHooks.isRootLikePath("/storage/emulated/0/Download/su.txt"),
                "sdcard 不得被改写");
        check(!EnvironmentHooks.isRootLikePath("/system/usr/share/zoneinfo/Asia/Shanghai"),
                "/system/usr 不得被当成 su 误伤");
        check(!EnvironmentHooks.isRootLikePath("/data/local/tmp/supervisor.log"),
                "supervisor 这类前缀不得被当成 superuser");
        check(!EnvironmentHooks.isRootLikePath(null), "null 路径必须安全");
        check(EnvironmentHooks.isRootLikeCommand("/system/xbin/which su"), "which su 应命中");
        check(EnvironmentHooks.isRootLikeCommand("busybox --list"), "busybox 应命中");
        check(!EnvironmentHooks.isRootLikeCommand("logcat -d"), "普通命令不得被拦");
        check(!EnvironmentHooks.isRootLikeCommand(null), "null 命令必须安全");

        // 5) 广告与自动确认的判据
        check(TargetPolicy.isAdPackage("com.miui.hybrid"), "快应用宿主应被拦");
        check(!TargetPolicy.isAdPackage("com.autonavi.minimap"), "地图跳转必须放行");
        check(!TargetPolicy.isAdPackage(null), "null 包名必须安全");
        check("开始锻炼".equals(TargetPolicy.buttonFor(
                "com.bxkj.student.v2.ui.sports.set.SportsDescriptionActivity")), "说明页按钮文案");
        check(TargetPolicy.buttonFor("com.bxkj.student.v2.ui.MainActivity") == null,
                "非说明页不得自动点击");

        // 6) 「GPS 轨迹异常」软提示：只点旁路按钮，不代点提交
        String warn = "注意\n当前GPS轨迹异常，手机无法获取您的准确位置\n继续跑步\n设置运动权限";
        check("继续跑步".equals(TargetPolicy.autoDismissButton(warn)), "应自动点「继续跑步」");
        String submit = "注意\n当前GPS轨迹异常，手机无法获取您的准确位置\n直接提交\n设置运动权限";
        check(TargetPolicy.autoDismissButton(submit) == null, "提交按钮不得代点");
        check(TargetPolicy.autoDismissButton("普通提示\n继续跑步") == null, "非该提示不得自动点");
        check(TargetPolicy.autoDismissButton(null) == null, "null 文案必须安全");

        // 7) 快手风控 SDK 的 root 检测（af/aj）
        check(DetectionBypass.watched("com.kuaishou.weapon.p0.af"), "应监视快手风控包");
        check(DetectionBypass.watched("com.bxkj.student.v2.ui.MainActivity"), "应监视应用包");
        check(!DetectionBypass.watched("com.example.other"), "无关包不得处理");
        Object[][] af = DetectionBypass.policyFor("com.kuaishou.weapon.p0.af");
        check(af != null && af.length == 1 && "a".equals(af[0][0]), "af#a 策略缺失");
        Object[][] aj = DetectionBypass.policyFor("com.kuaishou.weapon.p0.aj");
        check(aj != null && aj.length == 10, "aj 应有 10 个方法，实为 " + (aj == null ? "null" : aj.length));
        check(Integer.valueOf(1).equals(DetectionBypass.valueForKind(DetectionBypass.KIND_INT_ONE)),
                "ro.secure 类判据必须返回 1");
        check(DetectionBypass.valueForKind(DetectionBypass.KIND_NULL) == null, "空值判据必须返回 null");

        System.out.println("检测绕过策略契约全部通过");
    }
}
"""


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--jdk", type=Path, required=True)
    args = parser.parse_args()

    base = jvm_fakes.build(args.jdk, {"com/mokrun/app/xposed/DetectionBypassRegression.java": HARNESS},
                           PRODUCTION)
    java = str(args.jdk / "bin" / "java.exe")
    run = __import__("subprocess").run(
        [java, "-cp", str(base), "com.mokrun.app.xposed.DetectionBypassRegression"],
        capture_output=True, encoding="utf-8", errors="replace", timeout=120)
    print(run.stdout.strip())
    if run.returncode:
        print(run.stderr.strip())
        print("FAIL detection_bypass_contracts")
        raise SystemExit(1)
    print("PASS detection_bypass_contracts")
    raise SystemExit(0)


if __name__ == "__main__":
    main()
