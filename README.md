# LineageGoogleSounds

在 LineageOS 24（Android 17）上恢复 Pixel 风格的来电铃声与震动体验。

## 功能

- 使用 Google Sounds（`com.google.android.soundpicker`）作为系统铃声选择器，替代 LineageOS 自带的 AOSP Sound Picker。
- 为来电铃声保留每个铃声自带的震动模式，支持 Google Sounds 提供的同步震动与独立震动波形。
- 系统时钟（AOSP DeskClock）保持 LineageOS 原生的固定闹钟震动，不修改闹钟行为。
- 内置 Pixel 8 Pro Android 17 的官方震动波形库，包含 10 个铃声震动和 12 个通知震动。
- 通过 libxposed / LSPosed 模块实现 Java 层行为修改，不改动系统分区文件。
- 通过 KernelSU / Magisk 模块以 systemless 方式提供震动 XML 资源，可随模块更新。

## 两个模块的关系

本项目由两个**必须配合使用**的模块组成，另外还需要 Google Sounds 本体：

| 组件 | 作用 | 是否必需 |
| --- | --- | --- |
| `LineageGoogleSounds-<version>.apk`（libxposed） | 打开系统隐藏的铃声震动开关；让 Telecom 识别 `vibration_uri`；把设置里的铃声选择器重定向到 Google Sounds；提供 Google Sounds 查询震动列表的 Provider | 必需 |
| `LineageGoogleSounds-module-<version>.zip`（KernelSU / Magisk） | 把 Pixel 8 Pro 的震动 XML 挂载到 `/system/media/vibration`；开机后授予 Google Sounds `READ_MEDIA_AUDIO` | 必需 |
| Google Sounds（`com.google.android.soundpicker`） | 提供铃声/震动选择界面和震动数据源 | 必需，但不是本项目产物 |

只有 APK 时，Google Sounds 能打开，但震动列表为空；只有 KernelSU 模块时，XML 虽然存在，但系统开关未打开、也没有 Provider，仍然不会生效。

Google Sounds 可以用 LiteGapps 的 Sound Picker addon 安装，也可以自行安装任意可用的 `com.google.android.soundpicker` APK。LiteGapps addon 只负责安装 Google Sounds，**不是**本项目的代码依赖。

## 安装

### 前置条件

- LineageOS 24（Android 17），Pixel 8 Pro（husky）或其他同类设备。
- LSPosed，API 版本 **102 或更高**（模块使用 libxposed 102 的 `onSystemServerStarting`）。
- KernelSU、Magisk 或 APatch。
- 已安装 Google Sounds：推荐使用 `SoundPicker-LiteGapps-Addon-arm64-17.0.zip`，或手动安装 `com.google.android.soundpicker`。

### 安装步骤

1. **安装 Google Sounds**

   在 KernelSU / Magisk 中刷入 LiteGapps Sound Picker addon，或手动安装 Google Sounds APK，然后重启。

   确认已安装：

   ```sh
   adb shell pm list packages | grep com.google.android.soundpicker
   ```

2. **刷入本项目 KernelSU 模块**

   从 GitHub Releases 下载并刷入：

   ```text
   LineageGoogleSounds-module-<version>.zip
   ```

   不要解压后单独复制文件；请按模块方式刷入。

3. **安装并启用 libxposed 模块**

   从同一 Release 下载并安装：

   ```text
   LineageGoogleSounds-<version>.apk
   ```

   在 LSPosed 中启用 `LineageGoogleSounds`，并勾选以下作用域：

   - 系统框架（`android`，用于 system_server / Telecom）
   - 设置（`com.android.settings`）
   - 电话服务（`com.android.server.telecom`）

   时钟（`com.android.deskclock`）不需要勾选；本模块不修改闹钟行为。Google Sounds 本身也不需要勾选作用域。

4. **重启设备**

   首次安装后必须重启，让 KernelSU 模块完成挂载，并让 LSPosed 注入 system_server。

