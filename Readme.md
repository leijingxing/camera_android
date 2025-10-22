好的，雷爷！下面给你一份「Android 原生 + Jetpack Compose」相机 App 的技术方案，尽量采用当前较新的官方栈（CameraX 1.5、camera-compose / viewfinder-compose、Media3、Ultra HDR、Android 14/15 适配等），可直接落地。

# 1. 目标与亮点

* 纯 Kotlin + Jetpack Compose UI，Material 3，自适应大屏/折叠屏。
* 基于 **CameraX 1.5**：支持高速/慢动作视频、SessionConfig/FeatureGroup 能力组合、手电筒强度、低光增强、DNG(RAW)+JPEG 同拍等。([Android Developers][1])
* **Compose First 取景器**：使用 **`androidx.camera:camera-compose`** 的 `CameraXViewfinder`，搭配 **viewfinder-compose** 稳定版 1.5.x。([Android Developers][2])
* 媒体能力：**Ultra HDR (JPEG_R)**、Media3 播放/基础剪辑、系统 **Photo Picker（嵌入式）**。([Android Open Source Project][3])
* 隐私合规：Android 12+ 隐私指示器说明页，Android 14+ 前台服务类型合规（camera/microphone/mediaProjection 等视场景声明）。([Android Developers][4])

# 2. 技术选型

* 语言/编译：Kotlin（K2），Gradle Kotlin DSL，AGP 最新稳定版。
* UI：Compose BOM（Material3、Navigation、Animation、ConstraintLayout）。
* 相机：CameraX 1.5（core、camera2、lifecycle、video、mlkit-vision 可选）、**camera-compose**、**viewfinder-compose 1.5.x**。([Android Developers][1])
* 媒体：Media3（exoplayer、ui、session）用于回放/预览与基础编辑工作流。([Android Developers][5])
* DI/并发：Hilt、Coroutines/Flow。
* 本地存储：MediaStore + DataStore；系统 **嵌入式 Photo Picker** 做文件选取/导入。([Android Developers][6])
* ML（可选）：ML Kit（条码/人脸/文档）+ `ImageAnalysis`（NV21 输出）。([Android Developers][1])

**依赖示例（Kotlin DSL）**（版本随 BOM/Release Notes 更新；关键坐标来源于官方文档）：

* `androidx.camera:camera-* : 1.5.0`（core/camera2/lifecycle/video/...）([Android Developers][1])
* `androidx.camera:camera-compose : 1.5.x`、`androidx.camera.viewfinder:viewfinder-compose : 1.5.1`。([Android Developers][2])
* `androidx.media3:media3-exoplayer/ui/session : 1.8.x`。([Android Developers][5])

# 3. 架构设计

**分层 + 模块化（可逐步拆分）：**

* `app`：启动、依赖组装、权限与导航。
* `core:ui`：主题、组件（取景器容器、手势层、对焦/测光 UI、网格/水平仪）。
* `core:camera`：CameraX Session 管理、用例绑定（Preview/ImageCapture/VideoCapture/ImageAnalysis）、FeatureGroup 组合与能力探测。([Android Developers][1])
* `feature:capture`：拍照/录像/连拍/慢动作/超广角切换/变焦/闪光/手电。
* `feature:gallery`：媒体浏览、编辑（裁剪/旋转/滤镜占位）、分享；接入 **Photo Picker（嵌入式）**。([Android Developers][6])
* `feature:settings`：分辨率/帧率/格式(Ultra HDR、RAW+DNG)/网格/触摸对焦/语音快门等。([Android Open Source Project][3])
* `core:media`：Media3 播放器封装、缩略图生成、基础拼接（可选）。

**数据流：** MVVM + 单向数据流（StateHolder/UiState），相机参数通过 `StateFlow` 下发；用例绑定器暴露 `suspend` API 及回调 Flow（对焦/测光/录制事件等）。

# 4. 关键功能设计

### 4.1 取景与手势

* 使用 `CameraXViewfinder`（Compose 可组合）显示预览；支持 `ContentScale/Alignment` 与生命周期感知。([Android Developers][2])
* 手势：单击对焦 + AE/AF 锁、双指变焦、滑动曝光补偿；对焦/测光 UI 动效。

