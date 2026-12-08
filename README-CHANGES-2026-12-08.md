# APRS Mini 2.2.0 本地改动说明（2026-12-08）

> 2.2.1 追加修复：划卡后前台通知不消失、看门狗把服务拉起的问题，详见 CHANGELOG-2.2.1.md。

本文档记录 2026-12-08 这一天在本地对 APRS Mini 做的全部修改：目的、实现方式、涉及文件、验证结果和已知限制。阅读对象是想继续维护这套代码的人（也就是作者本人），所以尽量写到“为什么这么写、坑在哪”。

- 基线：`https://github.com/Liuli-Lumine/aprs-mini`，`main`，commit `e70d6464d5b5b0ed33f17194bc6dc1b22f1d2681`（v2.1.0，2026-12-07T14:22:30Z）
- 包名：`com.dsh.aprsmini`，versionCode 5，versionName 2.2.0，minSdk 23，targetSdk 34
- 构建产物：`dist/APRS-Mini-2.2.0.apk`（约 494 KB，本地测试密钥签名）
- 验证设备：OnePlus 7T Pro（HD1910），Android 12 / ColorOS(OOS) 12，Magisk root
- 上游文件没有删除，只有新增和修改；`build/`、`dist/` 是本地构建输出，不在上游仓库里

---

## 0. 改动总览

| 类别 | 改动 | 新增文件 | 修改文件 |
| --- | --- | --- | --- |
| 后台保活 | 闹钟看门狗、开机恢复、冷启动接管、音频断流重试 | `KeepAlive.java`、`KeepAliveReceiver.java` | `BeaconService.java`、`AudioReceiveService.java`、`MainActivity.java`、`AndroidManifest.xml` |
| root 保活 | root 权限探测、系统级放行、`/data/local/tmp` 外部守护、守护回拉广播 | `RootHelper.java`、`RootKickReceiver.java` | `AndroidManifest.xml`、`MainActivity.java`、`Prefs.java`、`activity_main.xml` |
| 穷举解析 | 可选的 1.x 风格整窗穷举解调 | — | `AudioRx.java`、`SettingsBinder.java`、`Prefs.java`、`activity_main.xml`、`tools/AfskSelfTest.java` |
| 电池页跳转 | 直接跳厂商“耗电异常优化”页 | `PowerPage.java` | `MainActivity.java`、`AndroidManifest.xml`、`README.md` |
| iGate 记住状态 | 冷启动可保留 iGate | — | `MainActivity.java`、`SettingsBinder.java`、`Prefs.java`、`activity_main.xml`、`README.md` |
| 定时记住状态 | 冷启动默认关定时，可选记住 | — | `MainActivity.java`（含快照冲突修复）、`SettingsBinder.java`、`Prefs.java`、`activity_main.xml`、`README.md` |

新增的 Prefs 键：

```text
root_granted       (bool)   root 已授权（跨启动记忆）
root_token         (string) 每次安装生成的 24 位十六进制回拉 token
root_last_apply    (long)   上一次系统级放行的时间戳，做 1 小时节流
exhaustive_decode  (bool)   穷举解析开关，默认 false
igate_remember     (bool)   冷启动保留 iGate，默认 false
timer_remember     (bool)   冷启动保留定时发送，默认 false
```

---

## 1. 后台保活

### 1.1 问题

国产 ROM（ColorOS/HyperOS/EMUI）会在息屏后清理前台服务所在进程，Android 的“关闭电池优化”在 ColorOS 上只覆盖一部分路径。原来只有一个 `setOngoing(true)` 的前台通知 + `START_STICKY`，进程被 SIGKILL 后没有任何机制把它拉回来。

### 1.2 闹钟看门狗（`KeepAlive` / `KeepAliveReceiver`）

`KeepAlive` 用 `AlarmManager.setAndAllowWhileIdle` 注册一条 `RTC_WAKEUP` 闹钟，5 分钟一轮，指向 `KeepAliveReceiver`。闹钟属于系统，进程死亡后仍然存在，所以它是“复活”的锚点。