5. **确认权限**

   模块会在开机后自动执行：

   ```sh
   pm grant com.google.android.soundpicker android.permission.READ_MEDIA_AUDIO
   ```

   如果自动授权失败，可手动补一次：

   ```sh
   adb shell pm grant com.google.android.soundpicker android.permission.READ_MEDIA_AUDIO
   ```

### 验证

- 设置 → 声音与振动 → 电话铃声，应打开 Google Sounds，并能看到 Sound / Vibration 两个页签。
- 选择带震动模式的铃声后，来电应播放对应震动。
- 闹钟保持 LineageOS 原有的固定震动，这是预期行为。
- 可检查震动资源是否已挂载：

  ```sh
  adb shell ls /system/media/vibration/ringtone
  adb shell ls /system/media/vibration/notification
  ```

- 可检查 Provider 是否返回数据：

  ```sh
  adb shell content query --uri content://com.google.android.apps.haptics.provider/ringtone_vibration_list
  ```

### 常见问题

- **设置里仍然打开 AOSP Sound Picker**：确认 Google Sounds 已安装、LSPosed 已勾选“设置”作用域，并重启设置进程或设备。
- **Google Sounds 有 Sound 页签但没有 Vibration 页签**：确认 KernelSU 模块已刷入并重启；`/system/media/vibration` 不存在时 Provider 会返回空列表。
- **闹钟仍然固定震动两下**：这是当前版本的预期行为，闹钟不在本模块的修改范围内。
- **来电没有震动**：确认 LSPosed 已勾选“系统框架”和“电话服务”，且所选铃声 URI 中带有 `vibration_uri` 参数。

## CI 与发布

仓库不要求本地安装 Android SDK 或手工打包，构建与发布全部由 GitHub Actions 完成。

| 工作流 | 触发 | 产物 |
| --- | --- | --- |
| `Canary` | push、PR、手动 | `LineageGoogleSounds-canary-<version>-<sha>.apk`、`LineageGoogleSounds-module-canary-<version>-<sha>.zip` 及 `.sha256` |
| `Release` | 推送 `v*` tag | 与 tag 版本一致的签名 APK、模块 ZIP、`.sha256`，并创建 GitHub Release |
| `Init Signing Keys` | 手动 | 校验或生成 release keystore，写入下面 4 个 secret |

Release 前需要配置以下 Actions secrets（由 `Init Signing Keys` 的 `generate` 模式写入，或在仓库 Settings 中手工添加）：

```text
ANDROID_KEYSTORE_BASE64
ANDROID_KEYSTORE_PASSWORD
ANDROID_KEY_ALIAS
ANDROID_KEY_PASSWORD
```

`Canary` 与 `Release` 必须使用同一把 release key；缺少 secret 时工作流会直接失败，不会静默退化为 debug 签名。发布新版本：

```sh
# 先同步修改 app/build.gradle.kts 与 module/module.prop 的 versionName/versionCode
git tag v2.0
git push origin v2.0
```

工作流会校验 `tag`、APK `versionName/versionCode` 与 `module.prop` 完全一致，然后构建并发布。

`Init Signing Keys` 的 `generate` 模式需要传入具有 secrets 写权限的 PAT，且该 PAT 会留在 workflow_dispatch 的运行事件里；更安全的做法是在本地生成 keystore 后手动写入 secrets。

Windows 本地生成（不经过 Actions）：

```bat
scripts\init-signing-keys.cmd --alias axonex --validity 10000
```

脚本生成 `.work\signing\release.keystore`，并把四个 secret 写入 `.work\signing\secrets.txt`。将值填入仓库 Secrets 后立即删除 `secrets.txt`；`.work/` 已被忽略。可用 `LINEAGEGS_STORE_PASS` 预设口令以跳过交互输入。

## 作者与许可

作者：AxoNex <axonex@163.com>

本项目使用 [Apache License 2.0](LICENSE)。版权与归属信息见 [NOTICE](NOTICE)。
