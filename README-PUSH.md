# 推送与发版说明

这份文件独立于 `README.md`：README 讲「这个软件是什么、怎么用、技术细节」，这里只讲**发版时必须遵守的规矩**——哪些要做、哪些不能做。

版本：2.3.0（versionCode 11） · 仓库：<https://github.com/BI7FFO/aprs-mini>

---

## 一、必须做

1. **署名**
   - 提交作者必须是本人：`BI7FFO <118560674+BI7FFO@users.noreply.github.com>`。
   - 项目作者行保持 `BI7FFO · DeepSeek Harness`（README 文末、关于页、Release 末尾三处一致）。
   - 不要把作者写成第三方或工具方；工具是协作者，不是作者。

2. **先 README，后 Release**
   - README 必须已经把本次版本讲清楚：功能、用法、字段格式、限制。
   - 技术细节（报文格式、字节数、算法、类名）**只写 README 和 `CHANGELOG-X.Y.Z.md`**。

3. **Release 正文只写用户能感知的东西**
   - 写：新增了什么、解决什么问题、怎么用、怎么升级、有什么限制。
   - 不写：字段怎么拼、多少字节、哪个类改了什么、调试过程、内部路径。

4. **Release 附件必须齐全**
   - `APRS-Mini-X.Y.Z.apk`（签名与上一版一致，可覆盖安装）。
   - `README.md`（就是仓库里那份，**不要另写一份**）。
   - 可选：源码 zip。

5. **推送顺序**
   - 先 `git push origin main`，再 `git push origin vX.Y.Z`；或 `git push --follow-tags`。
   - 推之前 `git status` 必须是干净的。

6. **版本号四舍五入对齐四件事**
   - `build.ps1` 里的 `--version-code` / `--version-name`
   - README 顶部表格
   - 关于页文案（`activity_main.xml` 与 `MainActivity` 的回退值）
   - tag 名与 APK 文件名

## 二、绝对不要做

1. **不要提交密钥**：`keystore/`、`*.jks`、`storepass.txt` 一律不进仓库（`.gitignore` 已挡，别用 `-f` 强推）。
2. **不要把 APK 提交进仓库**：`dist/`、`build/`、`*.apk` 只作为 Release 附件。
3. **不要换签名密钥**：换钥匙意味着所有已装用户无法覆盖安装，必须卸载重装、数据丢失。
4. **不要对已发布的 tag 做 `--force` 或 `amend`**：`v2.3.0` 推上去之后，改动只能发新版本、新 tag。
5. **不要把技术细节塞进 Release 正文**：那里是给用户看的，不是给开发者看的。
6. **不要提交本机临时记录**：`.snapshot.txt`、临时日志、mock 服务器地址这类东西，发布前确认是否必要；`Mock` 只作本地联调。
7. **不要改 README 里的署名或项目地址**：`https://github.com/BI7FFO/aprs-mini`（改名前的旧地址不要出现在公开文档里）。

## 三、这一次怎么推（2.3.0）

本机（`D:\DSH-workspace\aprs-mini-upstream`）已经把仓库、提交、tag 全部做好了，只差推送：

```powershell
cd D:\DSH-workspace\aprs-mini-upstream
git remote add origin https://github.com/BI7FFO/aprs-mini.git
git push -u origin main
git push origin v2.3.0
```

创建 Release：

- 页面：<https://github.com/BI7FFO/aprs-mini/releases/new?tag=v2.3.0>
- 标题：`APRS Mini 2.3.0`
- 正文：粘贴 `RELEASE-2.3.0.md`
- 附件：`release/APRS-Mini-2.3.0.apk` + `release/README.md`

装了 `gh` 并已 `gh auth login` 的话，直接：

```powershell
gh release create v2.3.0 release/APRS-Mini-2.3.0.apk release/README.md `
  --title "APRS Mini 2.3.0" --notes-file RELEASE-2.3.0.md
```

## 四、发布前自查清单

- [ ] `git status` 干净，没有未提交改动
- [ ] `git log -1` 的作者是 BI7FFO
- [ ] `git tag -l` 里有 `v2.3.0`，且指向本次发布提交
- [ ] APK 能覆盖安装（签名指纹 `C1:F6:CC:4A…5D:94:5C`）
- [ ] README 版本表格、关于页、tag、APK 文件名版本号一致
- [ ] Release 正文没有技术细节
- [ ] Release 附件含 APK 与 README.md
- [ ] 仓库里没有 `keystore/`、`*.jks`、`*.apk`