```java
// KeepAlive.java
static final long INTERVAL_MS = 5 * 60 * 1000L;

static boolean needed(Context c) {
    SharedPreferences p = Prefs.sp(c);
    return Prefs.timerEnabled(p) || audioWanted(p);   // audioWanted = iGate || (audioParse && useAudio)
}

static void sync(Context c) { if (needed(c)) arm(c); else cancel(c); }
```

要点：

- `needed()` 与 `MainActivity.startReceiversIfNeeded()` 保持同一判定，避免“用户关了音频但闹钟还在每 5 分钟把服务拉起来”的空转。
- 只有功能开启时才武装闹钟；用户主动停止后 `sync()` 自动取消，不常驻。
- `KeepAliveReceiver` 收到广播后先 `sync()` 再 `startNeeded()`，保证即使某次启动抛异常，下一轮闹钟仍然存在。
- 冷启动接管：`MainActivity.onCreate()` 里如果发现功能仍是开启状态，直接 `startForegroundService`，不用等 5 分钟；同时把闹钟 5 秒后触发一次作为兜底。
- 开机与升级：`BOOT_COMPLETED`、`MY_PACKAGE_REPLACED` 都会重新武装闹钟并恢复服务；如果 root 已授权，还会在后台线程重装 root 守护（见 2.3）。

### 1.3 服务自愈

`BeaconService` 与 `AudioReceiveService` 各加了一个 `private static volatile boolean running` 和 `isRunning()`，供 `KeepAliveReceiver` 判断“已经活着就别重复启动”。`running` 在 `startForeground` 成功后置 true，在 `stopEverything()`/`onDestroy()` 置 false。

音频服务原来在麦克风被抢占（来电、其它录音应用）时直接 `stopSelf()`，等于永久停摆。现在改成退避重试状态机：

```java
private static final int MAX_RETRIES = 6;

private void scheduleRetry(String message) {
    if (!KeepAlive.audioWanted(Prefs.sp(this))) { broadcastState(false, message); return; }
    if (retries >= MAX_RETRIES) { broadcastState(false, message + "（连续重试 6 次仍失败）"); return; }
    stopReceiver();
    retries++;
    long delay = Math.min(30000L, 2000L * retries);   // 2/4/6/.../30 秒
    broadcastState(true, message + "，" + delay / 1000 + " 秒后重试（" + retries + "/6）");
    main.postDelayed(this::startReceiver, delay);
}
```

解码成功一个包就把 `retries` 归零，避免一次偶发错误把计数永久抬高。

### 1.4 冷启动接管

`MainActivity.onCreate()` 末尾：

```java
if (Prefs.timerEnabled(p)) startBeaconService(BeaconService.ACTION_START);
if (KeepAlive.audioWanted(p)) startAudioService();
```

这里必须放在 `refreshAllUi()` 之后：`startBeaconService()` 会读写 `timerOn` 并刷新定时页控件，提前调用会 NPE。

---

## 2. root 保活

### 2.1 权限探测（`RootHelper.check()`）

只走 Magisk 的 `su`（不接 Shizuku）：

```java
process = Runtime.getRuntime().exec(new String[]{"su", "-c", "id"});
process.waitFor(9000, TimeUnit.MILLISECONDS);
// exit 0 且输出含 uid=0  -> GRANTED
// exit 非 0              -> DENIED（用户点了拒绝 / 授权被撤销）
// 没有 su 或超时         -> NO_ROOT
```

超时当作 `NO_ROOT` 而不是 `DENIED`，避免 Magisk 弹窗还没点就把按钮刷成红色。

### 2.2 系统级放行（`RootHelper.applyKeepAlive()`）

授权后执行一批 root 命令，等价于把 ColorOS 的几层开关一次性放开：

```text
cmd deviceidle whitelist +<pkg>      # 系统省电白名单（等价于忽略电池优化）
dumpsys deviceidle whitelist +<pkg>  # 老系统回退写法
cmd appops set <pkg> RUN_IN_BACKGROUND allow
cmd appops set <pkg> RUN_ANY_IN_BACKGROUND allow
am set-standby-bucket <pkg> active   # 待机分组固定 active
cmd activity set-inactive <pkg> false
```

一次 `su -c` 执行整段脚本，避免每行一条命令导致多次 root 握手；用 `root_last_apply` 做 1 小时节流，服务每次启动只刷新一次，不会每分钟 fork 一个 root shell。

