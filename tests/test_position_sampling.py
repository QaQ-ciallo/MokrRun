"""位置插值回归（1.0.156）：采样相位不再影响应用看到的速度。

实机现象：匀速 4.8 m/s 跑，轨迹却黄绿交替。原因是 current() 返回 250 ms 阶跃落点，
应用采样间隔不是 250 ms 的整数倍时，相邻样本位移在 3/4/5 个 tick 之间跳，
算出的速度在 3.6~6.0 m/s 抖动，跨过应用的分段配速阈值。

修复后 current() 按「此刻」插值：位移 = 速度 × 间隔。

断言：
1. interpolates_between_ticks：t+125 ms 时已前进 ≈0.6 m，t+250 ms 时 ≈1.2 m（未到下一个 tick 也连续）；
2. paused_frozen：暂停时速度为 0，位置不再移动。

Run: python tests/test_position_sampling.py --jdk C:/mokrtools/jdk/jdk-21.0.13+9
"""
import argparse
from pathlib import Path
import subprocess
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))

import jvm_fakes  # noqa: E402

PRODUCTION = ["xposed.MotionEngine", "xposed.SensorHook", "xposed.LocationProbe"]

HARNESS = r"""
package com.mokrun.app.xposed;

import android.location.Location;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class SamplingRegression {

    static final String ROUTE = "[{\"lat\":23.0671743,\"lng\":113.9746447},"
            + "{\"lat\":23.0662865,\"lng\":113.9746983},"
            + "{\"lat\":23.0658323,\"lng\":113.9762424},"
            + "{\"lat\":23.0657112,\"lng\":113.9784708},"
            + "{\"lat\":23.0650889,\"lng\":113.9784789}]";
    static final String ORIGIN = "23.067469,113.9752071";
    static final long BASE = 1700000000000L;

    static void check(boolean ok, String msg) { if (!ok) throw new AssertionError(msg); }

    static void setNow(long ms) throws Exception {
        Field f = MotionEngine.class.getDeclaredField("sNowOverride");
        f.setAccessible(true);
        f.setLong(null, ms);
    }

    static void tick() throws Exception {
        Method m = MotionEngine.class.getDeclaredMethod("tick");
        m.setAccessible(true);
        m.invoke(null);
    }

    static void setMode(int mode) throws Exception {
        Field f = MotionEngine.class.getDeclaredField("sMode");
        f.setAccessible(true);
        f.setInt(null, mode);
    }

    static double[] sample() {
        Location l = MotionEngine.current();
        return new double[]{l.getLatitude(), l.getLongitude(), l.getSpeed()};
    }

    static double meters(double[] a, double[] b) {
        double R = 6371000.0;
        double p1 = Math.toRadians(a[0]), p2 = Math.toRadians(b[0]);
        double dp = p2 - p1, dl = Math.toRadians(b[1] - a[1]);
        double h = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * R * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    static void confirm() {
        MotionEngine.prepareSession("s1", "speed=4.8;cadence=3.12");
        String err = MotionEngine.applyConfirm("s1", "t1", "speed=4.8;cadence=3.12", ORIGIN, ROUTE);
        check(err == null, "confirm failed: " + err);
    }

    public static void main(String[] args) throws Exception {
        String which = args[0];

        if (which.equals("interpolates_between_ticks")) {
            setNow(BASE);
            confirm();
            double[] p0 = sample();
            setNow(BASE + 125);
            double half = meters(p0, sample());
            setNow(BASE + 250);
            double full = meters(p0, sample());
            check(half > 0.4 && half < 0.9, "125 ms projected " + half + " m (expected ~0.6)");
            check(full > 1.0 && full < 1.5, "250 ms projected " + full + " m (expected ~1.2)");

        } else if (which.equals("prepared_polishes_quality_only")) {
            MotionEngine.prepareSession("s2", "speed=4.8;cadence=3.12");
            android.location.Location real = new android.location.Location("gps");
            real.setLatitude(23.1234);
            real.setLongitude(113.5678);
            real.setAccuracy(30.0f);
            android.os.Bundle b = new android.os.Bundle();
            b.putInt("satellites", 0);
            real.setExtras(b);
            Method m = LocationProbe.class.getDeclaredMethod("polish", android.location.Location.class);
            m.setAccessible(true);
            m.invoke(null, real);
            check(Math.abs(real.getLatitude() - 23.1234) < 1e-9, "lat must stay real");
            check(Math.abs(real.getLongitude() - 113.5678) < 1e-9, "lon must stay real");
            check(real.getAccuracy() < 5.0f, "accuracy not polished: " + real.getAccuracy());
            check(real.getExtras().getInt("satellites", 0) > 0, "satellites not polished");

        } else if (which.equals("paused_frozen")) {
            setNow(BASE);
            confirm();
            setMode(2);
            for (long t = 250; t <= 5000; t += 250) { setNow(BASE + t); tick(); }
            double[] pa = sample();
            for (long t = 5250; t <= 9000; t += 250) { setNow(BASE + t); tick(); }
            double[] pb = sample();
            check(Math.abs(pa[2]) < 0.001, "paused speed not 0: " + pa[2]);
            check(meters(pa, pb) < 0.01, "paused position moved");

        } else {
            throw new IllegalArgumentException(which);
        }
        System.out.println("PASS " + which);
    }
}
"""

CASES = ["interpolates_between_ticks", "paused_frozen", "prepared_polishes_quality_only"]


def compile_harness(jdk):
    import tempfile
    base = Path(tempfile.mkdtemp(prefix="samp-", dir=str(jvm_fakes.ROOT / "build")))
    sources = jvm_fakes.boundary_sources()
    sources["com/mokrun/app/xposed/SamplingRegression.java"] = HARNESS
    jvm_fakes._write_tree(base, sources)
    prod = [jvm_fakes.ROOT / "app/src/main/java/com/mokrun/app/xposed" / (n.split(".")[-1] + ".java")
            for n in PRODUCTION]
    javac = str(jdk / "bin" / "javac.exe")
    r = subprocess.run([javac, "--release", "8", "-nowarn", "-encoding", "UTF-8",
                        "-d", str(base), *[str(f) for f in base.rglob("*.java")],
                        *[str(x) for x in prod]],
                       capture_output=True, encoding="utf-8", errors="replace")
    if r.returncode:
        raise RuntimeError((r.stdout or "") + (r.stderr or ""))
    return base


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--jdk", type=Path, required=True)
    parser.add_argument("--case", choices=CASES)
    args = parser.parse_args()

    base = compile_harness(args.jdk)
    java = str(args.jdk / "bin" / "java.exe")
    output = jvm_fakes.ROOT / "build" / "position-sampling-results.txt"

    failures, results = 0, []
    for case in [args.case] if args.case else CASES:
        run = subprocess.run([java, "-cp", str(base),
                              "com.mokrun.app.xposed.SamplingRegression", case],
                             capture_output=True, encoding="utf-8", errors="replace", timeout=120)
        results.append(f"=== {case} (exit {run.returncode}) ===\n{run.stdout}{run.stderr}")
        if run.returncode:
            failures += 1
            reason = next((l.strip() for l in (run.stdout + run.stderr).splitlines()
                           if "AssertionError" in l or "Exception" in l), "see log")
            print(f"FAIL {case}: {reason}")
        else:
            print(f"PASS {case}")

    output.write_text("\n".join(results), encoding="utf-8")
    print(f"{failures} failure(s). Full output: {output}")
    raise SystemExit(1 if failures else 0)


if __name__ == "__main__":
    main()
