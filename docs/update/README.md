# FitNote 应用内更新发布说明

FitNote 正式版启动时会静默请求一份写死在客户端里的静态清单：

```
http://47.106.64.79:814/fitnote/update.json        （正式版专用）
http://47.106.64.79:814/fitnote/update-debug.json  （调试包 com.fitnote.app.debug 专用）
```

两份清单完全分开：正式包（包名 `com.fitnote.app`）只读 `update.json`，调试包只读 `update-debug.json`。发布调试包永远不会改到 `update.json`，正式版用户也就不会看到调试版本。

这份地址**不跟随**「账号与连接」里可改的服务器，只认你的官方服务器。

## 1. 客户端行为（v1.1.0 / versionCode 3 起）

| 场景 | 行为 |
| --- | --- |
| 每次进入前台（冷启动或从后台返回） | 后台静默拉清单；只有清单 `versionCode` 严格大于当前已安装版本才自动弹玻璃弹窗（正式包、调试包一致；已安装的版本不会再弹「已下载」，缓存里的旧 APK 会自动清理）；点「稍后」/点外部关闭只在本次前台会话内不再弹，下次进入前台重新弹出；勾选「不再提醒此版本」后持久记录该 versionCode，之后自动检查不再弹（新版本号出现自动恢复），强制更新不受限制；手动「检查更新」不受「不再提醒」影响 |
| 更多弹窗 → 底部「检查更新」 | 显示当前版本号；点击后手动检查，已有新版本则弹窗，无则提示已是最新 |
| 强制更新 | 清单 `force: true`，或当前 `versionCode < minVersionCode`：弹窗不能关闭、没有「稍后」，且已下载态也不允许跳过 |
| 点「立即更新」 | 弹窗立即收起 → 前台服务 `UpdateDownloadService`（`dataSync`）在通知栏显示进度条 + 「取消」 |
| 下载完成 | 校验 `sha256`（必填，不匹配直接删包报错）→ App 在前台且已授权「安装未知应用」时直接拉起系统安装页；否则通知变成「下载完成 · 点击安装」 |
| 后台点通知 | 已授权 → 直接进系统安装页；未授权 → 跳到本应用的「安装未知应用」授权页，回 App 后已下载弹窗里再点「立即安装」 |
| 下载中再点「检查更新」 | 弹窗显示当前进度 + 「取消下载」 |
| 下载失败 | 删除 `.part` 残留，通知「下载失败 · 点击重试」，点通知回到 App 的弹窗显示失败原因 + 「重试」 |
| 调试包（`.debug` 后缀） | 只读专用清单 `update-debug.json`（不读正式版 `update.json`）。每次进入前台同样自动静默检查，但自动弹窗和正式包一样严格要求清单 `versionCode` 大于当前已安装版本；只有手动点「检查更新」时才沿用 `versionCode ≥ 当前版本` 就算可更新的自测规则（见第 5 节）。下载完成后会校验 APK 包名必须为 `com.fitnote.app.debug`，不会误装正式包 |

## 2. 每次发版要做的事

1. **改版本号**：`app/build.gradle.kts`
   ```kotlin
   versionCode = 4          // 必须比上一版大
   versionName = "1.1.1"
   ```
2. **打正式包（release）**，产物在 `app/build/outputs/apk/release/`。
3. **算 SHA-256 和文件大小**（PowerShell）：
   ```powershell
   $apk = "app\build\outputs\apk\release\app-release.apk"
   (Get-FileHash $apk -Algorithm SHA256).Hash.ToLower()
   (Get-Item $apk).Length
   ```
4. **上传 APK** 到服务器静态目录，命名建议 `fitnote/fitnote-<versionName>.apk`：
   ```
   /你的静态根目录/fitnote/fitnote-1.1.1.apk
   ```
5. **覆盖 update.json**（模板见同目录 `update.json`）：
   ```json
   {
     "versionCode": 4,
     "versionName": "1.1.1",
     "apkUrl": "http://47.106.64.79:814/fitnote/fitnote-1.1.1.apk",
     "sizeBytes": 12845056,
     "sha256": "小写十六进制",
     "force": false,
     "minVersionCode": 1,
     "notes": "1. xxx\n2. xxx"
   }
   ```
   - `apkUrl` 必须是**绝对地址**（`http://` 或 `https://`）。
   - `sha256` **必填**；建议顺便用 `curl http://47.106.64.79:814/fitnote/fitnote-1.1.1.apk | sha256sum` 核对服务器上的文件与你本地算的一致。
   - `notes` 支持 `\n` 换行，弹窗里会滚动显示。
   - `sizeBytes` 可选；不填时进度按响应头 Content-Length 计算，都没有就显示循环进度。
   - 只想小版本提示：`force: false`、`minVersionCode` 留 `1`。想强制：`force: true`，或 `minVersionCode` 设为"低于它就强制更新"的 versionCode（比如 `3` 表示 versionCode < 3 的旧版必须升级）。
