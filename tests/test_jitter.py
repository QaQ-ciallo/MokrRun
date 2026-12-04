"""位置横向抖动回归（1.0.160）。

目的：让模拟轨迹不贴着折线走（真实跑动有左右摆动），同时不改变里程与步数口径。

度量方式：同一条路线、同一个插值间隔（dt）下，比较 **jit=0** 与 **jit=1** 两次取样
的位置差 —— 差向量就是抖动偏移，不依赖引擎内部的米/度换算常数。

断言：
1. jit=0 时位置严格落在直线上（经度零偏移）；
2. jit=1 时，确认 30 秒后横向偏移落在 (0.05, 1.0] 米；
3. 渐入：确认 1 秒后偏移 ≤ 0.1 米；
4. 暂停后位置冻结（不抖动）；幅度上限 3 米；同刻取值一致。

Run: python tests/test_jitter.py --jdk C:/mokrtools/jdk/jdk-21.0.13+9
"""
import argparse
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))

import jvm_fakes  # noqa: E402

PRODUCTION = ["xposed.MotionEngine", "xposed.SensorHook", "xposed.LocationProbe"]

HARNESS = r"""
package com.mokrun.app.xposed;

import android.location.Location;
import java.lang.reflect.Field;

public class JitterRegression {

    static final String ORIGIN = "30.0,120.0";
    static final String ROUTE = "[{\"lat\":30.001,\"lng\":120.0},{\"lat\":30.002,\"lng\":120.0}]";
    static final String BASE = "speed=4.8;cadence=3.12;stride=1.538";
    static final String CFG_OFF = BASE + ";jit=0";
    static final String CFG_ON = BASE + ";jit=1.0";
    static final double MPD = 111320.0;
    static final long T0 = 1700000000000L;

    static void check(boolean ok, String msg) { if (!ok) throw new AssertionError(msg); }

    static void setNow(long ms) throws Exception {
        Field f = MotionEngine.class.getDeclaredField("sNowOverride");
        f.setAccessible(true); f.set(null, Long.valueOf(ms));
    }
    static void setLastTick(long ms) throws Exception {
        Field f = MotionEngine.class.getDeclaredField("sLastTick");
        f.setAccessible(true); f.set(null, Long.valueOf(ms));
    }
    static double d(String n) throws Exception {
        Field f = MotionEngine.class.getDeclaredField(n);
        f.setAccessible(true); return ((Double) f.get(null)).doubleValue();
    }
    static double distMetres(Location a, Location b) {
        double dLat = (a.getLatitude() - b.getLatitude()) * MPD;
        double dLon = (a.getLongitude() - b.getLongitude()) * MPD
                * Math.cos(Math.toRadians(a.getLatitude()));
        return Math.sqrt(dLat * dLat + dLon * dLon);
    }

    /** 起一个会话（确认发生在 T0），返回确认是否成功 */
    static void start(String session, String cfg) throws Exception {
        MotionEngine.endSession();
        setNow(T0);
        MotionEngine.prepareSession(session, cfg);
        setNow(T0);
        check(MotionEngine.applyConfirm(session, "tok-" + session, cfg, ORIGIN, ROUTE) == null,
                "confirm failed: " + session);
    }

    /** 在「确认后 seconds 秒」取样；插值间隔固定 2 s（DT_MAX），保证两次取样沿路线位置相同 */
    static Location sampleAt(int seconds) throws Exception {
        setNow(T0 + (long) seconds * 1000L);
        setLastTick(T0 + (long) seconds * 1000L - 2000L);
        return MotionEngine.current();
    }

    public static void main(String[] args) throws Exception {

        // 1) jit=0：严格在直线上
        start("s0", CFG_OFF);
        check(d("sJitter") == 0.0, "jit=0 应关闭抖动");
        Location off2 = sampleAt(2);
        check(Math.abs(off2.getLongitude() - 120.0) < 1e-12, "jit=0 时经度不应偏移");

        // 2) jit=1：30 秒后的横向偏移
        start("s1", CFG_ON);
        check(Math.abs(d("sJitter") - 1.0) < 1e-9, "jit 应被解析为 1.0");
        Location on30 = sampleAt(30);
        double off30 = distMetres(on30, off2);
        check(off30 > 0.05, "30 秒后应出现可见横向偏移，实为 " + off30);
        check(off30 <= 1.0 + 1e-6, "横向偏移不得超过配置幅度，实为 " + off30);

        // 3) 渐入：1 秒时几乎不动
        Location off1 = sampleAt(1);
        start("s1b", CFG_OFF);
        Location plain1 = sampleAt(1);
        start("s1c", CFG_ON);
        Location on1 = sampleAt(1);
        check(distMetres(on1, plain1) <= 0.1, "1 秒时抖动应渐入（≤0.1 m）");

        // 4) 暂停后冻结
        MotionEngine.setMode(2);
        Location paused1 = MotionEngine.current();
        setNow(T0 + 90000L);
        Location paused2 = MotionEngine.current();
        check(distMetres(paused1, paused2) < 1e-9, "暂停后位置必须冻结（不抖动）");

        // 5) 确定性
        start("s2", CFG_ON);
        Location a1 = sampleAt(12);
        Location a2 = MotionEngine.current();
        check(distMetres(a1, a2) < 1e-9, "同一时刻取值必须一致");

        // 6) 幅度上限 3 米
        start("s3", BASE + ";jit=99");
        check(Math.abs(d("sJitter") - 3.0) < 1e-9, "jit 上限应为 3.0，实为 " + d("sJitter"));

        setNow(0L);
        MotionEngine.endSession();
        System.out.println("抖动契约全部通过");
    }
}
"""


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--jdk", type=Path, required=True)
    args = parser.parse_args()

    base = jvm_fakes.build(args.jdk, {"com/mokrun/app/xposed/JitterRegression.java": HARNESS},
                           PRODUCTION)
    java = str(args.jdk / "bin" / "java.exe")
    import subprocess
    run = subprocess.run([java, "-cp", str(base), "com.mokrun.app.xposed.JitterRegression"],
                         capture_output=True, encoding="utf-8", errors="replace", timeout=120)
    print(run.stdout.strip())
    if run.returncode:
        print(run.stderr.strip())
        print("FAIL jitter_contracts")
        raise SystemExit(1)
    print("PASS jitter_contracts")
    raise SystemExit(0)


if __name__ == "__main__":
    main()