### 2.3 外部守护脚本

脚本写到 App 的 cache 目录（App 可写、root 可读），再由 root 复制到 `/data/local/tmp/aprs-mini-watchdog.sh` 并 `setsid` 启动。实际内容：

```sh
#!/system/bin/sh
# APRS Mini root watchdog, installed by the app.
me=$$
for p in $(pgrep -f '^/system/bin/sh /data/local/tmp/aprs-mini-watchdog.sh$'); do
  [ "$p" = "$me" ] || exit 0        # 单实例：已经有同类进程就退出
done
PKG=com.dsh.aprsmini
PREFS=/data/data/com.dsh.aprsmini/shared_prefs/aprs_mini.xml
TOKEN=<每次安装生成的随机 token>
while true; do
  sleep 90
  if pidof "$PKG" >/dev/null 2>&1; then continue; fi
  if ! grep -qE 'name="(timer_enabled|audio_parse|igate_enabled)" value="true"' "$PREFS" 2>/dev/null; then
    continue                        # 功能都关着就不要把进程拉起来
  fi
  am broadcast --include-stopped-packages -a com.dsh.aprsmini.ROOT_KICK \
    -n "$PKG/.RootKickReceiver" --es token "$TOKEN" >/dev/null 2>&1 \
  || am broadcast -a com.dsh.aprsmini.ROOT_KICK \
    -n "$PKG/.RootKickReceiver" --es token "$TOKEN" >/dev/null 2>&1
done
```

踩过的坑与对应写法：

1. **`pkill -f` 自杀**：安装脚本本身是 `sh -c "<整段脚本>"`，命令行里包含脚本路径，`pkill -f aprs-mini-watchdog.sh` 会把安装进程自己杀掉。改成锚定完整 argv：
   `pkill -f '^/system/bin/sh /data/local/tmp/aprs-mini-watchdog.sh$'`。
   注意 Android 的 `/proc/<pid>/cmdline` 里 argv[0] 是 `/system/bin/sh` 而不是 `sh`，所以模式必须以 `/system/bin/sh` 开头。
2. **单实例**：多次打开 App 会多次安装，曾经出现 3 个守护进程。现在有三层保护：
   - 守护脚本启动时用 `pgrep` 排除自己，发现已有同类进程立即 `exit 0`；
   - 安装脚本用 `mkdir /data/local/tmp/aprs-mini-watchdog.lock` 做原子锁（失败重试 10 秒，超时删锁），串行化并发安装；
   - 安装前先比较 cache 里的脚本与 `/data/local/tmp` 的副本（`cmp -s`），内容一致且进程在跑就直接跳过，避免每次冷启动都重启守护。
3. **toybox `flock` 不可用**：`exec 9>>file; flock -n 9` 在 mksh + toybox 下报 `Bad file descriptor`（高号 fd 未被子进程继承），所以最终没有用 flock，而是用 PID 比较。
4. **force-stop 后的广播**：ROM 把“划卡”升级成 force-stop 时，包进入 stopped 状态，普通广播会被丢弃。`am broadcast --include-stopped-packages` 是唯一有机会穿透的写法；老版本 `am` 不支持该参数时回退到普通广播。
5. **划卡不会杀守护**：守护是 `/data/local/tmp` 下由 init 收养的独立进程，和 App 的任务栈无关；只有重启、手动 `pkill`、Magisk 撤销 root 才会停。

卸载/撤销：`RootHelper.stopWatchdog()` 用同样的锚定模式 `pkill` 并删除脚本；`applyRootState(DENIED)` 时会调用。

### 2.4 回拉入口的安全模型（`RootKickReceiver`）

`RootKickReceiver` 是 `exported="true"` 的（root shell 才能给它发广播），但必须带正确 token：

```java
String expected = Prefs.get(p, Prefs.ROOT_TOKEN, "");
String got = intent.getStringExtra("token");
if (expected == null || expected.length() < 16 || !expected.equals(got)) return;
```

token 是每次安装生成的 12 字节随机数（24 位十六进制），存在 App 私有 SharedPreferences 里；第三方应用读不到，也就无法伪造广播把本应用反复唤醒。守护脚本里的 token 写死在脚本里，脚本位于 `/data/local/tmp`（untrusted_app 的 SELinux 上下文访问不到）。