6. **验证**：装上一版正式包 → 冷启动应弹更新弹窗 → 下载 → 通知栏 → 安装覆盖。注意覆盖安装要求**同一签名**（release keystore），换签名只能卸载重装。
7. 发布完成后把 `docs/update/update.json` 同步成线上最新的那份，作为记录。

## 3. 服务器上的目录长这样

```
<静态根目录>/
└── fitnote/
    ├── update.json
    ├── fitnote-1.1.1.apk
    └── fitnote-1.2.0.apk   （旧包可以留着，方便回退清单）
```

要求：静态文件直接可 GET，返回 200，不要登录鉴权；不要对 `update.json` 做超长强缓存（客户端请求带 `Cache-Control: no-cache`，服务端最好也返回 `Cache-Control: no-cache`）。

## 4. 注意

- `versionCode` 必须单调递增，判断"有新版本"只看 `versionCode`。
- 客户端清单地址写死在 `UpdateCenter.MANIFEST_URL`，改服务器 IP 要发新包。
- 下载服务在 sha256 校验之后还会校验 APK 包名：必须与当前应用包名一致（例如 `com.fitnote.app.debug`），不一致会删包并提示“安装包包名不匹配”，避免清单配错把别的包装到用户手机上。
- 下载的 APK 存在 `cacheDir/updates/fitnote-<versionName>.apk`，通过 `FileProvider`（`${applicationId}.fileprovider`）交给系统安装器。

## 5. 用调试包自测在线更新（不装正式版也能测）

调试包（`com.fitnote.app.debug`，当前 v1.1.0 / versionCode 3）也可以推：

1. **准备要推送的调试包**：直接用 `app\build\outputs\apk\debug\app-debug.apk` 就能测（versionCode 3，同版本也被识别为可更新）；想模拟版本递增就把 `app/build.gradle.kts` 改成 `versionCode = 4`、`versionName = "1.1.1-test"` 再 `assembleDebug`。必须是**同一台电脑的 debug 签名**（同一个 debug keystore），否则覆盖安装会报签名不一致。
2. **上传 APK** 到静态目录并算校验值：
   ```powershell
   $apk = "app\build\outputs\apk\debug\app-debug.apk"
   (Get-FileHash $apk -Algorithm SHA256).Hash.ToLower()
   (Get-Item $apk).Length
   ```
3. **写入调试清单 `update-debug.json`**（不是正式版的 `update.json`；`apkUrl` 指向刚上传的 `.debug` 包）：
   ```json
   {
     "versionCode": 3,
     "versionName": "1.1.0",
     "apkUrl": "http://47.106.64.79:814/fitnote/fitnote-debug-1.1.0.apk",
     "sizeBytes": 9600000,
     "sha256": "调试包的 sha256",
     "force": false,
     "minVersionCode": 1,
     "notes": "调试包在线更新自测：1. 下载与进度通知 2. sha256 与包名校验 3. 覆盖安装"
   }
   ```
4. **手机上验证**：更多弹窗 → 底部「检查更新」→ 出现“发现新版本”（带一行“调试包测试模式”的提示）→「立即更新」弹窗收起、通知栏出现下载进度（可取消）→ 完成后自动弹系统安装页（未授权时会引导去开“安装未知应用”，或通知栏「下载完成 · 点击安装」）→ 确认覆盖安装。
5. **会拦住的情况**：`apkUrl` 指向正式包（`com.fitnote.app`）时，下载并校验 sha256 后会提示“安装包包名不匹配：下载到的是 com.fitnote.app…”，不会把正式包装上去。所以要测完整安装，务必传 `.debug` 包。
6. **手动操作时注意**：这份清单只给调试包读，正式版清单 `update.json` 保持正式版内容不动即可，不需要再改回。

## 6. 一键发布调试包（改完代码后默认这么做）

前面第 5 节的步骤已经脚本化，**每次改完代码直接跑这一条**即可，不用手动算 sha256、写清单、上传：

