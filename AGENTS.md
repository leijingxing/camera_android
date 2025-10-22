# Repository Guidelines

## 元信息
- 注释,提示全部使用中文,编码使用 UTF-8
- 关键操作需在任务 `operations-log.md` 留痕,记录执行过程
- 请求确认时使用格式："请确认：[描述情况] → [选项A/B] → 建议：[我的观察]" 便于开发者决策

## 项目结构与模块组织
- `app/` 是 Android 应用主模块，入口位于 `app/src/main/java/com/lei/camera_android/MainActivity.kt`，Compose 主题与配色在 `ui/theme` 目录。
- 资源文件集中在 `app/src/main/res`（矢量图、颜色、字符串）；新增设备密度资源时沿用现有 `mipmap-*` 目录。
- 本地 JVM 单测骨架在 `app/src/test`，设备或模拟器相关脚本位于 `app/src/androidTest`。
- 通用 Gradle 配置保存在根目录 `build.gradle.kts`，依赖版本通过 `gradle/libs.versions.toml` 统一管理。

## 构建、测试与开发命令
- `./gradlew assembleDebug`（Windows 使用 `.\gradlew.bat assembleDebug`）：编译 Debug APK 并校验脚本。
- `./gradlew test`：执行 `app/src/test` 下的 JVM 单元测试。
- `./gradlew connectedDebugAndroidTest`：在已连接的设备或模拟器上运行仪器测试。
- `./gradlew lint`：触发 Android Lint 与 Compose 规则，提交 PR 前务必通过。

## 代码风格与命名约定
- Kotlin 遵循官方规范：四空格缩进、多行调用保留尾逗号，函数与变量使用 `camelCase`。
- Compose `@Composable` 函数采用 `PascalCase` 命名，`Modifier` 链式调用按行对齐以提高可读性。
- 推荐使用不可变状态（`val`）与 `remember`/`StateFlow` 管理 UI 状态，相关模式可参考 `Readme.md`。
- XML 资源使用小写下划线命名（如 `ic_camera_shutter`），文本统一集中到 `strings.xml` 维护本地化。

## 测试指南
- 使用 JUnit4 在 `app/src/test` 编写 JVM 测试，文件命名 `<Feature>Test.kt`，聚焦业务逻辑与 ViewModel 行为。
- 仪器或 UI 自动化测试放在 `app/src/androidTest`，可选 Espresso 或 `createAndroidComposeRule`，命名 `<Feature>AndroidTest.kt`。
- 新增相机流程时覆盖权限、方向等回归场景，并在测试注释记录硬件前提。
- 保持 Compose Preview 可编译；若需交互验证，补充对应的 UI 测试。

## 提交与 Pull Request 准则
- 提交信息使用祈使语并带作用域，例如 `feat(app): 接入 CameraX preview` 或 `fix(ui): 防空 capture session`。
- 单次提交聚焦一个主题，不相关的重构以 TODO 标记留待后续处理。
- PR 需包含简明描述、验证证据（`test`、`connectedDebugAndroidTest`、`lint`）、关联 issue 以及 UI 变化截图。
- 发起评审前确认 `local.properties` 指向最新 Android SDK（compileSdk 36），并附上验证所需的特性开关说明。
