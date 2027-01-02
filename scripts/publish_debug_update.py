"""构建 debug 包并发布到官方服务器，供应用内「检查更新」自测。

做四件事：
  1. 运行 :app:assembleDebug（可 --skip-build 跳过）
  2. 把 APK 上传到服务器 /opt/fitnote/update/fitnote-debug-<versionName>.apk
  3. 用实际 versionCode / versionName / sizeBytes / sha256 生成调试清单 update-debug.json 并上传
     （调试包只读 update-debug.json，正式版只读 update.json，本脚本永远不碰 update.json）
  4. 从公网回读清单与 APK 校验，并在真机 46edb721 在线时 adb install -r；
     安装成功后自动执行 ART 全量 AOT 编译（speed），否则侧载新包会退回 verify，全程解释/JIT 执行
  5. 发布成功后自动提交当前改动、追加更新账本并提交、打 debug-<versionName> 标签，
     再把当前提交和标签推到 GitHub main（不需要推送时加 --no-git）

用法（本机）：
  & D:\\家政系统\\housekeeping-system\\.venv\\Scripts\\python.exe D:\\FitNote\\scripts\\publish_debug_update.py
  ... --skip-build --notes "自定义更新说明"
  ... --bump            # 发布前自动把 versionCode +1、versionName 末段 +1（改完代码发布时建议带上）
  ... --no-adb          # 不装手机
  ... --no-git          # 不自动 commit / 记账 / 打标签 / 推送
  ... --force           # 清单 force=true
  ... --min-version-code 1

服务器 SSH 凭据只属于 FitNote 自己的服务器（47.106.64.79），独立存放在项目根目录
D:\\FitNote\\.deploy_credentials.json（已被 .gitignore 忽略，不入库），不再读取家政系统的凭据；
也可以用环境变量 FITNOTE_SSH_PW（root 密码）或 FITNOTE_SSH_KEY（部署私钥路径）覆盖。

凭据文件格式（二选一）：
  {"host": "47.106.64.79", "port": 22, "username": "root", "password": "..."}
  {"host": "47.106.64.79", "port": 22, "username": "root", "key_path": "D:/FitNote/.deploy_key"}
"""
import argparse
import base64
import datetime
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import time
import urllib.request

import paramiko

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
APK = os.path.join(REPO, "app", "build", "outputs", "apk", "debug", "app-debug.apk")
PERF_APK = os.path.join(REPO, "app", "build", "outputs", "apk", "perf", "app-perf.apk")
GRADLE_FILE = os.path.join(REPO, "app", "build.gradle.kts")
# FitNote 自己的服务器凭据（仅本机使用，已 gitignore），不要与家政系统共用
CRED_FILE = os.path.join(REPO, ".deploy_credentials.json")
ADB = r"D:\SDK\platform-tools\adb.exe"
PHONE = "46edb721"
DEBUG_PKG = "com.fitnote.app.debug"
PERF_PKG = "com.fitnote.app.perf"
PUBLIC_BASE = "http://47.106.64.79:814/fitnote"
REMOTE_DIR = "/opt/fitnote/update"
# 调试包专用清单：正式版清单是 update.json，只给正式发布用，这里绝不覆盖它
REMOTE_MANIFEST = REMOTE_DIR + "/update-debug.json"
PUBLIC_MANIFEST_URL = PUBLIC_BASE + "/update-debug.json"
DEFAULT_NOTES = ""  # 未传 --notes 时取最新 git 提交标题，不再使用写死的旧文案
LEDGER_JSONL = os.path.join(REPO, "docs", "update", "debug-history.jsonl")
CHANGELOG_MD = os.path.join(REPO, "docs", "update", "CHANGELOG-debug.md")