接收成功后依次 `KeepAlive.sync()`（重新武装闹钟）和 `KeepAlive.startNeeded()`（拉起缺少的服务）。

### 2.5 UI 状态机

按钮在 设置 → 后台与系统，`btn_root`：

- `UNKNOWN`：琥珀色，文字“申请 root 权限”
- `GRANTED`：与其它权限按钮一致的浅绿底 + 绿字，“root 权限（已授权，后台已放开）”
- `DENIED`：红底白字，“root 权限已被拒绝”，仍可再点（重新检测）
- `NO_ROOT`：灰底深灰字，“本机无 root 权限”

授权成功后在 `io` 线程执行 `applyKeepAlive(..., force=true)` 与 `installWatchdog()`，再回主线程 Toast；冷启动时 `maybeRestoreRootGrant()` 只做节流后的刷新（不重复安装守护，除非内容变化）。

---

## 3. 穷举解析（可选）

### 3.1 背景

上游 2.1.0 的解调改成了“流式半比特相关 + 跳变同步”（`AfskDemod`），每个采样只算一次 1200/2200 Hz 滑动相关，靠过零检测位边界。它的优点是省电、多帧、误差不累积；缺点是麦克风的频偏、AGC、削波会让固定的 1200/2200 Hz 假设失配。1.x 用的是整窗穷举：每 0.7 s 取 1.8 s 音频，枚举音调、窗口比例和相位，CRC 通过即接受，容错明显更好。

实测反馈“解析不如以前”，于是把它做成可选开关，默认关闭。

### 3.2 实现（`AudioRx`）

- 环形缓冲：`short[SR * 3]`（3 秒 @48 kHz），无论是否开启穷举都在采样循环里写入，保证切换后立刻有数据。
- 窗口与节拍：`WINDOW_SAMPLES = SR * 18 / 10`（1.8 s），`DECODE_EVERY_SAMPLES = SR * 7 / 10`（0.7 s），与 1.1.0 完全一致。
- 解码：把最近 1.8 s 从环里线性化后交给 `Afsk1200.demodulate()`，它内部枚举 3 组音调（1200/2200、1150/2150、1250/2250 Hz）× 2 种窗口比例（1.0 / 0.75 位）× 0~39 个采样相位，CRC 通过才返回。
- 去重：`lastPacket` + 4 秒窗口，避免同一个包被连续多个窗口重复上报。
- 运行时切换：每 250 ms（与静噪阈值刷新同一个节拍）重读 `exhaustive_decode`，变化时 `reset()` 流式解调器并清零节拍计数，**不需要重启音频服务**。
- 两套路径互斥：穷举开启时不再跑流式解调和 6 dB 去加重 FIR，避免双份 CPU；关闭时恢复原来的双路（原始 + 去加重）流式解调。

性能（桌面 JVM，48 kHz mono，1.8 s 窗口）：

- 有信号且第一组假设就命中：约 1 ms/次
- 纯底噪要扫完 240 种组合：约 69 ms/次；手机上大致 150–250 ms，每 0.7 s 一次，CPU 明显上升——这就是界面上标注“更耗电”的原因。

### 3.3 界面

在“启用音频解析（后台占用麦克风）”下面：

- 勾选框：`穷举解析（更耗电）`，`buttonTint` 用绿色（与其它解析开关一致）
- 注释：`穷举解析在使用麦克风时效果更好，但更耗电。使用 AIOC 或其他音频输入方案建议关闭。`

开关值存 `exhaustive_decode`，由 `SettingsBinder` 绑定/加载/保存。

### 3.4 测试

`tools/AfskSelfTest.java` 新增 `exhaustiveWindow()`：把调制好的包按 0.5 幅度混进 1.8 s 底噪，直接调用 `Afsk1200.demodulate()`，要求还原原包。现在自测 7/7 通过。真机上用同一段音频外放、麦克风接收，日志里能稳定解出测试报文。

---

## 4. “关闭电池优化”按钮跳厂商页面

### 4.1 为什么原来没作用

