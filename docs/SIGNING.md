# 签名与发布

自己构建不需要任何配置。`./build.sh` 找不到本机开发密钥时会自动生成一个，产物是 `dist/NotifDock.apk`。

[Releases](https://github.com/DipsySu/NotifDock/releases) 里的正式包由 GitHub Actions 用单独的发布密钥签名，证书指纹固定在 [release-info.sh](../scripts/release-info.sh) 的 `RELEASE_CERT_SHA256`，签名不符时构建会中断。自己构建的包和正式包的包名相同、签名不同，不能互相覆盖安装，切换时要先卸载。

核对下载的正式包：

```bash
apksigner verify --print-certs NotifDock-1.0.1.apk
```

输出里的证书 SHA-256 应与 `RELEASE_CERT_SHA256` 一致。

## GitHub 上的构建

[工作流](../.github/workflows/build.yml)在 Ubuntu 运行器上直接调用 `build.sh`。

| 触发 | 结果 |
| --- | --- |
| 推送 `main` 或提交 PR | 运行测试，构建开发签名包，保存为 `NotifDock-development`。密钥在运行器上临时生成，这个包不能覆盖已安装的版本 |
| 在 Actions 页手动运行 | 测试通过后用发布密钥签名并核对证书指纹，保存为 `NotifDock-release` |
| 推送 `版本码-版本名` 标签（如 `2-1.0.1`） | 同上，并用 `distribution/notes/<标签>.md` 作为说明创建 GitHub Release，附上 APK 和 `.sha256` |

标签必须与清单中的版本一致，对应的发布说明必须存在，否则正式构建会中断。

正式构建读取三个仓库 Secret：`RELEASE_KEYSTORE_BASE64`、`RELEASE_KEYSTORE_PASSWORD`、`RELEASE_KEY_ALIAS`。测试任务和 PR 不接触它们，密钥只在正式构建的签名步骤中解码到运行器临时目录，步骤结束即删除。能推送标签或修改工作流的人都可以让密钥签名，不要随意授予写入权限，也不要把工作流改成 `pull_request_target`。

## 首次设置发布密钥

fork 后想发布自己的正式包，也按这一节做，并把命令里的仓库名换成自己的。密钥放在仓库外，口令由命令提示输入，不要写进命令里。

生成密钥：

```bash
mkdir -p -m 700 ~/signing && keytool -genkeypair -storetype PKCS12 -keystore ~/signing/notifdock-release.p12 -alias notifdock -keyalg RSA -keysize 4096 -validity 36500 -dname 'CN=NotifDock'
```

读出证书指纹，填到 `scripts/release-info.sh` 的 `RELEASE_CERT_SHA256`。指纹是公开信息：

```bash
keytool -exportcert -alias notifdock -keystore ~/signing/notifdock-release.p12 | shasum -a 256
```

用 [GitHub CLI](https://cli.github.com/) 设置三个 Secret：

```bash
base64 < ~/signing/notifdock-release.p12 | gh secret set RELEASE_KEYSTORE_BASE64 --repo DipsySu/NotifDock
gh secret set RELEASE_KEYSTORE_PASSWORD --repo DipsySu/NotifDock
gh secret set RELEASE_KEY_ALIAS --repo DipsySu/NotifDock --body notifdock
```

最后把密钥文件和口令一起备份到密码管理器。GitHub 不能导出 Secret，丢失密钥后只能换新签名，已安装的正式包无法再覆盖更新。

在本机也可以直接用发布密钥构建，口令由 apksigner 提示输入：

```bash
KEYSTORE="$HOME/signing/notifdock-release.p12" KEY_ALIAS=notifdock ./build.sh --test
```

## 发布一个版本

1. 更新清单里的 `versionCode` 和 `versionName`，同步 `Contract.VERSION`。
2. 新建 `distribution/notes/<版本码>-<版本名>.md`。
3. 提交并推送，确认 `main` 上的构建通过。
4. 打标签并推送，例如 `git tag 2-1.0.1 && git push origin 2-1.0.1`。
