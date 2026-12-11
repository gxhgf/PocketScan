# 口袋扫描（PocketScan）

[![CI](https://github.com/gxhgf/PocketScan/actions/workflows/ci.yml/badge.svg)](https://github.com/gxhgf/PocketScan/actions/workflows/ci.yml)
[![Release](https://github.com/gxhgf/PocketScan/actions/workflows/release.yml/badge.svg)](https://github.com/gxhgf/PocketScan/actions/workflows/release.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
[![Privacy](https://img.shields.io/badge/privacy-no%20network%20%C2%B7%20no%20account-brightgreen.svg)](PRIVACY.md)

一个纯本地的 Android 文档扫描 MVP：**拍照 → 自动找边 → 透视校正 → 增强 → 多页管理 → 导出 PDF → 系统分享（微信/钉钉/邮件等）**。

不联网、不需要账号、不做 OCR。扫描与 PDF 生成全部在手机本地完成。

> 这是独立实现，没有使用 CamScanner 的代码、素材或商标。图像处理基于 Apache-2.0 的 OpenCV。

---

## 下载与安装

### 官方渠道

唯一的官方下载地址是本仓库的 [Releases](../../releases) 页面：

- 最新版：<https://github.com/gxhgf/PocketScan/releases/latest>
- 只认这里发布的 `PocketScan-<版本>.apk`。网盘、群文件、他人转存、第三方下载站里的同名安装包**都不是官方包**，请不要安装。

### 系统要求

- Android 7.0（API 24）及以上
- 架构：arm64-v8a / armeabi-v7a（不支持 x86 模拟器）

### 安装步骤

1. 用**系统浏览器**打开上面的 Releases 链接（微信/QQ 内置浏览器可能拦截 APK，可点右上角“在浏览器打开”）；
2. 下载 `PocketScan-<版本>.apk` 和 `SHA256SUMS.txt`；
3. 按下方[安全与验真](#安全与验真)核对哈希；
4. 点击安装，按系统提示允许“安装未知来源应用”；
5. 安装完成后可以在系统设置里关掉该来源的安装权限。

### 出现“未备案 / 开发者未验证”提示怎么办

国内手机从应用商店之外安装 APK 时，系统或浏览器常会提示：

- **“该应用未备案 / ICP 未备案”**：本项目通过 GitHub 分发，GitHub 域名无法做中国 ICP 备案，开发者也没有在手机厂商平台完成应用备案；
- **“开发者未验证 / 未知开发者”**：安装包不是来自系统应用商店，手机无法核验发布者身份。

这两类提示说明“来源没有经过平台认证”，**并不等于安装包被篡改**。判断依据应该是文件哈希和签名（见下节），确认一致后再继续安装。

> 不要为了安装而关闭手机的安全防护/纯净模式，也不要安装来源不明的“破解版”“加速版”。如果希望彻底避免这类提示，需要走国内应用商店上架或完成 APP 备案——这是分发渠道问题，不是安装包本身能解决的。详见[分发与合规](#分发与合规)。

### 安全与验真

每个 Release 都附带 `SHA256SUMS.txt`，Release 说明里也会写出哈希：

```bash
# Linux / macOS
sha256sum -c SHA256SUMS.txt

# 或手动比对
shasum -a 256 PocketScan-<版本>.apk
```

Windows：`certutil -hashfile PocketScan-<版本>.apk SHA256`。

签名证书（v0.1.1 起固定，后续升级包必须一致）：

```bash
apksigner verify --print-certs PocketScan-<版本>.apk
# 证书 SHA-256: e6b52e8541ac67cc4cebe5aec9ec8adbee3733458be485b746a3db261f4a59fc
```

- 哈希或证书对不上 → 立即停止安装并删除文件；
- 如果将来更换签名，会在 Release 说明里明确标注，并提示需要先卸载旧版。

### 升级与卸载

- v0.1.1 起使用项目自己的 release 签名，后续小版本可直接覆盖升级；
- v0.1.0 是 debug 签名，与 v0.1.1 不同，从 v0.1.0 升级需要**先卸载旧版**。卸载会删除应用内已导出的 PDF，请先分享或保存；
- 应用私有目录（`Android/data/com.pocketscan.app/...`）会随卸载被系统清除，重要文件请提前导出。

---

## 功能

- 调用**系统相机**拍照（`ACTION_IMAGE_CAPTURE`），拍完自动回到裁剪；对焦/HDR 用厂商相机的能力，且**不需要相机权限**
- 自动检测文档四角（OpenCV：Canny + 轮廓 + 四边形拟合）
- 手动拖动四角微调，拖动时左上角显示放大镜；单点独立拖动，带凸四边形/最小边长/内角约束，不会把框拖歪或拖翻
- 透视校正（`getPerspectiveTransform` + `warpPerspective`）
- 透视校正后自动摆正：估计残余倾斜角并转正，可在裁剪页关闭
- 四种效果：自动增强（默认）/ 原图 / 灰度 / 黑白（去阴影）
- 多页管理：缩略图、旋转、改滤镜、删除、清空
- 导出 A4 PDF（系统 `PdfDocument`，无第三方 PDF 库），可选 无 / 3% / 5% 页边距
- 通过 `FileProvider + ACTION_SEND` 调用系统分享面板，微信/钉钉可直接接收 PDF
- Android 10+ 可一键复制到系统 `下载/PocketScan`
- 已导出的 PDF 在首页列出，可打开、分享、删除

## 环境要求

- Android Studio Ladybug（或更新）
- JDK 17
- Android SDK 35（compileSdk 35，minSdk 24）
- 首次构建需联网下载 Gradle/AndroidX/OpenCV 依赖

## 构建与运行

```bash
# 直接用 Android Studio 打开本目录，等待 Sync 完成后运行 app
# 或命令行：
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

安装到手机：

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

> `app-debug.apk` 约 53 MB。已在 `defaultConfig` 里用
> `ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }` 只保留手机架构，
> 去掉了 x86/x86_64 模拟器用的 OpenCV 原生库（原来 4 ABI 时约 150–200 MB）。
> 正式分发仍建议打 AAB 或按 ABI 拆包：
>
> ```bash
> ./gradlew bundleRelease   # app/build/outputs/bundle/release/app-release.aab
> ```
> 如需在 x86_64 模拟器上跑，临时把 `abiFilters` 里加上 `x86_64` 即可。

### 签名与发布

release 包使用项目自己的签名密钥（v0.1.1 起）：

- 密钥文件：`keystore/pocketscan-release.jks`，口令在同目录的 `keystore.properties`
- 两者都已在 `.gitignore` 里，**不会进仓库**；请务必备份 `.jks`，丢失后无法再覆盖升级已发布版本
- 本地构建：有 `keystore/keystore.properties` 时自动签名，没有时回退到 debug 签名（方便 fork 直接构建）

```bash
./gradlew assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

CI 首次使用前需要配置仓库 Secrets（`Settings → Secrets and variables → Actions`）：

| Secret | 内容 |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | `base64 -w0 keystore/pocketscan-release.jks` |
| `RELEASE_STORE_PASSWORD` | keystore 口令 |
| `RELEASE_KEY_ALIAS` | 密钥别名（默认 `pocketscan`） |
| `RELEASE_KEY_PASSWORD` | 密钥口令 |

推送 `v*` 标签即可自动构建签名 APK 并发 Release：

```bash
git tag v0.1.2 && git push origin v0.1.2
```

真机测试建议：

1. 点“扫描”，系统相机会被拉起（首次可能询问是否允许打开相机）；
2. 对着白纸/合同/书页拍照，拍完自动回到裁剪页；
3. 检查自动找边，失败时拖动四角；
4. 依次试四种滤镜；
5. 连续拍 3–5 页，导出 PDF；
6. 在系统分享面板选择微信/钉钉发送。

## 工程结构

```text
app/src/main/java/com/pocketscan/app/
├── PocketScanApp.kt              # 启动时加载 OpenCV
├── MainActivity.kt
├── model/Models.kt               # Quad / FilterMode / ScannedPage
├── scanner/
│   ├── DocumentDetector.kt       # 自动找边
│   ├── PerspectiveCorrector.kt   # 透视校正
│   └── ImageProcessor.kt         # 纸面白平衡/去阴影/色阶/USM/二值化
├── session/ScanSessionViewModel.kt
├── data/
│   ├── DocumentRepository.kt     # 已导出 PDF 的目录与列表
│   └── PdfExporter.kt            # Bitmap -> A4 PDF
├── util/
│   ├── BitmapUtils.kt            # 采样解码 + EXIF 旋转 + 存图
│   └── ShareUtils.kt             # 分享 / 打开 / 保存到下载
└── ui/
    ├── nav/PocketScanNavHost.kt
    ├── home/HomeScreen.kt
    ├── camera/CameraScreen.kt
    ├── crop/CropScreen.kt
    ├── crop/CropOverlay.kt
    ├── document/DocumentScreen.kt
    └── theme/
        ├── Theme.kt
        └── SystemBars.kt
```

## 处理链路

```text
系统相机拍照（ACTION_IMAGE_CAPTURE + EXTRA_OUTPUT，JPEG + EXIF）
  └─ 采样解码到长边 2800~4000（按 largeHeap 可用堆分档），按 EXIF 旋转
      └─ DocumentDetector：灰度 → 高斯模糊 → Canny → 闭运算
            → findContours → approxPolyDP(4 点) → 面积最大者
            → 失败则用最大轮廓的 minAreaRect
          └─ 用户拖动四角微调（单点独立拖动 + 几何约束）
              └─ PerspectiveCorrector：四点变换拉正
                  └─ AutoDeskew：投影方差估计残余倾斜并转正（可关闭）
                  └─ ImageProcessor：自动增强 / 原图 / 灰度 / 黑白
                      └─ 保存 base.png（无损）+ page.jpg（成品）
                          └─ PdfExporter：A4 595x842pt，等比居中
                              └─ FileProvider + ACTION_SEND
```

关键参数集中在：

- `BitmapUtils.processingMaxDim()`：按设备内存分档的处理长边上限（2400~3600），越大越清晰、越吃内存；
- `DocumentDetector.kt` 的 `MAX_DETECT_DIM = 1000`：找边时的降采样尺寸；
- `ImageProcessor.kt`：背景估计核大小、黑/白点分位、色阶 gamma、锐化系数、二值化窗口与常数。

### 增强算法（v5）

三种效果共用同一套“扫描仪”预处理，解决手机室内拍照偏暗、纸面发灰发黄的问题：

1. **纸面白平衡**：取最亮 15% 像素（基本是纸面）估计纸张颜色，以三通道最大值为目标做增益（增益限制在 0.6–1.6），避免压暗正确通道。
2. **光照背景估计**：大核形态学闭运算把文字“填掉”，只保留纸面亮度，再做高斯平滑，得到光照图。
3. **除法归一化**：`纸面 / 光照图 × 255`，一次性消除阴影、暗角和亮度不均。
4. **黑白点色阶**：用 1.5% 分位当黑点、纸面分位当白点做拉伸，纸面强制到 255，文字压到接近 0。
5. **按模式收尾**：
   - 自动增强：色阶 gamma=0.9（提亮中间调、不再压暗抗锯齿边缘）+ USM(0.2)，保留彩色印章/图片；
   - 灰度：同样 gamma=0.9 + USM(0.2)；
   - 黑白：中值去噪 + 自适应阈值（窗口约短边 1/30，C=12），输出纯黑白。
6. **去掉 CLAHE（v5 关键改动）**：实测 CLAHE 会把已经拉白的纸面重新压回 250 左右，并放大纸纹/噪点，整页蒙上一层“灰纱”；同时它和 gamma>1 的色阶一起，会把文字抗锯齿边缘压暗、让笔画发胖。v5 移除 CLAHE、色阶改为 gamma=0.9，纸面更白、文字更细更利落。
7. **纸面平整（v4）**：USM 之后加一次双边滤波（d=7，σcolor=20，σspace=7），只抹平纸面上 ±20 灰阶内的小起伏，文字/线条的强对比边缘保留，底色干净后文字反而更锐利。
8. **纸面收白（v3）**：对“纸面为主”的页面（80% 分位 ≥238 且 40% 分位 ≥235）再做一次高光软过渡：从纸面中位数下方约 15 灰阶开始平滑抬到 255；照片页自动跳过，避免大面积过曝。多数页面在 v5 色阶后纸面已 ≥252，此步自动跳过。

实测（同一页对齐后对比，150dpi 渲染；旧版为 12-09 18:14 导出的真实结果，v5 为拟合真机光照/噪声的合成样张复现，供横向对比）：

| 指标 | 扫描全能王（参考） | 口袋扫描 旧版 | 口袋扫描 v5 |
|---|---:|---:|---:|
| 纸面中位数 | 254 | 250 | 254 |
| ≥253 像素占比 | 75.5% | 25.1% | 78.9% |
| 220–244“灰纱”占比 | 5.6% | 17.5% | 3.3% |
| 平坦纯白区域占比 | 72.3% | 18.5% | 79.3% |
| 墨迹占比 | 3.6% | 5.7% | 5.0% |

### 分辨率与相机（v4 / v7）

扫描件清晰度主要由“纸面上有多少像素”和“边缘是否在焦内”决定。

**分辨率**：处理上限按 `largeHeap` 可用堆（`ActivityManager.largeMemoryClass`）分档：≥768MB → 4000，≥512MB → 3600，≥384MB → 3400，≥256MB → 3000，更低 → 2800。注意这是“整张照片”的长边，纸张通常只占 7~8 成，所以 A4 页面的有效分辨率约为 220–280dpi（旧版只有约 170dpi）。页面 JPEG 质量 95。

**拍照改用系统相机（v7）**：
- 用 `ActivityResultContracts.TakePicture()`（底层 `ACTION_IMAGE_CAPTURE` + `EXTRA_OUTPUT`）把拍照交给系统/厂商相机，照片写入应用缓存的 `FileProvider` URI，回来后自动进入找边/裁剪；
- 好处：对焦、HDR、多帧降噪都用厂商相机的能力，通常比自建 CameraX 预览更稳、更“高清”；同时不再需要 `CAMERA` 权限；
- 代价：拍完会回到本页，少了自建取景框的实时引导；不同厂商相机对 `EXTRA_OUTPUT` 的实现略有差异，已对“返回但文件为空/被取消”做兜底；
- 系统相机期间 App 可能被回收，临时文件路径用 `rememberSaveable` 保存，回来后仍能接上，不会重复拉起相机。

**关于左右边缘模糊**：手机广角镜头本身存在场曲和边缘像差，近距离拍摄时景深很浅，纸面稍有翘起边缘就会虚；软件无法完全消除。实用做法是纸张占画面约 2/3、四周留边，让纸边落在镜头较锐的中央区域，并把纸压平。


## 已知限制

- 自动找边不是 100%：深色桌面、低对比度、卷曲纸张可能失败，所以必须保留手动四角。
- 四角拖动只保证“四边形合法”（凸、边不自交、内角不为零），不会强行把四边形变成矩形；真正的拉正仍由透视变换完成。
- 自动摆正只修正小角度残余倾斜，且需要明显的文字/线条结构；纯照片、无文字页面通常不会触发。
- 手机广角镜头的边缘本身比中心软，近距离拍纸时纸张左右边缘可能发虚；这属于光学限制，软件只能靠“留边取景 + 提高分辨率”缓解，不能完全消除。纸面翘曲也会导致局部虚。
- 使用系统相机时，取景/对焦由厂商相机决定，App 无法控制对焦区域；拍摄界面与引导以系统相机为准。
- 本版本不做梯形畸变以外的镜头畸变校正，也不做多页自动连拍。
- 不做 OCR、不做云同步、不做 PDF 编辑（合并/拆分/批注）。
- PDF 默认加 3% 页边距（导出前可在文档页切换 无 / 3% / 5%），等比居中；满幅需要可在 `PdfExporter` 传入 `marginPercent = 0`。
- Android 9 及以下没有“保存到下载”的 MediaStore 路径，请用系统分享保存。
- 应用专属目录位于 `Android/data/com.pocketscan.app/files/Documents/PocketScan`，卸载 App 会一起删除；重要文件请先分享或保存到下载。

## 隐私

完整说明见 [PRIVACY.md](PRIVACY.md)。要点：

- **没有 `INTERNET` 权限**，代码中没有任何网络请求；也**不申请 `CAMERA` 权限**（拍照交给系统相机）。
- 不申请存储读写权限，不收集设备信息，不集成统计、广告、推送或崩溃上报 SDK。
- 相机照片只写入应用缓存目录，导出或清空时删除；导出的 PDF 保存在应用私有目录。
- 分享通过系统 `FileProvider` 只授权单个文件，不暴露整个目录。
- 扫描件可能包含身份证、合同、票据等敏感信息。App 本身不上传，但一旦你通过微信/邮件分享出去，文件就离开了本机，请自行评估接收方与传输渠道。
- 导出的 PDF **没有加密或水印**，重要文件请自行加密保管。

## 分发与合规

本项目主要通过 GitHub Releases 侧载分发，这与上架国内应用商店是两种不同的合规路径：

- **侧载（当前方式）**：下载和更新不依赖任何商店，用户会看到“未知来源/未备案/开发者未验证”等提示，需要用户自行核对哈希与签名后安装。
- **国内应用商店**：需要完成开发者实名认证、应用备案（工信部 APP 备案）、隐私政策与权限说明，通常还需要软著等材料；通过商店安装一般不会再出现上述提示。
- **自建下载页**：如果使用境内域名和服务器，需要 ICP 备案并启用 HTTPS；ICP 备案不等于 APP 备案，两者是不同要求。

无论哪种方式，都请只从官方地址下载，并核对 `SHA256SUMS.txt`。本项目不会要求用户关闭系统安全防护，也不会提供“破解版”“去限制版”。

## 安全问题反馈

发现安装包被篡改、签名不一致或存在安全问题时，请通过 [Issues](../../issues) 反馈（不要附带含个人信息的扫描件），详见 [SECURITY.md](SECURITY.md)。

## 后续可加

1. **OCR**：Android 可用 PaddleOCR（Apache-2.0，离线）或 ML Kit；iOS 用 Vision。建议预留 `OcrEngine` 接口，先做“识别当前页/整份文档 → 复制/搜索”。
2. **自动连拍**：检测画面稳定 + 文档四角完整时自动按下快门。
3. **PDF 追加/合并**：把首页列表里的多个 PDF 合并。
4. **导出图片**：按页导出 JPEG/PNG。
5. **手势排序**：目前是“添加顺序 + 旋转”，可加拖拽重排。
6. **边缘检测调优**：按场景（白板/票据/书籍）切换预处理策略；处理前先做一次降噪和自适应阈值。

## 许可证

本项目使用 [Apache License 2.0](LICENSE)。第三方组件（OpenCV、AndroidX、Kotlin）的版权声明见 [NOTICE](NOTICE)。

```
Copyright 2026 gxhgf

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