def load_cred():
    pw = os.environ.get("FITNOTE_SSH_PW", "")
    key_path = os.environ.get("FITNOTE_SSH_KEY", "")
    key_pass = os.environ.get("FITNOTE_SSH_KEY_PW", "")
    host, port, user = "47.106.64.79", 22, "root"
    if os.path.exists(CRED_FILE):
        c = json.load(open(CRED_FILE, "r", encoding="utf-8"))
        host = c.get("host", host)
        port = int(c.get("port", port))
        user = c.get("username", user)
        pw = pw or c.get("password", "")
        key_path = key_path or c.get("key_path", "")
        key_pass = key_pass or c.get("key_passphrase", "")
    if not pw and not key_path:
        sys.exit(
            "缺少 FitNote 服务器凭据：请在 %s 写入 {\"host\": \"%s\", \"port\": %d, \"username\": \"%s\", \"password\": \"...\"}"
            "（或 key_path 指向部署私钥），也可用环境变量 FITNOTE_SSH_PW / FITNOTE_SSH_KEY 提供。"
            % (CRED_FILE, host, port, user)
        )
    return host, port, user, pw or None, key_path or None, key_pass or None


def _load_private_key(path, password=None):
    last = None
    for cls in (paramiko.Ed25519Key, paramiko.RSAKey, paramiko.ECDSAKey):
        try:
            return cls.from_private_key_file(path, password=password)
        except Exception as ex:
            last = ex
    raise last


def ssh_connect(cred):
    host, port, user, pw, key_path, key_pass = cred
    c = paramiko.SSHClient()
    c.set_missing_host_key_policy(paramiko.AutoAddPolicy())
    if key_path:
        c.connect(host, port=port, username=user, pkey=_load_private_key(key_path, key_pass),
                  timeout=25, banner_timeout=25, auth_timeout=25, allow_agent=False, look_for_keys=False)
    else:
        c.connect(host, port=port, username=user, password=pw,
                  timeout=25, banner_timeout=25, auth_timeout=25, allow_agent=False, look_for_keys=False)
    return c


def ssh_run(cred, cmd, timeout=180):
    c = ssh_connect(cred)
    try:
        _in, out, err = c.exec_command(cmd, timeout=timeout)
        o = out.read().decode("utf-8", "replace")
        e = err.read().decode("utf-8", "replace")
        return out.channel.recv_exit_status(), o, e
    finally:
        c.close()


