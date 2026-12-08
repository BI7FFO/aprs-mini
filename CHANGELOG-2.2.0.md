# APRS Mini 2.2.0

2.2.0 在 2.1.0 的基础上补上了后台存活、可选穷举解码和几个厂商适配，versionCode 5。APK 约 494 KB。

## 后台保活

- 新增闹钟看门狗：定时/音频/iGate 任一开启时，每 5 分钟用 `setAndAllowWhileIdle` 自检一次；进程被 SIGKILL 后闹钟仍在，会重新拉起对应前台服务。功能关闭时自动撤掉闹钟。
- 新增 `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` 恢复：开机、覆盖安装后重新武装闹钟并恢复用户开启的服务。
- 冷启动接管：重新打开 App 时若开关仍开着，立即拉起服务，不必等下一轮看门狗。
- 音频服务不再因麦克风被抢占而永久退出：改为 2/4/6…30 秒退避重试，最多 6 次，成功解出一个包即重置计数。

## root 保活（可选）

- 设置 → 后台与系统新增“申请 root 权限”，只走 Magisk `su`；按钮状态与其它权限按钮一致（琥珀/绿/红/灰）。
- 授权后自动执行：`cmd deviceidle whitelist`、`RUN_IN_BACKGROUND`/`RUN_ANY_IN_BACKGROUND` appops、`am set-standby-bucket active`、`cmd activity set-inactive false`。
- 安装 `/data/local/tmp/aprs-mini-watchdog.sh`：每 90 秒检查进程，进程不在且功能仍开启时发一条带随机 token 的 `ROOT_KICK` 广播把 App 拉起来；优先使用 `--include-stopped-packages` 以尝试穿透 force-stop。
- 守护脚本单实例运行（PID 排除自己 + 安装锁 + 脚本内容相同则跳过），重复打开 App 不会重启守护。
- 撤销授权时停止并删除守护脚本。

## 冷启动状态

- iGate：默认仍在冷启动时强制关闭；新增“记住 iGate 状态（冷启动自动恢复）”勾选框（主开关注释下方），勾选后冷启动保持启用，并重新套用锁定的 iGate 配置、拉起服务、重连 APRS-IS。
- 定时发送：冷启动默认停止；新增“记住定时状态（冷启动自动恢复）”小勾选框（发送间隔注释下方）。
- 修复 iGate 快照恢复会把定时“复活”的问题：未勾选记住时，恢复快照后仍强制关闭定时。

## 音频解析

- 新增可选“穷举解析（更耗电）”：回到 1.x 的整窗穷举（3 s 环形缓冲、1.8 s 窗口、0.7 s 节拍、3 组音调 × 2 种窗口比例 × 40 个相位），运行时切换无需重启服务。
- 默认关闭；麦克风输入建议开启，AIOC 等线路输入建议关闭。

## 电池优化页

- “关闭电池优化”不再依赖系统那个无效的请求弹窗，直接跳厂商耗电页面：ColorOS/OOS/realme 落在 设置 → 电池 → 高级设置（含“耗电异常优化”“睡眠待机优化”），并适配 MIUI/HyperOS、EMUI/MagicOS、OriginOS、One UI、Flyme。
- 厂商页面多数未导出，已授权 root 时改用 `su -c am start` 打开；否则回退系统“电池优化”列表，再不行才显示设置引导。
- 补充厂商耗电包的 `<queries>`，修复 Android 11+ 包可见性导致的候选被跳过。

## 构建与测试

- versionCode 5，versionName 2.2.0。
- `tools/selftest.ps1` 新增穷举窗口用例，现 7/7 通过。
- 真机验证（OnePlus 7T Pro / Android 12）：覆盖安装保留数据、穷举模式外放解包成功、`kill -9` 后守护拉起、电池页跳转、iGate/定时冷启动四种组合。

## 已知限制

- 用户手动“强行停止”仍会清掉闹钟与广播接收器，任何保活都无法恢复，只能手动重新打开。
- root 守护依赖 Magisk `su`；token 泄漏则 `ROOT_KICK` 可被第三方用来唤醒本应用。
- 厂商耗电页组件名随 ROM 版本变化，找不到时只能回退系统列表。
- 穷举解析在底噪大时每次要扫完 240 组假设，手机端约 150–250 ms/次，耗电明显。
