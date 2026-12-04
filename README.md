<div align="center">

<img src="app/src/main/res/drawable-nodpi/mask_icon.png" width="128" alt="MokrRun" />

# 随心跑 · MokrRun

**在地图上画一条线，让它替你跑完**

[![Release](https://img.shields.io/badge/release-v1.0.155-3482FF?style=flat-square)](../../releases)
[![Download](https://img.shields.io/badge/download-APK-2EA44F?style=flat-square&logo=android&logoColor=white)](../../releases/latest)
[![License](https://img.shields.io/badge/license-MIT-green?style=flat-square)](LICENSE)
[![Platform](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#-兼容性)
[![Framework](https://img.shields.io/badge/LSPosed-Xposed-8A2BE2?style=flat-square)](#-安装)
[![Language](https://img.shields.io/badge/Java-8-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](#-从源码构建)
[![Stars](https://img.shields.io/github/stars/QaQ-ciallo/MokrRun?style=flat-square&color=FFB300)](../../stargazers)

一个 LSPosed 模块：把「校园跑」类应用的轨迹与步数，变成可规划、可调速、可复现的模拟。

<br/>

### ⬇️ 下载

[**MokrRun-1.0.155.apk**](../../releases/latest) · Android 8.0+

<sub>所有版本见 [Releases](../../releases) 页</sub>

> **已发布：1.0.155**（上方链接指向当前 Release）。
> **下一个版本：1.1.0** —— 已在分支完成候选构建与验证，Release 上线后此处与下载链接一并切换。

</div>

---

## 📑 目录

- [✨ 特性](#-特性)
- [📸 界面](#-界面)
- [🚀 快速开始](#-快速开始)
- [🔧 工作原理](#-工作原理)
- [⚙️ 参数与实测数据](#️-参数与实测数据)
- [🧩 兼容性](#-兼容性)
- [❓ FAQ](#-faq)
- [🛠️ 从源码构建](#️-从源码构建)
- [📝 更新日志](#-更新日志)
- [🧭 维护与交接](#-维护与交接)
- [⚠️ 免责声明](#️-免责声明)
- [📄 许可](#-许可)

---

## ✨ 特性

| | 能力 | 说明 |
|---|---|---|
| 🗺️ | **画线即跑步** | 全屏地图点击即加途经点，起点可单独用十字准星对准 |
| 🎯 | **位置与步数同源** | 同一个 250 ms tick 驱动插值与步频，物理上不会「步数涨了位置没动」 |
| 🎚️ | **速度可调** | 设置页调速，步频与步长按步态规律自动换算（默认 4.8 m/s） |
| 🛰️ | **定位质量伪装** | 卫星数、GPS 状态、精度状态、provider 一并伪装，让应用读到健康的质量字段；**不保证消除应用自身的 GPS 异常提示**（见「已知限制」） |
| 🧭 | **GNSS 卫星合成** | 直接向系统 GNSS 回调推送 12~16 颗星的合成状态 |
| 🙈 | **反检测（自包含）** | `isMock` / `isFromMockProvider` 恒 false；开发者选项 / USB 调试读成未开启；虚拟定位类包名从包列表隐藏；su / magisk / frida 文件与命令检测返回阴性；**无需其它模块配合** |
| 🚫 | **开屏广告清理** | 启动页广告不加载、不展示，冷启动直达首页；H5 内的激励视频保持可用 |
| 🌊 | **轨迹拟人化** | 位置沿路线法向带小幅慢变抖动，不再贴着折线走；点间速度保持在应用判定阈值内 |
| 🏃 | **人脸识别自动停表** | 中途弹出人脸识别立刻冻结位置，识别完自动继续，不会超出 150 米窗口 |
| 🪟 | **悬浮窗一键控制** | 可拖动的悬浮面板：开始 / 暂停 / 继续 / 结束 |
| 🕘 | **最近三条路线** | 画过的路线自动留档，超出淘汰最旧的 |
| 🔒 | **无需 adb 改系统设置** | 装好后只需在 LSPosed 勾选作用域；首次运行需授予**定位**与**悬浮窗**权限 |

---

## 📸 界面

<div align="center">

| 首页 | 画路线 | 起点校准 | 跑步中 |
|:---:|:---:|:---:|:---:|
| <img src="docs/img/home.png" width="200" /> | <img src="docs/img/route.png" width="200" /> | <img src="docs/img/origin.png" width="200" /> | <img src="docs/img/run.png" width="200" /> |

| 悬浮窗 | 设置 |
|:---:|:---:|
| <img src="docs/img/float.png" width="240" /> | 速度 / 步频 / 步长 / 反检测开关 |

</div>

---

## 🚀 快速开始

### 环境要求

| 项 | 要求 |
|---|---|
| Android | 8.0（API 26）及以上 |
| Root | 需要（解锁 Bootloader） |
| 框架 | LSPosed（或兼容的 Xposed 实现），Xposed API ≥ 93 |
| 系统 | 原生 Android / LineageOS / MIUI / HyperOS |

### 安装

1. 从 Releases 下载 `MokrRun-1.0.153.apk` 并安装（升级安装时如需回滚，见文末「升级与回滚」）
2. 打开 **LSPosed** → 模块列表 → 启用「随心跑」
3. 进入作用域设置，**勾选目标应用**（默认 `com.bxkj.student`）
4. 强制停止目标应用一次，让它重新加载模块

> 首次打开「随心跑」需要手动允许**悬浮窗**与**定位**权限。

### 使用

```
① 首页点「启用并打开体适能」→ 进入「已启用 · 待配置」（目标应用显示真实位置）
② 悬浮窗「开始」→ 打开本次路线配置：修改起点 / 绘制路线（只写草稿，不动目标位置）
③「确认路线并开始」→ 一次性下发并开始运行（等待目标进程回执，超时会明确提示）
④ 运行中：悬浮窗「暂停」= 位置冻结在原地；「继续」= 沿原路线接着跑；「结束」= 交还真实定位
```

运行中可随时：拖动悬浮窗、暂停（位置冻结）、结束后交还真实定位。

---

## 🔧 工作原理

```
┌────────────────────┐                     ┌────────────────────────┐
│  MokrRun（控制端）   │  Intent / 广播      │  目标应用进程            │
│                    │ ──────────────────→ │                        │
│  画路线 / 调参数     │  cfg+origin+route   │  MotionEngine（250ms）  │
│  悬浮窗控制         │                     │   ├ 折线插值推进         │
│                    │ ←──── CMD 广播 ──── │   └ 步频累加 → 步数      │
└────────────────────┘                     │                        │
                                           │  LocationProbe          │
                                           │   └ 接管 LocationManager │
                                           │  SDKLocationHook        │
                                           │   ├ AMapLocation getter  │
                                           │   └ 定位质量报告          │
                                           │  GnssHook               │
                                           │   └ 合成卫星状态          │
                                           │  SensorHook             │
                                           │   └ 注入步数事件          │
                                           └────────────────────────┘
```

**几个关键设计**

- **位置与步数共享一个时间轴**：每 250 ms 推进一次，二者不可能漂移
- **两条零权限配置通道**：启动 Intent（`mokr_cfg/mokr_origin/mokr_route/mokr_run`）+ 显式广播（`com.mokrun.app.CMD`）。广播通道会一并携带配置，用于绕开「ContentProvider 冷启动被系统拦截」的情况
- **坐标系**：地图瓦片是 GCJ-02，控制端与引擎内部统一用 GCJ-02，下发前不再二次转换
- **四态状态机**：`0` 未开始（不接管定位）/ `1` 运行中 / `2` 暂停（位置冻结）/ `3` 预备（会话已启用，显示真实位置、不推进不计步）
- **回执走 ResultReceiver**：确认/预备的结果由目标进程通过 binder 回执返回，模块按 `session`/`token` 匹配，超时明确失败，不谎报成功

---

## ⚙️ 参数与实测数据

默认配方（`ConfigSync.buildLine()` 每次「开始 / 暂停 / 继续」随广播下发）：

```
speed=4.8  cadence=3.12  stride=1.54  spdmax=5.0  sat=14  qr=2  acc=0
```

**速度上限是实测出来的**（同一场次热切换，窗长 40~62 s，对比引擎与目标应用里程增量）：

| 设定速度 | 引擎实测 | 目标应用增量速率 | 比值 | 判定 |
|---|---|---|---|---|
| 2.8 m/s（10 km/h） | 2.76 | 2.80 | 1.01 | ✅ |
| 3.5 m/s（12.6 km/h） | 3.53 | 3.39 | 0.96 | ✅ |
| **5.0 m/s（18 km/h）** | 4.99 | 4.74 | 0.95 | ✅ |
| 5.5 m/s（19.8 km/h） | 5.64 | 2.64 | 0.47 | ❌ 只认一半 |
| 6.2 m/s（22 km/h） | 6.28 | 3.15 | 0.50 | ❌ 只认一半 |

> 结论：目标应用的速度上限在 **5.0~5.5 m/s** 之间，超过会**丢点但仍画轨迹**。
> 2 km 的合格窗口是 5~16 分钟 → 推荐 **4.5~5.0 m/s**（2 km 约 7 分钟）。

**关于「GPS 轨迹异常」提示**：早期观察到质量报告里 `getGPSStatus = 0`、`getGPSSatellites = 0`（室内真实只有 3 颗星），模块会把这类字段伪装成健康值。**但该提示是否消失取决于应用自身的判定逻辑，本项目未证实因果关系**，因此不把它写成「已解决」；实机记录见 `docs/实机验收-20261118/报告-2026-11-18.md` §12。

---

## 🧩 兼容性

| 环境 | 状态 | 说明 |
|---|---|---|
| 原生 Android / LineageOS | ✅ | 配置通道直接可用 |
| MIUI / HyperOS | ✅ | 已适配；注意 ContentProvider 冷启动会被拦，广播通道兜底 |
| 目标应用 `com.bxkj.student` | ✅ | 实测 v2.0.22（360 加固，业务代码在壳内） |

**已验证的设备**：小米 15（24129PN74C）/ HyperOS Android 16 (API 36) / SukiSU Ultra + LSPosed。

> 其他「校园跑」应用理论上可用，但定位 SDK 不同的话，需要补充对应的 hook。
> 目标应用若被加固，静态反编译拿不到业务逻辑，只能以运行时 hook 为主。

---

## ❓ FAQ

**Q：悬浮窗不出现？**
A：检查系统设置里是否允许「随心跑」显示在其他应用上层。

**Q：点了开始但位置不动？**
A：先确认画过路线——只有起点没有途经点时，位置会固定在起点，里程与步数也不会增长。其次确认目标应用在模块更新后重启过。

**Q：跑到路线尽头会怎样？**
A：沿原路折返（不会瞬移回起点）。折返不新增画路线时没有的线段，位置与里程始终一致；到尽头自动掉头，可一直跑下去。

**Q：目标应用显示里程只有一半？**
A：速度超过 5.5 m/s 了。降到 4.8~5.0 即可，引擎侧也有 `spdmax=5.0` 兜底。

**Q：目标应用一直亮「GPS ✕」/ 弹「轨迹异常」？**
A：质量字段没伪装到位。本模块会一并伪装 `getGPSStatus`、`getGPSSatellites`、`getSatellites`、`getGpsAccuracyStatus`，并向系统 GNSS 回调推送合成卫星；若仍异常，用 `adb logcat | grep "getter stats"` 看实际取值。

**Q：改了速度没反应？**
A：设置页写的是本地参数，需要在悬浮窗点一次「开始 / 暂停 / 继续」把它下发给目标进程；引擎侧还有 5.0 的硬上限。

**Q：换签名后装不上？**
A：Android 不允许签名不同的同包名覆盖安装，先卸载旧版本。

---

## 🛠️ 从源码构建

没有 Gradle，用一套手工流水线：`aapt2 → javac → r8/d8 → zip → zipalign → apksigner`。

```powershell
$env:MOKR_TOOLS   = "<工具链目录>"   # 内含 jdk/、bt/android-14/、r8/r8.jar、android.jar
$env:MOKR_KS      = "<你的 keystore 路径>"
$env:MOKR_KS_PASS = "<密码>"

.\build.ps1                            # 主模块
.\build.ps1 -Bump                      # 递增版本号后再构建
.\build.ps1 -VerifyOnly                # 只对现有产物做验签
.\tools\probe\build-probe.ps1          # 测试探针
.\install.ps1                          # 安装到已连接设备
```

工具链要点：

- **R8 9.5.29**：build-tools 自带的 `d8 8.2.2` 在遇到匿名内部类时会抛 `NullPointerException`，必须换 R8
- **需要 Python**：`build.ps1` 用 Python 的 `zipfile` 把 dex 与 assets 打进 APK
- **中文路径**：`aapt2` / `d8` 不支持，用 `mklink /J` 映射到纯 ASCII 路径
- **版本号**：`version.txt` 是 versionCode（默认原样使用，`-Bump` 才递增）；`version_name.txt` 是 versionName；
  构建时回写 manifest 与 `BuildConfigTag`
- **可复现**：固定 `MOKR_BUILD_STAMP=yyyyMMdd-HHmm` 后，同一份源码在干净副本里可构建出逐字节一致的 APK
- **验签**：`apksigner verify` 失败时脚本以非零状态退出，不会留下「构建成功但签名无效」的产物

---

## 📝 更新日志

### v1.1.0

- **不依赖其它模块**：开发者选项 / USB 调试读取、定位质量字段、自绘安全检查类、Root 文件与命令、
  通知权限、快手联盟风控的 root 检测，全部由本模块自行处理；关闭第三方模块后完整流程可正常跑完
- **开屏广告**：启动页不再加载、也不再展示开屏广告，冷启动直达首页（H5 内的激励视频保持可用）
- **轨迹更自然**：位置沿路线法向带小幅慢变抖动，不再贴着折线走；点间速度保持在阈值以内
- **「GPS 轨迹异常」提示**：应用每隔一段时间会做一次轨迹质量巡检，弹窗带「继续跑步」旁路按钮，
  本模块会自动点掉，跑步不被打断；结束提交时若出现「直接提交」提示，仍需手动确认一次
- 位置按「此刻」插值，应用在任意时刻采样到的位移都等于 `速度 × 间隔`，分段配速不再黄绿交替


### v1.0.120

- 修复接管期间补发系统完成回调的反射访问问题（P1）：不再从非公开的 IRemoteCallback 代理实现类取方法，改为经公开接口 ndroid.os.IRemoteCallback 解析 sendResult(Bundle)（无编译期依赖，解析一次后缓存）
- 补发失败时固定日志 onComplete notify failed -> <cause>，仍保持「接管期间不投递真实位置」；新增跨包非公开代理、null 回调、失败日志三类回归
- 文档更正：有路线的暂停（mode=2）仍处于接管状态（位置冻结、真实回调丢弃），只有结束（mode=0）才交还真实定位

### v1.0.119

- 修复系统定位回调 hook 挂错类名（P1）：API 30+ 的载体是 `LocationManager$LocationListenerTransport.onLocationChanged(List<Location>, IRemoteCallback)`，此前按 Android 10 的旧命名挂钩，导致接管期间真实定位事件完全没被拦截
- 改为候选类名（Android 10 旧命名 / Android 11~16 新命名）+ 对 `onLocationChanged` 所有重载挂钩，并补发系统等待的 `onComplete`；一个载体都没命中时明确日志告警

### v1.0.118

- 修复带配置的控制命令（悬浮窗「结束/暂停/继续」走广播 + cfg）没有取消人脸冻结的问题：结束后不再被 3 分钟超时改回运行；App 侧状态变化在冻结期间也立即生效
- 修复卡顿后距离与步数使用不同时间窗（5 秒间隔曾出现 24 米 / 6 步）：两者共用 `min(dt, 2s)` 的有效运动时间
- 修复同类型不同 Sensor 的误注销：计步注册改按 Sensor 实例记录，注销精确到具体 Sensor
- 修复单次定位双源回调：接管期间 `requestSingleUpdate` 由合成流独占；系统连续回调在接管期间被丢弃，**结束（mode=0）**后才交还真实定位（有路线的暂停 mode=2 仍属接管：位置冻结、真实回调继续被丢弃）

### v1.0.117

- 修复非法/超范围参数（含 `Infinity`、`NaN`）导致的失控补步循环：所有数值入口按业务区间校验，每 tick 补步加 `dt` 与步数双上限
- 修复冻结/暂停/结束与配置轮询的状态冲突：显式命令取消冻结并清掉超时任务，恢复只回冻结前的模式，轮询只有值变化才改状态
- 修复路线末端瞬移：到端点后沿原路折返，位置与里程继续 1:1 同步
- 修复清空路线只改缓存标识、无有效路线仍累计里程与步数（只有起点时位置固定在起点，与 FAQ 一致）
- 修复暂停时 `Location.getSpeed()` 仍报运行速度（暂停/未开始返回 0）
- 传感器监听器按类型精确注销；单个 listener 抛异常不再中断同一步对其他 listener 的投递
- 补齐定位监听器的 `removeUpdates` 同步与单次定位投递后释放
- 修复 `onNewIntent` 读取旧 Intent（新配置不生效）；只带 `cfg` 的下发不再清空路线
- 修复 12 参 `Builder.addSatellite` 的参数顺序与单位（载频 Hz、basebandCn0 0~63 dB-Hz）
- 修复任意弹窗关闭即解除人脸冻结；日志限流不再跳过冻结判断

### v1.0.115

- 修复「定位质量」判定：伪装 `AMapLocationQualityReport.getGPSStatus / getGPSSatellites` 及 `getSatellites / getProvider / isMock / isFixLastLocation / altitude / gpsAccuracyStatus`
- 新增 `GnssHook`：向系统 GNSS 回调推送合成卫星状态（自适应 API 36 的 12 参 `Builder.addSatellite`）
- `Location` 补 `satellites / maxCn0 / meanCn0` extras，对齐真实 GPS 的数据形态
- 速度上限实测并落地为 5.0 m/s；默认速度改为 4.8 m/s（2 km ≈ 7 分钟）
- 步数跨场次单调递增，避免 `TYPE_STEP_COUNTER` 回退
- 中途人脸识别自动停表 / 恢复（150 米窗口内）
- 配置改走广播通道携带 `cfg/origin/route`，绕开 ContentProvider 冷启动被拦
- 弹窗探针覆盖 `Dialog.show / PopupWindow / AppCompat / Material`

<details>
<summary>更早的版本</summary>

- **v1.0.101**：暂停不再跳变、悬浮窗精简、步数按 listener 去重
- **v1.0.97**：暂停/继续/结束改用 `Activity.onCreate` 注册广播接收器
- **v1.0.x**：打通悬浮窗到目标应用的完整控制链路
- **v1.0.0**：首个可用版本（画线、插值推进、步数注入、悬浮窗）

</details>

---

## 🧭 维护与交接

接手维护前先读这三份（按顺序）：

| 文档 | 作用 |
|---|---|
| [维护交接约定](docs/维护交接约定.md) | 接手核对四步、证据分级、缺陷与发布口径、时间断言的写法 |
| [预备接管与路线确认](docs/预备接管与路线确认-2026-11-18.md) | 产品契约：四态状态转移表、确认协议、各 hook 在四态下的行为 |
| [交付记录 1.0.156–1.0.158](docs/交付-1.0.156-1.0.158-2026-11-21.md) | 本分支的改动、测试矩阵、实机证据与边界 |

> 一句话分工：**交付记录说明实际发生了什么，产品契约说明预期应该怎样。** 两者冲突时按缺陷处理。

---

## ⚠️ 免责声明

本项目仅用于学习 Android 定位 / 传感器 API 的 hook 技术，以及加固应用的运行时分析方法。
请勿用于伪造体测、竞赛或其他需要真实运动数据的场景；由此产生的一切后果由使用者自行承担。

---

## 📄 许可

[MIT](LICENSE)

<div align="center">

**如果这个项目对你有帮助，点个 ⭐ 就是最好的支持**

[![Star History Chart](https://api.star-history.com/svg?repos=QaQ-ciallo/MokrRun&type=Date)](https://star-history.com/#QaQ-ciallo/MokrRun&Date)

</div>

---

## ⚠️ 已知限制

- **轨迹质量提示**：应用会定期检查轨迹质量并弹出提示。本模块会自动越过「继续跑步」，跑步不被打断；
  结束提交时的「直接提交」仍需手动确认一次。
- **人脸识别后掉登录**：出现过，根因未定位。
- **室内定位精度**：只有网络定位时约 30 m；选起点会优先等待 ≤20 m 的点，等不到才回落到较粗的点并提示年龄与精度。
- **隐私协议**：首次冷启动仍需手动同意（不会自动点）。
- **检测绕过范围**：覆盖开发者选项、定位质量字段、Root 文件/命令、通知权限、开屏广告；
  非常规 ROM 或系统级检测不在覆盖范围内。

## 🔄 升级与回滚

- **升级**：直接 `adb install -r MokrRun-1.1.0.apk` 覆盖安装，prefs 与已保存路线保留；
  升级后如 LSPosed 作用域丢失，需要重新勾选目标应用并强制停止目标应用一次。
- **回滚**：`adb install -r -d MokrRun-<旧版本>.apk`（`-d` 允许降级）。旧版本缓存与路线格式兼容，
  但 1.0.153 的 `draft*` / `sessionId` 键在旧版本中不会被读取，不影响旧版本运行。
- **彻底清理**：`adb shell pm clear com.mokrun.app`（会清掉路线、草稿与会话）。