原来的实现是 `Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`。这个 action 在 OOS/ColorOS 上由 `com.android.settings/.fuelgauge.RequestIgnoreBatteryOptimizations` 处理，但真正管后台的是厂商电池应用，而且它自己的页面大多是 `exported=false`，普通应用 `startActivity` 会直接 `SecurityException`。另外 Android 11+ 的包可见性还会让 `getActivityInfo()` 对未声明 `<queries>` 的包直接抛 `NameNotFoundException`，导致候选被静默跳过——这是第一次改完“点了没反应”的根因，logcat 里是 `missing ComponentInfo{...}`。

### 4.2 `PowerPage` 候选表

按 `Build.BRAND + Build.MANUFACTURER` 分类，最具体的排在前面：

| 品牌 | 首选组件 | 说明 |
| --- | --- | --- |
| OPPO / OnePlus / realme | `com.oplus.battery/com.oplus.powermanager.fuelgaue.IntellPowerSaveScence` | 设置 → 电池 → 高级设置（含“耗电异常优化”“睡眠待机优化”） |
| 老 ColorOS | `com.coloros.oppoguardelf/com.coloros.powermanager.fuelgaue.IntellPowerSaveScence` | 同页面的旧包名 |
| 再回退 | `...fuelgaue.PowerConsumptionActivity` | 电池详情页 |
| 小米 / Redmi / POCO | `com.miui.powerkeeper/com.miui.powerkeeper.ui.HiddenAppsConfigActivity` | 应用智能省电；回退自启动管理 |
| 华为 / 荣耀 | `com.huawei.systemmanager/com.huawei.systemmanager.power.ui.HwPowerManagerActivity` | 耗电管理；荣耀用 `com.hihonor.systemmanager` |
| vivo / iQOO | `com.iqoo.secure/com.iqoo.secure.ui.phoneoptimize.BgStartUpManager` | 后台启动管理 |
| 三星 | `com.samsung.android.lool/com.samsung.android.sm.ui.battery.BatteryActivity` | 电池 |
| 魅族 | `com.meizu.safe/com.meizu.safe.security.SafeMainActivity` | 安全中心 |

### 4.3 启动顺序

```text
for 每个候选:
    getActivityInfo() 存在? 否 -> 跳过
    startActivity() 成功 -> 结束
    SecurityException -> 记为 rootTarget（只记第一个）
如果 rootTarget 存在且 root 已授权:
    Toast “正在打开系统耗电设置…”
    io 线程: su -c am start -n <component>     // root 可以启动未导出的系统页面
否则:
    ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
    再否则 ACTION_BATTERY_SAVER_SETTINGS
    都失败才弹三步引导对话框
```

`AndroidManifest.xml` 里补了各厂商电池包的 `<queries>`（`com.oplus.battery`、`com.coloros.oppoguardelf`、`com.miui.powerkeeper`、`com.huawei.systemmanager` 等），否则 `getActivityInfo()` 拿不到信息。

实机结果：点按钮后 `mCurrentFocus` 变成 `com.oplus.battery/...IntellPowerSaveScence`，落在高级设置页，截图见 `screenshots/battery-advanced.png`。

---

## 5. iGate 记住状态

### 5.1 原逻辑

`onCreate()` 里 `coldStart && igateEnabled` 就强制关闭 iGate 并清 `igate_paused`；随后 `restoreIgateSnapshot()` 恢复启用 iGate 前保存的主设置快照。设计意图是“iGate 是要人值守的，重启后必须手动再开”。

### 5.2 新逻辑

在 iGate 主开关的注释下方、同呼号冷却上方加勾选框：

- `cb_igate_remember`：`记住 iGate 状态（冷启动自动恢复）`
- 注释：`仅推荐常驻台站开启。`
- 存 `igate_remember`

冷启动判定改成：

```java
boolean igateWasOn       = coldStart && Prefs.igateEnabled(p);
boolean igateRemembered  = igateWasOn && Prefs.igateRemember(p);
boolean wasIgateOnColdStart = igateWasOn && !igateRemembered;
if (wasIgateOnColdStart) {
    p.edit().putBoolean(Prefs.IGATE_ENABLED, false)
            .putBoolean(Prefs.IGATE_PAUSED, false).apply();
}
```

勾选后走“恢复”分支：