```powershell
& D:\家政系统\housekeeping-system\.venv\Scripts\python.exe D:\FitNote\scripts\publish_debug_update.py
```

它会依次做：

1. `gradlew :app:assembleDebug` 重新打 debug 包
2. 把 `app-debug.apk` 上传到服务器 `/opt/fitnote/update/fitnote-debug-<versionName>.apk`
3. 用 APK 实际的 `versionCode / versionName / sizeBytes / sha256` 生成 `update-debug.json` 并上传到 `/opt/fitnote/update/update-debug.json`（**不会碰正式版 `update.json`**）
4. 在服务器 `sha256sum` 核对一致，再从公网回读 `http://47.106.64.79:814/fitnote/update-debug.json` 和 APK 验证 200 与校验值
5. 真机 `46edb721` 连着就顺手 `adb install -r`；没连着会跳过并提示
6. 安装成功后自动执行 `cmd package compile -m speed -f com.fitnote.app.debug` 做全量 AOT，并用 `pm art dump` 回读确认 `status=speed`（侧载新包默认是 `verify`，不编译会全走解释/JIT）
7. 发布成功后自动完成 git 收尾：把当前代码改动提交为 `chore(debug): 发布调试包 v<versionName>` → 向 `docs/update/debug-history.jsonl` 追加一条记录并提交为 `docs(update): 记录调试包 v<versionName>`（同时同步可读版 `docs/update/CHANGELOG-debug.md`）→ 打本地轻量标签 `debug-<versionName>` → 执行 `git push origin HEAD:main refs/tags/debug-<versionName>` 推到 GitHub。任何一步失败只会打印警告并保留本地提交/标签，不影响已经上传成功的调试包；不想自动提交推送时加 `--no-git`。`promo/` 已加入 `.gitignore`，不会被自动提交带入

常用参数：`--bump`（先自动把 `versionCode` +1、`versionName` 末段 +1，再构建上传，**改完代码发布时默认带这个**）、`--skip-build`（只重新上传当前 APK）、`--no-adb`、`--no-git`、`--force`、`--min-version-code N`、`--notes "更新说明"`（不传则取最新 git 提交标题）。带 `--bump` 后手机「检查更新」会明确显示“发现新版本 v1.1.x”，安装后版本号也对得上。

服务器侧布局（已配置好）：nginx 814 站点新增 `location /fitnote/ { alias /opt/fitnote/update/; add_header Cache-Control "no-cache" always; }`，文件放在 `/opt/fitnote/update/`，公网地址 `http://47.106.64.79:814/fitnote/...`。

**SSH 凭据只给 FitNote 自己的服务器用，独立存放在项目根目录 `D:\FitNote\.deploy_credentials.json`**（已加入 `.gitignore`，不入库，也不与家政系统共用——家政系统已迁移到公司服务器）。文件格式二选一：

```json
{"host": "47.106.64.79", "port": 22, "username": "root", "password": "服务器 root 密码"}
```
```json
{"host": "47.106.64.79", "port": 22, "username": "root", "key_path": "D:/FitNote/.deploy_key"}
```

也可以用环境变量 `FITNOTE_SSH_PW`（密码）或 `FITNOTE_SSH_KEY`（私钥路径，可加 `FITNOTE_SSH_KEY_PW` 传私钥口令）临时覆盖。脚本只认这份 FitNote 凭据文件，缺失时会直接报错退出，不会回退到其他项目的凭据。

注意：debug 包与正式包已经分通道（`update-debug.json` / `update.json`），跑 `publish_debug_update.py` 不会再影响正式版的更新提示。正式版发版仍然只改 `update.json`。

### 性能对照包（`--perf`）

debug 包里的 Compose 运行时是调试版（重组追踪、LiveLiteral 等检查 AOT 消不掉）。要测“正式包应有的帧率”，跑：

```powershell
& D:\家政系统\housekeeping-system\.venv\Scripts\python.exe D:\FitNote\scripts\publish_debug_update.py --perf --bump
```

它会构建 `:app:assemblePerf`（继承 release 的 R8 优化与 release 版 Compose 运行时），包名 `com.fitnote.app.perf`、debug 签名，与正式版、debug 包三方共存；构建后直接装到真机并自动做全量 speed AOT，**不上传更新清单**。测帧脚本把包名换成 `com.fitnote.app.perf` 即可。日常自测仍用默认的 debug 发布。