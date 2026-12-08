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