```java
applyIgateAutoConfig();      // 重新套用 SSID→10、/r、网络+音频、定时，并锁 UI
updateIgateUi();
refreshRemoteState();
startReceiversIfNeeded();
AprsIsSession.get(this).reconnect();
```

`applyIgateAutoConfig()` 是启用 iGate 时用的同一个方法，保证恢复的站点不会停在“半套配置”（例如用户升级后 prefs 被手工改过）。注意这里**不能**调用 `saveIgateSnapshot()`，否则会把 iGate 配置当成“用户原始设置”覆盖掉真正的快照。

暂停状态（`igate_paused`）在 remembered 分支里不清零，保留“已暂停转发但没关闭”的语义。

实机验证：`igate_remember=true` + `igate_enabled=true` → force-stop → 冷启动，`igate_enabled` 仍为 true，`ssid_text=10`、`icon=/r`、`timer_enabled=true`，音频/信标两个前台服务都在，网络状态显示“iGate 双向：APRS-IS 接收中”。

---

## 6. 定时发送记住状态

### 6.1 新策略

定时发送与 iGate 改为同一策略：**冷启动默认停止**，用户可在“发送间隔”注释下方勾选小开关保留：

- `cb_timer_remember`：`记住定时状态（冷启动自动恢复）`，13sp，绿色 `buttonTint`
- 存 `timer_remember`

冷启动：

```java
if (coldStart && Prefs.timerEnabled(p) && !Prefs.timerRemember(p)) {
    p.edit().putBoolean(Prefs.TIMER_ENABLED, false)
            .putLong(Prefs.NEXT_SEND_AT, 0L).apply();
}
```

勾选时保留 `timer_enabled`，由 1.4 的冷启动接管 `startBeaconService(ACTION_START)` 拉起服务，`NEXT_SEND_AT` 若仍在未来则沿用原节拍。

### 6.2 快照冲突（容易踩）

关闭 iGate 时会 `restoreIgateSnapshot()`，而快照里包含 `IGATE_SNAP_TIMER`（启用 iGate 之前的定时状态），恢复时会把 `TIMER_ENABLED` 写回 true，等于把刚关掉的定时又打开。修复：在 `wasIgateOnColdStart` 分支里、`restoreIgateSnapshot()` 之后按同一策略再强制关一次：

```java
if (wasIgateOnColdStart) {
    restoreIgateSnapshot();
    if (!Prefs.timerRemember(p)) {
        p.edit().putBoolean(Prefs.TIMER_ENABLED, false)
                .putLong(Prefs.NEXT_SEND_AT, 0L).apply();
    }
    updateIgateUi();
    refreshTimerUi();
    refreshRemoteState();
}
```

注意 iGate 启用期间 `applyIgateAutoConfig()` 会强制 `TIMER_ENABLED=true`，这是 iGate 自身要求，不受 `timer_remember` 影响。

实机验证：

- `timer_remember=false` + `timer_enabled=true` → 冷启动后 `timer_enabled=false`、`next_send_at=0`，无 `BeaconService`
- `timer_remember=true` + `timer_enabled=true` → 冷启动后仍为 true、`next_send_at` 正常、`BeaconService` 在跑
- `igate_snap_timer=true` + iGate 未记住 → 冷启动后 iGate 关、定时也被强制关（快照没有复活定时）

---

## 7. 构建、签名与安装