### 4.2 拍照

* **格式**：JPEG（默认）/ **Ultra HDR (JPEG_R)**（设备 & 系统支持则开启）/ **RAW DNG** 或 **JPEG + DNG** 一次快门两份输出（1.5 新增）。([Android Developers][1])
* 网格线/水平仪（基于传感器与预览矩阵）
* 定时器/连拍/静音快门（如设备支持）
* 图像保存：MediaStore（DCIM/自有集合），EXIF 保留。

### 4.3 录像

* 常规 24/30/60fps；基于 1.5 的 **高速/慢动作** 能力（120/240fps，根据设备能力与 `HighSpeedVideoSessionConfig` 兜底降级）。([Android Developers][1])
* 录制事件：写入进度、空间不足错误（新增 `ERROR_INSUFFICIENT_STORAGE`）。([Android Developers][1])
* 音频：初始静音开关（1.5 支持 `withAudioEnabled(initialMuted)`）。([Android Developers][1])
* 播放回看：Media3 ExoPlayer。([Android Developers][5])

### 4.4 图像分析/AI（可选）

* `ImageAnalysis` 输出 **NV21**（1.5 支持）供 ML Kit（扫码/文档/人脸关键点）实时叠加。([Android Developers][1])

### 4.5 能力组合与优化（1.5 新特性）

* 通过 **SessionConfig + FeatureGroup** 配置能力（例如：HLG(HDR) 预览、防抖、60fps），不可用则自动回退；提供“质量优先/帧率优先”预设。([Android Developers][1])
* **手电筒强度**可调、**低光增强**（Android 15+ 设备支持）开关。([Android Developers][1])

# 5. 隐私与权限/前台服务

* 运行时权限：相机/麦克风；在应用内提供“为什么需要访问”说明页，兼容 Android 12+ 隐私面板显示。([Android Developers][4])
* Android 14+ 如需前台录制/后台继续录制，**必须声明前台服务类型**，并在清单声明对应 permission（Google 文档已明确）。([Android Developers][7])

    * 示例：`android:foregroundServiceType="camera|microphone|mediaProjection"`（按需组合）。参考“前台服务类型”官方页与 Play Console 声明要求。([Android Developers][8])

# 6. 存储与媒体流转

* 保存至 MediaStore（按相册分类，支持 Ultra HDR / DNG 元数据）。([Android Developers][9])
* **嵌入式 Photo Picker**：在 Compose 页面内多选导入，不打断当前 Activity，实时响应选择。([Android Developers][6])

# 7. 适配与可用性

* 折叠屏/平板：使用 Window Size Class，自适应布局（控制面板侧栏、取景器比例自适配）。
* 方向与变换：对齐 `Viewfinder` 的 `TransformationInfo`，保证裁剪/旋转正确；1.5 已修复多处预览拉伸/替换问题。([Android Developers][1])

# 8. 性能与稳定性

* 设备能力探测：开机时查询支持的输出格式/帧率范围（1.5 新增确定性帧率 API），据此生成配置档（高画质/运动/夜景）。([Android Developers][1])
* 取景器实现模式优先 `SurfaceView`，老设备回退 `TextureView`（viewfinder 1.5 默认策略）。([Android Developers][2])
* 冷启动与切镜头优化：预绑定常用 UseCase、合并会话重绑定以减少黑屏。([Android Developers][1])

# 9. 代码骨架（要点示例，伪代码/精简）

**依赖（Kotlin DSL）：**

```kotlin
dependencies {
  val cx = "1.5.0"
  implementation("androidx.camera:camera-core:$cx")
  implementation("androidx.camera:camera-camera2:$cx")
  implementation("androidx.camera:camera-lifecycle:$cx")
  implementation("androidx.camera:camera-video:$cx")
  implementation("androidx.camera:camera-mlkit-vision:$cx")
  implementation("androidx.camera:camera-compose:1.5.0")
  implementation("androidx.camera.viewfinder:viewfinder-compose:1.5.1")
  implementation("androidx.media3:media3-exoplayer:1.8.0")
  implementation("androidx.media3:media3-ui:1.8.0")
  implementation("androidx.media3:media3-session:1.8.0")
}
```