def upload(cred, local, remote, chunk=120000):
    # 优先 SFTP；该服务器若拒绝 sftp 子系统则退回 base64 分块追加
    try:
        c = ssh_connect(cred)
        try:
            sftp = c.open_sftp()
            sftp.put(local, remote)
            sftp.close()
            return "sftp"
        finally:
            c.close()
    except Exception:
        pass
    b64 = base64.b64encode(open(local, "rb").read()).decode("ascii")
    first = True
    total = (len(b64) + chunk - 1) // chunk
    for i in range(0, len(b64), chunk):
        part = b64[i:i + chunk]
        redir = ">" if first else ">>"
        c = ssh_connect(cred)
        try:
            cmd = "base64 -d %s %s <<'EOF'\n%s\nEOF" % (redir, remote, part)
            _in, out, err = c.exec_command(cmd, timeout=180)
            out.read()
            e = err.read().decode("utf-8", "replace")
            st = out.channel.recv_exit_status()
            if st != 0:
                sys.exit("上传分块失败: %s" % e)
        finally:
            c.close()
        first = False
        if (i // chunk) % 10 == 0:
            print("  上传中 %d/%d" % (i // chunk + 1, total), flush=True)
    return "base64"


def read_version():
    text = open(GRADLE_FILE, "r", encoding="utf-8").read()
    vc = re.search(r"versionCode\s*=\s*(\d+)", text)
    vn = re.search(r'versionName\s*=\s*"([^"]+)"', text)
    if not vc or not vn:
        sys.exit("无法从 app/build.gradle.kts 读取 versionCode/versionName")
    return int(vc.group(1)), vn.group(1)


def bump_version():
    """versionCode +1，versionName 末段 +1（如 1.1.0 -> 1.1.1），确保每次发布都是可区分的新版本。"""
    text = open(GRADLE_FILE, "r", encoding="utf-8").read()
    vc = re.search(r"versionCode\s*=\s*(\d+)", text)
    vn = re.search(r'versionName\s*=\s*"(\d+)\.(\d+)\.(\d+)"', text)
    if not vc or not vn:
        sys.exit("无法自动递增版本号：请检查 app/build.gradle.kts 的 versionCode/versionName 格式")
    new_vc = int(vc.group(1)) + 1
    new_vn = "%s.%s.%d" % (vn.group(1), vn.group(2), int(vn.group(3)) + 1)
    text = re.sub(r"versionCode\s*=\s*\d+", "versionCode = %d" % new_vc, text, count=1)
    text = re.sub(r'versionName\s*=\s*"[^"]+"', 'versionName = "%s"' % new_vn, text, count=1)
    open(GRADLE_FILE, "w", encoding="utf-8").write(text)
    print("== 版本号递增 -> versionCode %d / versionName %s" % (new_vc, new_vn))


def build():
    print("== 构建 :app:assembleDebug", flush=True)
    r = subprocess.run(["cmd", "/c", "gradlew.bat", ":app:assembleDebug", "--console=plain", "-q"],
                       cwd=REPO, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if r.returncode != 0:
        print(r.stdout[-3000:])
        print(r.stderr[-3000:])
        sys.exit("构建失败（exit=%d）" % r.returncode)


def build_perf():
    print("== 构建 :app:assemblePerf（R8 + release Compose，包名 .perf）", flush=True)
    r = subprocess.run(["cmd", "/c", "gradlew.bat", ":app:assemblePerf", "--console=plain", "-q"],
                       cwd=REPO, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if r.returncode != 0:
        print(r.stdout[-3000:])
        print(r.stderr[-3000:])
        sys.exit("perf 构建失败（exit=%d）" % r.returncode)


def http_get(url, timeout=20):
    req = urllib.request.Request(url, headers={"Cache-Control": "no-cache"})
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return resp.status, resp.headers, resp.read()


def adb_install(apk, pkg=DEBUG_PKG):
    if not os.path.exists(ADB):
        print("未找到 adb，跳过真机安装")
        return
    out = subprocess.run([ADB, "devices"], capture_output=True, text=True).stdout
    if PHONE not in out:
        print("真机 %s 未连接，跳过安装（连上后再跑一次 --skip-build 即可）" % PHONE)
        return
    r = subprocess.run([ADB, "-s", PHONE, "install", "-r", apk], capture_output=True, text=True)
    msg = (r.stdout + r.stderr).strip()
    print("真机安装:", msg)
    if r.returncode != 0 or "Success" not in msg:
        print("安装未成功，跳过 AOT 编译")
        return
    adb_aot_compile(pkg)


def adb_aot_compile(pkg=DEBUG_PKG):
    """重装会把旧 odex 作废、退回 verify（解释+JIT）；装完立刻做一次全量 speed AOT，测帧才不受运行模式拖累。"""
    print("== 真机 AOT 编译（speed）: %s" % pkg, flush=True)
    t0 = time.time()
    try:
        c = subprocess.run(
            [ADB, "-s", PHONE, "shell", "cmd", "package", "compile", "-m", "speed", "-f", pkg],
            capture_output=True, text=True, timeout=300)
    except subprocess.TimeoutExpired:
        print("  警告：AOT 编译超时（>300s），包已安装但本次仍是 verify")
        return
    out = (c.stdout + c.stderr).strip()
    print("  编译结果: %s（%.1fs）" % (out or "exit=%d" % c.returncode, time.time() - t0))
    try:
        d = subprocess.run([ADB, "-s", PHONE, "shell", "pm", "art", "dump", pkg],
                           capture_output=True, text=True, timeout=30)
        m = re.search(r"\[status=([^\]]+)\]", d.stdout + d.stderr)
        status = m.group(1) if m else "unknown"
    except Exception as ex:
        status = "unknown(%s)" % ex
    if status == "speed":
        print("  已确认 ART 状态: status=speed")
    else:
        print("  警告：AOT 后 ART 状态为 %s（预期 speed），部分代码可能仍走解释/JIT" % status)


def _git(*args, timeout=180):
    try:
        r = subprocess.run(["git"] + list(args), cwd=REPO, capture_output=True, text=True,
                           encoding="utf-8", errors="replace", timeout=timeout)
    except subprocess.TimeoutExpired:
        return 124, "", "git 命令超时: git " + " ".join(args)
    return r.returncode, (r.stdout or "").strip(), (r.stderr or "").strip()


def git_release_state():
    """返回发布时对应的 git 提交（工作区有未提交改动时加 -dirty）。"""
    code, head, _ = _git("rev-parse", "--short", "HEAD")
    commit = head if code == 0 else ""
    code2, status, _ = _git("status", "--porcelain")
    if code == 0 and code2 == 0 and status:
        commit = (commit + "-dirty") if commit else "dirty"
    return commit


def default_notes_from_git():
    code, subject, _ = _git("log", "-1", "--format=%s")
    return subject if code == 0 and subject else ""


def record_history(version_code, version_name, size, sha, notes, commit):
    """把本次调试包发布追加到更新账本（jsonl + 可读 md），只增不改。"""
    now = datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=8))).strftime("%Y-%m-%d %H:%M:%S +08:00")
    rec = {
        "versionCode": version_code,
        "versionName": version_name,
        "publishedAt": now,
        "sizeBytes": size,
        "sha256": sha,
        "notes": notes,
        "source": "publish-script",
        "gitCommit": commit,
    }
    os.makedirs(os.path.dirname(LEDGER_JSONL), exist_ok=True)
    with open(LEDGER_JSONL, "a", encoding="utf-8", newline="\n") as fp:
        fp.write(json.dumps(rec, ensure_ascii=False) + "\n")
    if not os.path.exists(CHANGELOG_MD):
        with open(CHANGELOG_MD, "w", encoding="utf-8", newline="\n") as fp:
            fp.write("# FitNote 调试包更新记录\n\n"
                     "由 `scripts/publish_debug_update.py` 自动追加。\n\n"
                     "| 版本 | versionCode | 发布时间（+08:00） | 大小 | 更新说明 |\n"
                     "| --- | --- | --- | --- | --- |\n")
    cell = (notes or "（未记录）").replace("|", "\\|").replace("\r\n", " / ").replace("\n", " / ")
    row = "| %s | %s | %s | %.1f MB | %s |\n" % (
        version_name, version_code, now[:16], size / 1024 / 1024, cell)
    with open(CHANGELOG_MD, "a", encoding="utf-8", newline="\n") as fp:
        fp.write(row)
    print("== 已写入更新账本: %s 与 %s" % (os.path.relpath(LEDGER_JSONL, REPO), os.path.relpath(CHANGELOG_MD, REPO)))


def tag_release(version_name, commit):
    tag = "debug-%s" % version_name
    code, _, _ = _git("rev-parse", "-q", "--verify", "refs/tags/" + tag)
    if code == 0:
        print("== 标签 %s 已存在，跳过创建" % tag)
        return
    code, _, err = _git("tag", tag)
    if code == 0:
        print("== 已创建标签 %s（指向 %s，推送用 git push origin %s）" % (tag, commit, tag))
    else:
        print("== 警告：创建标签 %s 失败: %s" % (tag, err))


def git_publish(version_code, version_name, size, sha, notes):
    """发布成功后自动：提交当前代码改动 -> 记账 -> 提交账本 -> 打 debug tag -> 推 main 和 tag 到 GitHub。

    任何一步失败只打印警告并保留本地结果，不影响已经上传成功的调试包。
    """
    ledger_paths = [os.path.relpath(LEDGER_JSONL, REPO).replace("\\", "/"),
                    os.path.relpath(CHANGELOG_MD, REPO).replace("\\", "/")]
    ok = True

    # 1) 提交本次发布的代码改动（账本文件留到记账后单独提交）
    _git("add", "-A")
    for p in ledger_paths:
        _git("reset", "-q", "--", p)
    code, _, _ = _git("diff", "--cached", "--quiet")
    if code != 0:
        subject = "chore(debug): 发布调试包 v%s (versionCode %s)" % (version_name, version_code)
        rc, out, err = _git("commit", "-m", subject, "-m", notes)
        if rc == 0:
            print("== 已自动提交代码: %s" % subject)
        else:
            ok = False
            print("== 警告：自动提交代码失败: %s" % (err or out))
    else:
        print("== 工作区没有需要提交的代码改动，跳过代码提交")

    # 2) 记下本次对应的提交号（此时账本还没写入，工作区是否干净如实反映代码提交结果）
    code, head, _ = _git("rev-parse", "--short", "HEAD")
    commit = head if code == 0 else ""
    code2, status, _ = _git("status", "--porcelain")
    if code == 0 and code2 == 0 and status:
        commit = (commit + "-dirty") if commit else "dirty"
    record_history(version_code, version_name, size, sha, notes, commit)

    # 3) 提交账本
    _git("add", "--", *ledger_paths)
    code, _, _ = _git("diff", "--cached", "--quiet")
    if code != 0:
        rc, out, err = _git("commit", "-m", "docs(update): 记录调试包 v%s" % version_name)
        if rc == 0:
            print("== 已自动提交更新账本: v%s" % version_name)
        else:
            ok = False
            print("== 警告：账本提交失败: %s" % (err or out))

    # 4) 打标签并把当前提交与标签推到 GitHub 的 main
    tag_release(version_name, commit or "HEAD")
    tag = "debug-%s" % version_name
    rc, out, err = _git("push", "origin", "HEAD:main", "refs/tags/" + tag)
    if rc == 0:
        print("== 已推送到 GitHub: main + %s" % tag)
    else:
        ok = False
        print("== 警告：自动推送失败（本地提交与标签已保留，稍后可手动 git push origin HEAD:main refs/tags/%s）: %s"
              % (tag, err or out))
    return ok


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--skip-build", action="store_true")
    ap.add_argument("--no-adb", action="store_true")
    ap.add_argument("--no-git", action="store_true",
                    help="发布成功后不自动提交/记账/打标签/推送（默认全部自动做）")
    ap.add_argument("--force", action="store_true")
    ap.add_argument("--min-version-code", type=int, default=1)
    ap.add_argument("--notes", default=DEFAULT_NOTES,
                    help="更新说明；不传则取当前最新 git 提交标题并写入更新账本")
    ap.add_argument("--bump", action="store_true", help="发布前自动递增 versionCode 与 versionName 末段")
    ap.add_argument("--perf", action="store_true",
                    help="只构建 perf 性能包（R8+release Compose，包名 com.fitnote.app.perf）并装真机测帧，不上传更新")
    args = ap.parse_args()

    if not args.notes:
        args.notes = default_notes_from_git()
        if not args.notes:
            sys.exit("缺少 --notes，且无法从 git 读取最新提交标题作为更新说明")
        print("== 未传 --notes，使用最新 git 提交标题: %s" % args.notes)

    if args.perf:
        if args.bump:
            bump_version()
        if not args.skip_build:
            build_perf()
        if not os.path.exists(PERF_APK):
            sys.exit("找不到 perf APK: %s" % PERF_APK)
        version_code, version_name = read_version()
        print("== perf 包 v%s (versionCode %s)  %d 字节" % (version_name, version_code, os.path.getsize(PERF_APK)))
        if not args.no_adb:
            adb_install(PERF_APK, PERF_PKG)
        print("== 完成：perf 包已就绪（包名 %s，可与正式版/debug 包共存）" % PERF_PKG)
        return

    cred = load_cred()
    if args.bump:
        bump_version()
    if not args.skip_build:
        build()
    if not os.path.exists(APK):
        sys.exit("找不到 APK: %s" % APK)
    version_code, version_name = read_version()
    size = os.path.getsize(APK)
    sha = hashlib.sha256(open(APK, "rb").read()).hexdigest()
    fname = "fitnote-debug-%s.apk" % version_name
    apk_url = "%s/%s" % (PUBLIC_BASE, fname)
    manifest = {
        "versionCode": version_code,
        "versionName": version_name,
        "apkUrl": apk_url,
        "sizeBytes": size,
        "sha256": sha,
        "force": bool(args.force),
        "minVersionCode": args.min_version_code,
        "notes": args.notes,
    }
    mjson = json.dumps(manifest, ensure_ascii=False, indent=2) + "\n"
    print("== 版本 v%s (versionCode %s)  %d 字节  sha256=%s" % (version_name, version_code, size, sha))

    st, o, e = ssh_run(cred, "mkdir -p %s && ls -la %s" % (REMOTE_DIR, REMOTE_DIR))
    if st != 0:
        sys.exit("SSH 失败: %s" % e)

    print("== 上传 APK -> %s/%s (%s)" % (REMOTE_DIR, fname, apk_url), flush=True)
    mode = upload(cred, APK, "%s/%s" % (REMOTE_DIR, fname))
    print("  已上传（通道: %s）" % mode)

    # 清单走 base64 写入，避免引号/中文转义问题
    m64 = base64.b64encode(mjson.encode("utf-8")).decode("ascii")
    st, o, e = ssh_run(cred, "echo '%s' | base64 -d > %s && chmod 644 %s && sha256sum %s/%s && stat -c '%%s' %s/%s" % (
        m64, REMOTE_MANIFEST, REMOTE_MANIFEST, REMOTE_DIR, fname, REMOTE_DIR, fname))
    if st != 0:
        sys.exit("写清单失败: %s" % e)
    lines = [l.strip() for l in o.strip().splitlines() if l.strip()]
    remote_sha = lines[0].split()[0] if lines else ""
    remote_size = lines[1] if len(lines) > 1 else ""
    if remote_sha != sha or remote_size != str(size):
        sys.exit("服务器文件校验不一致: remote=%s/%s local=%s/%s" % (remote_sha, remote_size, sha, size))
    print("== 服务器文件 sha256/大小 一致")

    # 公网回读
    ok = False
    for _ in range(5):
        try:
            s, h, body = http_get("%s?t=%d" % (PUBLIC_MANIFEST_URL, int(time.time())))
            got = json.loads(body.decode("utf-8"))
            if s == 200 and got.get("sha256") == sha and "json" in (h.get("Content-Type") or ""):
                ok = True
                break
        except Exception as ex:
            last = ex
        time.sleep(1.5)
    if not ok:
        sys.exit("公网回读 %s 未通过校验" % PUBLIC_MANIFEST_URL)
    s, h, _ = http_get("%s?t=%d" % (apk_url, int(time.time())), timeout=30)
    print("== 公网校验通过: update-debug.json 200 application/json; APK HTTP %s, Content-Length=%s, Cache-Control=%s" % (
        s, h.get("Content-Length"), h.get("Cache-Control")))

    if args.no_git:
        commit = git_release_state()
        record_history(version_code, version_name, size, sha, args.notes, commit)
        tag_release(version_name, commit or "HEAD")
    else:
        git_publish(version_code, version_name, size, sha, args.notes)

    if not args.no_adb:
        adb_install(APK)

    print("== 完成：调试清单已写到 %s（正式版清单 update.json 未改动）；真机调试包打开「更多 → 检查更新」即可看到 v%s" % (
        PUBLIC_MANIFEST_URL, version_name))


if __name__ == "__main__":
    main()