- 构建：`powershell -ExecutionPolicy Bypass -File build.ps1`，需要 JDK 21+、Android SDK Platform 34、build-tools 34.0.0（`aapt2`/`apksigner`）与 36.0.0 的 `d8.jar`。脚本支持非 ASCII 路径（内部复制到临时 ASCII 目录再构建）。
- 签名：本地测试密钥 `_sdk/test.jks`，别名 `aprsminitest`，口令在 `_sdk/test-key-password.txt`。签名不同会导致 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`，需要先卸载；同签名直接 `adb install -r` 即可保留数据与权限。
- 数据保留的覆盖安装（同签名）：

```powershell
adb install -r --no-incremental D:\DSH-workspace\aprs-mini\dist\APRS-Mini-2.2.0.apk
```

- 签名不同又要保数据时（root），流程是：停止应用 → `su` 备份 `/data/data/com.dsh.aprsmini` → `pm uninstall` → 装新包 → `cp -a` 回数据目录 → `chown -R <新uid>` → `restorecon -R` → `pm grant` 重新授权运行时权限。

---

## 8. 文件清单（相对上游）

新增：

- `app/src/main/java/com/dsh/aprsmini/KeepAlive.java`：闹钟看门狗与 `startNeeded()`
- `app/src/main/java/com/dsh/aprsmini/KeepAliveReceiver.java`：闹钟/开机/升级广播入口
- `app/src/main/java/com/dsh/aprsmini/RootHelper.java`：root 探测、系统放行、守护安装/卸载、token
- `app/src/main/java/com/dsh/aprsmini/RootKickReceiver.java`：token 校验后的回拉入口
- `app/src/main/java/com/dsh/aprsmini/PowerPage.java`：厂商耗电页候选表

修改：

- `AndroidManifest.xml`：`RECEIVE_BOOT_COMPLETED`；`KeepAliveReceiver`、`RootKickReceiver` 注册；厂商包 `<queries>`
- `BeaconService.java`：`running` 标志、`KeepAlive.arm/sync`、root 放行刷新、`onDestroy` 同步闹钟
- `AudioReceiveService.java`：`running` 标志、麦克风退避重试、`stopEverything()` 收敛退出路径
- `AudioRx.java`：3 s 环形缓冲、1.8 s / 0.7 s 穷举窗口、运行时切换、去重
- `MainActivity.java`：冷启动接管、iGate/定时记住状态、root 按钮状态机、电池页跳转链、保活引导
- `Prefs.java`：新增 6 个键与访问器
- `SettingsBinder.java`：穷举解析、iGate 记住、定时记住的绑定/加载/保存
- `activity_main.xml`：`btn_root` + 提示、`cb_exhaustive` + 注释、`cb_igate_remember` + 注释、`cb_timer_remember`
- `tools/AfskSelfTest.java`：穷举窗口用例
- `README.md`：后台保活、root 保活、穷举解析、定时/iGate 记住状态、电池页说明

构建产物（不参与源码 diff）：`build/`、`dist/APRS-Mini-2.2.0.apk`、`screenshots/*.png`。

---

## 9. 验证记录

- `tools/selftest.ps1`：7/7 通过（单包、定向消息、UTF-8 长注释、背靠背、1/4 衰减加噪、穷举 1.8 s 含噪窗口、静音不出假包）
- 真机（OnePlus 7T Pro / Android 12）：
  - 同签名覆盖安装，callsign/iGate 配置/开关全部保留
  - 生成 AFSK WAV 外放、麦克风接收，穷举模式下解出 `BI7FFO-5>APRS,WIDE1-1:>APRS Mini exhaustive decode test`
  - `kill -9` 主进程后 12 秒被 root 守护拉回，两个前台服务恢复
  - 电池按钮落到 `com.oplus.battery/...IntellPowerSaveScence`
  - iGate/定时“记住/不记住”四种冷启动组合均符合预期

---

## 10. 已知限制

1. 用户在系统里“强行停止”应用会清掉闹钟和广播接收器，任何保活都无效，只能手动重新打开；root 守护只能提高普通杀进程后的存活率。
2. `dataSync` 前台服务在 targetSdk 35+ 有 6 小时/24 小时限制；本项目 targetSdk 34，暂未触发。若以后升到 35，需要改用 `location` 或 `specialUse` 类型。
3. root 守护依赖 Magisk 的 `su`；撤销授权后守护脚本仍在跑但广播 token 失效，需要 `RootHelper.stopWatchdog()` 或手动 `pkill`。
4. 厂商耗电页组件名随 ROM 版本变化，`PowerPage` 只覆盖到 ColorOS 11+/MIUI/EMUI/OriginOS/One UI/Flyme 的常见名字；找不到时回退系统“电池优化”列表。
5. 穷举解析在底噪大时每次要扫完 240 组假设，手机端单次 150–250 ms，长期开启会明显增加耗电；AIOC 等线路输入建议用默认的流式解调。
6. `ROOT_KICK` 接收器是导出的，安全性依赖 token；token 泄漏（例如被 root 应用读取）后可被用来反复唤醒本应用。