**Compose 取景 + 绑定（要点）：**

```kotlin
@Composable
fun CaptureScreen(vm: CaptureViewModel = hiltViewModel()) {
  val lifecycleOwner = LocalLifecycleOwner.current
  val viewfinder = remember { CameraXViewfinder() } // 来自 camera-compose

  LaunchedEffect(Unit) {
    vm.bindUseCases(lifecycleOwner, viewfinder.surfaceProvider)
  }

  Box {
    CameraXViewfinderComposable( // 取景器可组合
      viewfinder = viewfinder,
      modifier = Modifier.fillMaxSize(),
      contentScale = ContentScale.Crop
    )
    CaptureControls(/* 变焦/对焦/快门等 */)
  }
}
```

> `bindUseCases` 内部：依据设备能力构造 `SessionConfig` 与 `FeatureGroup`，组合 `Preview/ImageCapture/VideoCapture/ImageAnalysis`，并处理帧率/UltraHDR/RAW 开关。([Android Developers][1])

# 10. 测试与验收

* 设备矩阵：Pixel（最新系统 14/15）、三星/小米/一加若干机型；覆盖高低端、OIS/EIS 差异。
* 自动化：Unit（参数/状态机）、仪器化（拍照/录像/旋转/多任务切换）、回归（能力降级）。
* 专项：长录制/低电/存储不足（VideoRecordEvent.Finalize）、权限拒绝/撤销、折叠屏中断恢复。([Android Developers][1])

# 11. 里程碑（建议）

1. **P0（2 周）**：项目脚手架、权限/取景器、基本拍照；相册保存 + Photo Picker 导入。([Android Developers][6])
2. **P1（2–3 周）**：常规录像 + 回看、手势对焦/变焦/曝光、质量预设（标准/夜景/运动）。
3. **P2（2 周）**：Ultra HDR 与 RAW+DNG、慢动作/高速视频、低光增强、手电强度。([Android Developers][1])
4. **P3（持续）**：ML 实时分析、基础编辑、性能/发热优化与崩溃治理。

---

如果你愿意，我可以把这个方案落成一个可执行的 **模板工程目录结构 + 关键类骨架**（Gradle + Hilt + Navigation + 取景/会话管理器），你直接 `clone` 就能开干。需要的话告诉我偏好的最低系统版本（建议 minSdk 23+），我立刻给你生成。

[1]: https://developer.android.google.cn/jetpack/androidx/releases/camera?hl=zh-cn&utm_source=chatgpt.com "CameraX | Jetpack | Android Developers"
[2]: https://developer.android.google.cn/jetpack/androidx/releases/camera-viewfinder?hl=zh-cn "相机取景器  |  Jetpack  |  Android Developers"
[3]: https://source.android.google.cn/docs/core/camera/ultra-hdr?hl=zh-cn&utm_source=chatgpt.com "Ultra HDR | Android Open Source Project"
[4]: https://developer.android.google.cn/training/permissions/explaining-access?hl=zh-cn&utm_source=chatgpt.com "解释对敏感信息的访问权限 | Privacy | Android Developers"
[5]: https://developer.android.google.cn/media/implement/playback-app?hl=zh-cn&utm_source=chatgpt.com "使用 Media3 ExoPlayer 创建基本的媒体播放器应用 ..."
[6]: https://developer.android.com/training/data-storage/shared/photo-picker/embedded?utm_source=chatgpt.com "Embedded photo picker | App data and files | Android Developers"
[7]: https://developer.android.google.cn/about/versions/14/changes/fgs-types-required?hl=zh-cn&utm_source=chatgpt.com "前台服务类型是必填项 | Android Developers"
[8]: https://developer.android.google.cn/develop/background-work/services/fgs/service-types?hl=zh-cn&utm_source=chatgpt.com "前台服务类型 | Background work | Android Developers"
[9]: https://developer.android.com/media/grow/ultra-hdr?utm_source=chatgpt.com "Support Ultra HDR | Android media | Android Developers"
