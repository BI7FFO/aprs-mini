# APRS Mini 2.2.2

2.2.2 把“划卡”改成真正的硬关闭：进度、通知、进程全部结束，root 授权也不能让它复活。versionCode 7。

## 划卡 = 彻底关闭

- `AudioReceiveService` / `BeaconService` 的 `onTaskRemoved()` 现在执行：
  1. `stopForeground(true)` 撤掉常驻通知；
  2. `stopSelf()` 停掉服务；
  3. `KeepAlive.suspendAndKill()`：同步写入 `services_suspended=true`（用 `commit()`，避免进程先死导致标记丢失）、取消看门狗闹钟，然后 `Process.killProcess(myPid())` 杀掉整个进程。
- 因此划卡后：前台服务消失、通知消失、应用进程也不在，和其它应用划卡的表现一致。
- 无论是否开启定时/音频/iGate、是否授予 root，划卡都执行同一套逻辑。

## 防止“复活”

- `services_suspended` 为 true 时：
  - 闹钟看门狗 `KeepAlive.needed()` 直接返回 false，不会重新武装；
  - root 守护脚本每 90 秒的检查会 grep 该标记并跳过，不会发 `ROOT_KICK`；
  - `RootKickReceiver` 收到广播也会忽略；
  - 两个服务的 `onStartCommand()` 开头都检查该标记，返回 `START_NOT_STICKY`，防止系统在进程被杀后按 sticky 语义重启服务。
- 重新打开 App 时清除标记并恢复：定时/音频/iGate 按原有开关自动启动，配置不变。

## 其它

- 按 Home 键切后台不受影响（`onTaskRemoved` 只在最近任务被移除时触发）。
- versionCode 7，versionName 2.2.2；其余功能与 2.2.1 相同，见 `CHANGELOG-2.2.1.md` 与 `CHANGELOG-2.2.0.md`。

## 海拔链路重做（2026-12-08 本机版）

版本号仍保持 2.2.2 / versionCode 7，只替换海拔实现。

### 修复 EGM96 网格方向

- 内置 `egm96_1deg.bin` 按 GeographicLib PGM 约定存储：第 0 行是 +90°，代码却按 −90° 读取，等于拿对跖点的 geoid 值做修正。
- 实测误差：纽约 +47.7 m、乌鲁木齐 +73.7 m、北京 −24.4 m、香港 −12.8 m，全球最坏 104.7 m。
- 改为 `row = 90 − lat` 后与 GeographicLib GeoidEval 一致：纽约 −32.74（参考 −32.77）、北京 −9.58（−9.92）、香港 −2.23（−2.18）、乌鲁木齐 −63.60（−64.32）。

### 高度来源与基准

- 优先级改为：Android 14+ `Location.getMslAltitudeMeters()` → 新近 NMEA GGA（MSL）→ `Location.getAltitude()` → 气压计 → 在线高程。
- Android 14+ 直接用系统海平面高；只有勾选“GPS 高度是椭球高”时才用 EGM96 换算 GPS 源。
- 原“海拔自动校准（EGM96）”复选框改为上述语义，不再与手动校准互斥。

### 垂直精度与滤波

- 每个高度估算 1σ：API 26+ `getVerticalAccuracyMeters()`、Android 14+ MSL 精度、NMEA GSA 的 VDOP×4、兜底水平精度×2.5。
- 新增 `AltitudeFilter`（一维卡尔曼）：过程噪声按静止/步行/骑行/车行四档；静止台站 90 秒后 σ≈0.9 m；4σ 野值丢弃，连续 3 个才跟随；180 秒无数据自动重启。
- 替换原来的 120 m 跳变阈值 + 25%/10% 低通。

### 已知点校准（保留）

- 输入已知海拔后计算本地偏移并持久化，对所有自动高度生效，切换椭球换算不丢；校准后重置滤波器。

### 负海拔

- 去掉三处 `Math.max(0, ·)`，吐鲁番等负海拔不再归零；`/A=` 低于海平面时输出六字符 `-NNNNN`，超范围则省略。

### 手动/自动误切修复

- 输入框原来的“获得焦点即锁定为手动”改为“文本变化才锁定”：从设置页 / 权限弹窗返回、Activity 重建导致的焦点恢复，以及误触滚动，都不会再把海拔或坐标悄悄切成手动。
- 清空海拔框改为回到自动（与速度、方向一致），不再留下“手动 + 空值”。
- 主页提示文案同步为“修改海拔、速度或方向框会锁定该项为手动”。

### 自检

- 新增 `tools/Egm96SelfTest.java`（6 个权威点 + 南北半球分离）与 `tools/AltitudeFilterSelfTest.java`（6 项行为）。
- `tools/selftest.ps1` 现在跑 AFSK 7 + EGM96 7 + 滤波 6 = 20 项，全过。
