# 交付记录：风控 SDK 补齐与判定规则回填（1.0.164，2026-12-04）

> 本轮四件事：补快手风控 `af/aj`、判定规则回填 RE 目录、装包、更新交接手册。
> 分支 `fix/ad-and-hygiene-20261203`。**未推送、未打标签、未发布。**

## 1. 补 `com.kuaishou.weapon.p0` 的 root 检测

外部模块当年覆盖了这个 SDK 的两处 root 检查，本模块此前没有。本轮补齐：

| 目标 | 方法 | 返回值 | 说明 |
|---|---|---|---|
| `com.kuaishou.weapon.p0.af` | `a` | `int 0` | magisk 路径检测 |
| `com.kuaishou.weapon.p0.aj` | `a` | `int 0` | su 文件检测 |
| 同上 | `c` | `null` | su 版本检测 |
| 同上 | `d` / `e` / `f` | **`int 1`** | `ro.secure` / `ro.debuggable` / `ro.adb.secure` |
| 同上 | `g` | `null` | root 命令执行检测 |
| 同上 | `h` | `int 0` | Superuser.apk 检测 |
| 同上 | `i` / `j` / `k` | `""` | magisk 路径 / su 路径 / Xposed 堆栈 |

> **关键点**：`d/e/f` 必须返回 **1**（表示「已加固/安全」），不能和 `a/h` 一起统一返回 0，
> 否则等于主动告诉 SDK「这台机器不安全」。

实现上新增两种返回值类型（`KIND_INT_ONE`、`KIND_NULL`），并在 `valueFor()` 里让它们
**优先于**返回类型推导——这两个判据的值是固定的，不能按类型猜。

类加载监视前缀从 `com.bxkj.student` 扩到 `com.kuaishou.weapon`，因此这两类在 SDK 延迟加载时也能被挂上。

## 2. 判定规则回填

新增 `RE_体适能_2.0.26\07_报告\08_跑步判定与广告链路.md`，内容包括：

- 定位入点三道过滤（`locationType==6` / 精度阈值 / `trustedLevel 3、4` 丢弃）；
- `PointData.S` 的真实来源（不是 `getSpeed()`，是 `hw0.D(前一点, 当前点)` 现算）；
- 「GPS 轨迹异常」的完整判定：最近 30 点、点速度 > 5.0 m/s、超过 40%、30/60 秒各查一次，
  外加「超过 N 分钟没有新点」的独立检查；
- 两处广告位（开屏 `AMPSSplashAd`、H5 激励视频 `AMPSRewardVideoAd`）与开关键；
- 快手风控 SDK 的检测点与调用方范围；
- 与本项目各 hook 的对应关系。

同时在 `00_索引\README.md` 的进度台账加了第 20 行指向该报告。

## 3. 交接手册更新

`MokrRun-项目交接.txt` 追加「十二、2026-12-04 补充」，记录：

- 加固厂商更正为 **SecShell**（不是早期 2.0.22 的 360）；
- 「GPS 轨迹异常」的确切判定规则；
- 广告链路与本项目处置；
- 当前分支链与设备版本（1.0.164）；
- 自包含程度（已覆盖 / 本轮补 / 未做）；
- 验证状态与常用命令。

## 4. 回归与装机

- 11 套 **127 例全绿**；
- 构建 **1.0.164**（`244b5b1d…`），已安装并重启体适能；
- 装载日志：`splash ad watcher installed`、`splash ad blocked -> loadAd/show`、
  `bypass watching ClassLoader.loadClass`、`gps-warning auto-dismiss installed`。

快手 `af/aj` 是否被实际加载取决于广告 SDK 是否初始化；因为开屏已拦，这条链路可能不跑，
**命中日志缺失属正常**，不影响跑步判定（见 `08_跑步判定与广告链路.md` §4 结论）。

## 5. 未做 / 待验证

1. H5 激励视频未拦（用户主动触发、带奖励）；
2. 暂停期微抖动、中途接管平滑过渡未做（后者本轮明确不做）；
3. FuckTSN 关闭状态下完整跑完并提交、服务端是否正常记录 —— 待实测确认。
