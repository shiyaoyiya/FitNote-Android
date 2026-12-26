# FitNote × mochi-compose 组件 / 样式 / 动效全量对照与移植评估报告



* 日期：2026-12-26

* FitNote 基线：`D:\FitNote` 工作区（versionCode 103 / 1.2.3，Kotlin 2.4.21，Compose BOM 2026.02.01，AGP 9.5.0，compileSdk 37.2 /minSdk 33 /targetSdk 37，Kyant Backdrop 2.0.2，Kyant Shapes 1.2.1，Navigation Compose 2.9.6）

* mochi-compose 基线：`feice11/mochi-compose` 主分支提交 `c6a7cf0`（2026-12-25，CHANGELOG 最新版本 0.7.1（2026-12-24），仓库 `VERSION_NAME=0.7.2-SNAPSHOT`，Apache-2.0），核对了 `mochi-compose` 核心模块 commonMain 343 个 /androidMain 55 个 Kotlin 源文件与 `docs/zh_CN` 全部 85 篇文档

* 配套文档：`docs/specs/2026-12-26-motion-durations-inventory.md`（FitNote 现有动效时长总览，本报告的 FitNote 动效数值与其一致）

> 说明：文中「spring (ζ, k)」= Compose 
>
> `spring(dampingRatio = ζ, stiffness = k)`
>
> ；「response」= mochi 的弹簧周期（秒），换算 
>
> `k = (2π / response)²`
>
> 。所有读过的 FitNote 与 mochi 文件路径都写在对应条目里，方便你直接跳转核对。



***

## 0. 结论速览（先看这 12 条）



1. **不建议整体替换**：mochi 的 `MochiTheme + MochiNavHost + MochiTabScaffold + MochiSheet` 是 "另一套完整应用骨架"，FitNote 现在是 `NavHost(24 个 route) + 自绘 TopTabPagesHost 保活 + 日历→训练页共享元素转场 + Kyant Backdrop 玻璃 + IME 降级`，整套换 = 重写 5 个核心文件、丢掉已调好的掉帧优化。**收益 < 风险**。

2. **最值得移植的是「效果层」，不是「组件外观层」**。mochi 把按压、回弹、越界、模糊、发光、融球、数字滚动、主题揭开等做成了独立 `ui.feice.mochi.effect.*` 工具，可以直接拿来补 FitNote 的空白。

3. **最明显的空白 #1：普通控件没有按压反馈**。FitNote 只有玻璃按钮有 `InteractiveHighlight`，`Button / Card / 列表行 / 普通图标按钮` 仍是 Material ripple。→ 移植 `Modifier.mochiPressGlow`**&#x20;+&#x20;**`Modifier.mochiPressDeform`（高光 + 缩到 0.96 + 跟手 3dp + 拉伸），收益最大、改动最小。

4. **空白 #2：越界回弹物理**。FitNote 现在是 `DampedSpringSpec(0.5s, bounce 0.16)` + 硬上限 32dp；mochi 是**指数饱和阻力（rubberBand 0.65）+ 临界阻尼回弹（k=150, ζ=1）+ UIScrollView 式惯性（每毫秒保留 99.8%）+ 反手 1:1 收回 + 内嵌滚动隔离**。→ 换用 `MochiOverscrollEffect`**&#x20;+&#x20;**`MochiScrollDefaults.flingBehavior()`（约 240+431 行，纯 Compose，无额外依赖）。

5. **空白 #3：数字滚动**。FitNote 的重量 / 次数 / 休息倒计时 / 统计数字都是 `Text` 直接变。→ 移植 `MochiCounterText`**&#x20;/&#x20;**`MochiDigitWheel`**&#x20;/&#x20;**`MochiStat`，训练和统计页观感提升最直观。

6. **空白 #4：内容切换的模糊过渡**。mochi 有整套 `MochiBlurCrossfade / MochiBlurText / MochiBlurVisibility / MochiBlurPortal`（5 个预设）。→ 先替换 MePanel 主题行「淡入 + scale 0.55」等零散 `AnimatedContent`，再把底部 Tab 选中图标换成 `MochiMorphIcon` 或 `MochiSymbolEffect`。

7. **空白 #5：提示体系**。FitNote 只有 `TransientMessagePill`（2400ms 自动消失）。→ 移植 `MochiToast`**（队列 + 撤销 + 按住暂停 + 2200/2800/5000ms）**，替代各处 `Snackbar` 和零散 `Toast`。

8. **空白 #6：步进器 / 长按确认 / 加载按钮**。→ `MochiStepper`**（组数、重量 ±）、**`MochiButtonGroup`**（成对 -/+ 融球联动）、**`MochiHoldButton`**（清空数据、删除云端备份等不可逆操作 1200ms 长按）、**`MochiLoadingButton`**（登录 / 上传 / 恢复备份时保持按钮宽度）**。

9. **你点名的三样（底栏、滑杆、按钮、开关、分段、芯片）FitNote 自己的玻璃版都更贴合本项目，保留自研**；但从 mochi 搬运**行为细节**：

* 滑杆：`steps` 刻度吸附、`origin` 中点填充、`detents` 磁性吸附、拖出两端 `MaxStretch 10dp` 橡皮筋、`gel 0.6` 果冻拉伸、`MochiStepSlider` 三同心层离散滑条；

* 分段：单胶囊拖尾（trail）、字重连续交叉过渡、按下 `PressDown(0.22/0.62) → PressRelease(0.38/0.62)`；

* 开关：`MochiFollowSpring(0.36, 0.68)` 值弹簧 + 果冻拉伸 / 压扁回弹 + 越中线触觉；

* 按钮：mochi 按下是**略微放大 + 发光**，FitNote 是**1 + 4dp / 高 放大 + tanh 跟手**；可保留 FitNote 的跟手，只把松手回弹从 16% 过冲收到 mochi 的 8.4% 过冲（`PressRelease`）。

1. **动效 Token 必须统一**。FitNote 现有 **6 套按压弹簧 + 5 套位移 / 浮起弹簧**（见运动清单第 9 节），mochi 只有 8 档 `MochiMotionTokens`（Page / Present / Pop / Control / Settle / QuickSettle / Bounce / PressDown+PressRelease）。建议直接把 FitNote 的 `Motion.kt` 重标定为 mochi 的 8 档 + 保留 FitNote 独有的「墙钟页面 tween」「容器变换 500/450ms」「共享元素 1/300」。

2. **形状可以小升级**：mochi 所有圆角都是 G2 连续圆角（`MochiRoundedRectangle` / `MochiCapsule`，档位 4/8/12/16/20/28/32/48/full）。FitNote 已用 Kyant `Capsule()`，只要把 `RoundedCornerShape(24/30/44/18/16dp)` 换成 G2 连续圆角，观感立刻更接近 iOS 26。

3. **集成路径建议分三阶段**：Phase 1 不引依赖，搬效果层小文件 / 参数（1–2 天）；Phase 2 引入 `io.github.feice11:mochi-compose:0.7.1`，只用 `effect.*` 与少数独立组件（需先验证与 Backdrop 2.0.2 的版本共存）；Phase 3 清理残留 `AlertDialog/Dialog`、统一弹窗到 `GlassDialog` 并吸收 mochi 的关闭原因 / 长按确认能力。



***

## 1. 两边定位与架构差异



| 维度   | FitNote（现状）                                                                                                                                                                                                                                                                                                                             | mochi-compose 0.7.1                                                                                                                                                                                                                                                                                | 对移植的影响                                                                                       |
| ---- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------- |
| 形态   | 单 app 模块（`app`），Jetpack Compose 纯 Android                                                                                                                                                                                                                                                                                               | KMP 库（Android + Desktop Alpha）：`mochi-compose` 核心 + `mochi-icons` / `mochi-ios` / `mochi-nothing` / `mochi-material3` / `mochi-navigation3` / `mochi-nav-typed` / `mochi-markdown`                                                                                                                 | mochi 是 "自成体系" 的组件库；核心模块不依赖 material3                                                        |
| 构建基线 | Kotlin 2.4.21，BOM 2026.02.01，AGP 9.5.0，Java 11                                                                                                                                                                                                                                                                                          | Kotlin 2.3.21，CMP 1.12.2，Compose BOM 2026.02.00，AGP 9.0.1，Java 17，explicit API strict                                                                                                                                                                                                              | 库用 2.3 编译、app 用 2.4 消费没问题；`compileSdk 36` 低于 FitNote 的 37.2，无冲突                              |
| SDK  | minSdk 33 / target 37 / compile 37.2                                                                                                                                                                                                                                                                                                    | minSdk 23 / compile 36 / target 35                                                                                                                                                                                                                                                                 | FitNote minSdk 33 意味着 mochi 的 API 23–32 兼容分支（GLSL 玻璃、四圈阴影、旧触感）全是死代码，可被 R8 裁掉                 |
| 主题   | `FitNoteTheme`：Material3 `lightColorScheme/darkColorScheme`（品牌蓝 #0A84FF / 深色 #5AB2FF，浅底 #F4F7FB / 深底 #090C12，浅 / 深表面，蓝青环境色），`FitNoteTypography` 只定义了 4 个样式（36 Bold / 22 SemiBold / 16 / 12）                                                                                                                                             | `MochiTheme`：自有 `MochiColorScheme`（M3 语义角色 + 壁纸动态取色 / 种子色板）、`MochiTextStyles`、`MochiShapes`、`MochiShadows`、`MochiMotionScheme`、`MochiMaterials`（默认全纯色，`mochiGlassMaterials()` 才整套开玻璃）                                                                                                              | 两套主题类不互通：用 mochi 组件时要么包一层 `MochiTheme(colorScheme = 映射)`，要么把用到的组件设成 `MochiMaterials()` 纯色默认态 |
| 玻璃实现 | `com.kyant.backdrop` 2.0.2：`drawBackdrop(backdrop, shape, effects={ vibrancy(); blur(x); lens(h, a, depthEffect/chromaticAberration) }, highlight, shadow, innerShadow, exportedBackdrop, onDrawSurface)`；页面层由 `LocalGlassBackdrop` / `LocalSurfaceBackdrop` 录制；`fitStaticGlassSurface()` 做静态磨砂降级；IME 弹出时降级；系统减透明度时 `useOpaqueFallback` | 自有玻璃引擎（`ui.feice.mochi.effect.glass.*`，约 6000 行）：AGSL/GLSL 折射 + 邻近玻璃**融合（bloom/fusion）** + 亮度自适应（`adaptive`）+ 毛玻璃 / 标准 / 厚实三档 + `MochiGraphics` 档位（High/Mid/Extra/blurScale）+ 自录 backdrop（`MochiBackdrop` / `mochiBackdropSource`）；Android 复用 `kyant backdrop 1.0.6`（common 为 `backdropCmp 2.0.1`） | 玻璃不要换。FitNote 的 IME 降级、静态磨砂、`BottomBarGlass` 子组合跳过重组都是踩过坑的优化；mochi 玻璃反而更重（自适应亮度要逐帧取色）        |
| 动效模型 | `Motion.kt`：tween 120/220/320/1000 + 弹簧 `springBouncy(0.5,300)`、`springSnappy(1,1000)`、`springSharedElement(1,300)` + 一批硬编码常量 + 逐帧 `withFrameNanos` 手写页面轻推；`LocalMotionEnabled` 全局开关                                                                                                                                                    | `MochiMotionTokens` 8 档统一弹簧（response+damping 写法，阈值 0.0005）+ `ProvideMochiTransition` / `MochiTransition` 组合树同步 + `MochiMotionScheme`（fast/default/slow spatial+effects）+ `MochiMotions` 11 种菜单预设 + `MochiSprings` 4 预设 + `MochiReduceMotion` / `mochiReduceMotion()`                               | mochi 的 "同一变化共用一个 spec、位置用弹簧、透明度用 Fade/FadeOut" 是方法论的升级，可直接改写 FitNote 的 `Motion.kt`          |
| 导航   | Navigation Compose 2.9.6 `NavHost`（24 个 composable）；顶页 5 个（日历 / 模板 / 动作 / 统计 / 备份）由 `TopTabPagesHost` 常驻保活 + 自绘整排轻推（320ms）+ 底栏药丸由页进度驱动；沉浸页自绘滑入 / 滑出（280/240ms）+ NavHost 占位；共享元素：日历格 / 今日胶囊 → 训练页（标题弹簧 + 容器 500/450ms + 内容 50ms 错峰）；主题圆形揭开 1000ms                                                                                        | `MochiNavHost`（自有 `MochiNavigator`、typed routes 可选、`MochiNavDisplay` + Navigation3 可选）：`MochiPageTransition` 预设、来源容器变形 + 共享元素、**预测性返回**（API 34+ 进度）、全屏右滑返回、共享顶栏（融球分裂、玻璃槽位）、中途打断、多页面板 / 标签栏                                                                                                         | 不换导航；但 `MochiPageTransition` 的 "可中途折返" 和预测性返回值得对照 FitNote 的 `TopTabSlide`（已有折返）              |
| 动效降级 | `LocalMotionEnabled`（系统 animator scale = 0 → 落终态）；页面 tween 除以 animator scale 保墙钟时长                                                                                                                                                                                                                                                      | `mochiReduceMotion()`（系统减弱动态 + animator scale=0 + `LocalMochiReduceMotion`）；各组件文档都写了减弱动态行为（直接落位、跳过形变、图表改淡入）                                                                                                                                                                                        | 语义一致，可共用一套判断                                                                                 |
| 代码规模 | `ui/components` 14 个文件约 7000 行 + theme 3 个文件 350 行                                                                                                                                                                                                                                                                                      | 核心 `commonMain` 343 个文件、`androidMain` 55 个文件（含 GLSL 桥、窗口、WebView）                                                                                                                                                                                                                                  | 直接引依赖比拷源码现实                                                                                  |



***

## 2. 设计语言对照（样式总览）

### 2.1 颜色



| 角色   | FitNote（`ui/theme/Color.kt` + `Theme.kt`）                                        | mochi（`MochiColorScheme` / `MochiDefaults`）                                                                                           |
| ---- | -------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------- |
| 主色   | 浅 `#0A84FF`，深 `#5AB2FF`                                                          | `MochiTheme.colorScheme.primary`（可由壁纸 / 种子生成；iOS 外观下是系统蓝 / 绿）                                                                         |
| 页面底色 | 浅 `#F4F7FB`，深 `#090C12`（另叠蓝 / 青环境渐变作玻璃采样源）                                       | `surfaceContainer` / `background`（分组列表浅灰 + 白卡）                                                                                        |
| 卡片色  | 浅白 `#FFFFFF`、深 `#161C27`；`Panel` 玻璃卡：深 `White 11.5%→5%`，浅 `White 74%→46%`        | `groupedContainer()`：浅 `surfaceContainerLowest`，深 `surfaceContainer`；玻璃面板内半透明 0.45/0.55                                               |
| 次级文字 | 浅 `#5F6B7A`，深 `#A7B2C3`                                                          | `onSurfaceVariant`                                                                                                                    |
| 控件填充 | 玻璃 `Transparent` 或 `Surface`（浅 `White 30%` / 深 `#121212 42%`）                    | `MochiDefaults.fill()`：`onSurface` 浅 12% / 深 24%；开关轨道 `#787878 20%` → mochi 用 `controlTrack()`                                        |
| 禁用   | 控件 `alpha 0.45f`                                                                 | `MochiDefaults.DisabledAlpha = 0.4f`                                                                                                  |
| 遮罩   | 弹窗 / 面板 `Black 45%`（深）/ `28%`（浅）                                                 | `MochiDefaults.scrim()`：深 50% / 浅 30%                                                                                                 |
| 玻璃染色 | 底栏 / 分段容器 `#FAFAFA 40%` / `#121212 40%`；底栏弹窗表面 `#161616 56-58%` / `White 50-52%` | `MochiGlass.tint`（`MochiGlassDefaults.TintedBlue = 0xFF0A84FF`，与 FitNote 主色相同）                                                        |
| 阴影   | `Panel` 10dp 黑 10%/38%；按钮 `Shadow(12dp, y=3dp)`；弹窗 `24dp, y=6dp` 黑 18%/42%       | `MochiShadows` 7 档双层影（contact /contactPressed/low /raised/lifted /floating/rest），`Raised = elevation(0.35)`，`Floating = elevation(1)` |

**结论**：色板不需要换。FitNote 主色 `#0A84FF` 恰好等于 mochi 的 `TintedBlue` 与 iOS 系统蓝，直接把 `MochiColorScheme` 的角色映射到 FitNote 现有 `MaterialTheme.colorScheme` 即可（如果要引 mochi 组件）。

### 2.2 圆角与形状



| 项    | FitNote                                                                                                      | mochi                                                                                                                                                                                        |
| ---- | ------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 技术   | `RoundedCornerShape`（普通圆弧）+ `com.kyant.shapes.Capsule`                                                       | **G2 连续圆角**（`MochiRoundedRectangle` / `MochiCapsule`，源自 Kyant0/Capsule），`MochiSuperellipse`，`MochiPolygon` + 40 个 `MochiExpressiveShapes`，`MochiShapeMorph`（形状间弹簧变形），`MochiConcentric`（同心圆角） |
| 档位   | 面板 / 卡片 24dp，GlassPanel 24dp，底栏 / 提示胶囊 full，玻璃弹窗 30dp，底部面板 44dp，搜索 / 下拉胶囊 full，输入框 16dp，下拉菜单 18dp，动作卡圆角 14dp | 4 / 8 / 12 / 16 / 20 / 28 / 32 / 48 / full                                                                                                                                                   |
| 可移植性 | —                                                                                                            | ★★★ 把 FitNote 的硬编码圆角改为 `MochiRoundedRectangle(dp)`（或继续用 kyant shapes 1.2.1 里同源的连续圆角），只改 Shape 不改布局                                                                                           |

### 2.3 字体



| 项    | FitNote（`Type.kt`）                                                                                                               | mochi（`MochiTheme.textStyles`）                                                           |
| ---- | -------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| 定义   | 只有 4 个：displaySmall 36/42 Bold (-0.8 letterSpacing)、titleLarge 22/28 SemiBold、bodyLarge 16/24、labelMedium 12/16 Medium；其余走 M3 默认 | 完整字阶（`MochiTextStyles`，含光学对齐 / 基线微调），文档里引用了 `displaySmall`、`footnote`、`10.sp Semibold` 等 |
| 可移植性 | —                                                                                                                                | ★★ 不建议整套替换（会牵动全 App 排版回归）；只借鉴 "标题紧字距、标签字阶"                                               |

### 2.4 玻璃材质档位



| FitNote 玻璃配方（来源文件）                                      | 参数                                                                   | 可映射到 mochi 档位                                                                |
| ------------------------------------------------------- | -------------------------------------------------------------------- | ---------------------------------------------------------------------------- |
| 按钮 / 图标按钮 `LiquidGlass.kt:198`                          | vibrancy + blur 2dp + lens (12dp, 24dp)，胶囊 / 圆                       | `MochiGlassStyle.Regular`                                                    |
| 筛选芯片 `LiquidGlass.kt:459`                               | vibrancy + blur 4dp + lens (12→16dp, 20→34dp 随选中) + Hue 混合叠色         | Regular + tint                                                               |
| 底栏 / 分段轨道 `LiquidBottomBar.kt`、`LiquidSegmentedTabs.kt` | vibrancy + blur 8dp + lens (24dp, 24dp)，容器 `#FAFAFA 40%`             | Regular（更接近 iOS 26 玻璃栏）                                                      |
| 底部面板 `LiquidGlass.kt:1133`                              | vibrancy + blur 4dp + lens (24dp, 48dp, depthEffect) + rim + 内亮 10dp | `Thick`                                                                      |
| 玻璃弹窗 `LiquidGlass.kt:1329`                              | vibrancy + blur 5dp + lens (24dp, 44dp, depthEffect) + 内亮 10dp       | `Thick`（`alertGlass`）                                                        |
| 搜索框 / 下拉触发 `GlassControls.kt` / `GlassDropdown.kt`      | blur 4dp + lens(16dp, 26dp) / lens(12dp, 20dp)                       | Regular（`controlGlass`）                                                      |
| 顶部渐变模糊 `ProgressiveBlurFade/ProgressiveTopBlur`         | AGSL 蒙版 4dp 模糊 + 三层叠加 + tint                                         | mochi `MochiScrollEdge`（GradientBlur: blur 8dp、fill 0.86/0.82、softness 28dp） |
| 静态磨砂降级 `fitStaticGlassSurface`                          | 渐变底 + 亮边 + 柔和阴影，不采样                                                  | mochi `fallbackColor`（纯色，无渐变）；**FitNote 的降级更接近玻璃观感，应保留**                     |



***

## 3. FitNote 现有组件・样式・动效全量清单

> 文件根：
>
> `app/src/main/java/com/fitnote/app/ui/`
>
> 。动效数值与 
>
> `docs/specs/2026-12-26-motion-durations-inventory.md`
>
>  一致，这里按组件补齐「样式规格」。

### 3.1 玻璃控件（`components/LiquidGlass.kt`、`LiquidGlassMotion.kt`）



| 组件                                                       | 样式规格                                                                                                                                                                                       | 动效                                                                                                                                                                                                               | 备注                              |
| -------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------- |
| `LiquidGlassButton` L170                                 | 胶囊；玻璃 vibrancy+blur 2dp+lens 12/24；`tint==null` 透明皮肤，`tint!=null` Surface 皮肤（浅 White 30% / 深 `#121212` 42%），文字 tint 色加粗；标准高 48dp / 横向 16dp/15sp，compact 13sp/12dp×6dp                      | `InteractiveHighlight`：按压进度 `spring(0.5,300,0.001)`；位置跟随 `spring(0.5,300)`；缩放 `1 → 1 + 4dp/高`；位移 `tanh(0.05·offset/max)` 跟手；松手同弹簧回落                                                                              | 主行程约 200ms，到 0.1% 约 800ms       |
| `LiquidGlassIconButton` L298                             | 圆形，默认 52dp，图标 44% 尺寸；同皮肤规则                                                                                                                                                                 | 同上（仅缩放）                                                                                                                                                                                                          | —                               |
| `DialogCloseIcon` L404                                   | 40dp 圆形玻璃 ×，`contentDescription="关闭"`                                                                                                                                                      | 同上                                                                                                                                                                                                               | 全 App 弹窗统一右上角关闭（项目约定）           |
| `LiquidGlassFilterChip` L428                             | 胶囊，14dp×8dp 内距，13sp；未选 Glass 透明 + 浅 `#FAFAFA 52%`/ 深 `#121212 42%`；选中 accent（浅 `#0088FF` / 深 `#0091FF` 或传 tint）Hue 混合 + 78% 叠色、白粗体、lens 加大                                                 | 选中 `spring(0.62,420,0.001)`（响应 0.307s，过冲 8.4%）；缩放 `spring(0.5,550,0.001)`（0.268s，16.3%）：按下 0.93 / 选中 1.04                                                                                                        | 6 套按压弹簧之一                       |
| `LiquidGlassToggle` L549                                 | 轨道 64×28dp 胶囊，灰→主色插值（深 `#787880 36%` / 浅 `#787878 20%`）；旋钮 40×24dp，静止白色药丸 + 2dp 阴影；按下变 1.5× 透明玻璃透镜（blur 8dp→0、lens 5/10 + 色散、Ambient 高光、内阴影 4dp）                                           | `DampedDragAnimation`：值 `spring(1,1000,0.001)`；按压同；缩放 X `spring(0.6,250,0.001)`（0.397s，9.5%）、Y `spring(0.7,250,0.001)`（0.397s，4.6%）；速度挤压 `spring(0.5,300)`；松手前等值到 2.5% 量程；**静止态不挂 backdrop**（`glassActive` 派生状态） | 性能优化：一屏十几个开关时不常驻离屏 RenderNode   |
| `LiquidGlassSlider` L834                                 | 轨道高 6dp 灰胶囊 + 主色填充；旋钮 40×24dp，静止白色，按下 1.5× 玻璃透镜（blur 8→0、lens 10/14 + 色散）；点击轨道跳转                                                                                                           | 同 `DampedDragAnimation`；点击走 `animateToValue`（值 + 按压并行）；`visibilityThreshold = 0.01f`                                                                                                                             | 连续值、无档位 / 吸附 / 中点               |
| `GlassSheetHost` L1067                                   | 底部面板：圆角 44dp，vibrancy+blur 4dp+lens (24,48,depthEffect)，阴影 24dp/y6，内亮 10dp；表面深 `#161616 56%` / 浅 `White 50%`；外距 horizontal 8dp vertical 6dp；IME 展开 → 静态磨砂                                  | 进 `springSnappy`(≈210ms)；退 `tween(120)`；整块按自身高度 `translationY=(1-p)*h` 上滑 / 下滑；遮罩同进度；`BackHandler` 关闭                                                                                                            | 无拖拽把手 / 多档位 / 预测性返回             |
| `GlassDialogHost` L1258 / `GlassDialog` L1238            | 居中药丸卡：圆角 30dp，vibrancy+blur 5dp+lens (24,44,depthEffect)，阴影 24dp/y6，表面深 `#161616 58%` / 浅 `White 52%`；宽 `fillMaxWidth().widthIn(max=560dp)`，高 `maxHeight - reduction`（最小 120dp），外距 16/24dp | 进 `springSnappy`；退 `tween(120)`；卡片 `translationY=(1-p)*12dp` 上浮 + alpha；不缩放（防阴影抖）；遮罩黑 45%/28%                                                                                                                    | 声明式调用，由根 Host 渲染在页面层之上          |
| `ProgressiveBlurFade` L1381 / `ProgressiveTopBlur` L1444 | AGSL `RuntimeShader` 蒙版，4dp 模糊，细化为从顶 / 底 0.9 高度渐清；三层叠加做顶部栏渐变                                                                                                                               | 静态（随滚动内容实时）                                                                                                                                                                                                      | 需 API 33+（FitNote minSdk 33 正好） |

### 3.2 导航与顶栏（`components/LiquidBottomBar.kt`、`LiquidSegmentedTabs.kt`、`TopChrome.kt`、`FitNoteRoot.kt`）



| 组件                                       | 样式规格                                                                                                                                                                                                 | 动效                                                                                                                                                                                                                                                        | 备注                                                   |
| ---------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------- |
| `LiquidBottomBar` L96                    | 胶囊玻璃底板 vibrancy+blur 8dp+lens (24,24)，容器 `#FAFAFA 40%`/`#121212 40%`；5 个 tab：28dp 图标 + 12sp 文案；选中药丸折射出主色图标 / 文字（`pillBackdrop = combined(pageBackdrop, tabsBackdrop)` + `ColorFilter.tint(primary)`） | `DampedDragAnimation`：值 `spring(1,1000,0.001)`；按压缩放 78/56≈1.393×；整条缩放 `1+16dp/宽`；横向拖动切 tab 整条反向偏移 `spring(1,300,0.5)` 限 4dp；`waitForPillArrival` 超时 500ms；**外部进度驱动**（`pillPositionOverride`）时药丸由顶页轻推 320ms 逐帧驱动并做 handover 连续重映射；`BottomBarGlass` 子组合跳过重组 | 复杂且高度调优，**不要换**                                      |
| `GlassSegmentedTabs` L91                 | 高 44dp 胶囊轨道（同底栏玻璃），药丸折射选中项主色文字；无玻璃 → 实体胶囊 + 主色药丸                                                                                                                                                     | `DampedDragAnimation`；按压缩放 1.12×（随轨道高度自适应）；文字缩放 1→1.2；降级版药丸 `spring(0.72,360,0.001)`（0.331s，3.8%）                                                                                                                                                         | 统计页 / 模板页筛选                                          |
| `LiquidGlassGlyphButton`（TopChrome L112） | 42dp 圆，单字，`fitLiquidGlassSurface` blur 4dp/lens 14/22 / 色散，阴影 10dp/y2                                                                                                                                | `fitLiquidGlassSurface` 内部高光                                                                                                                                                                                                                              | 「今」回到今天                                              |
| `TopChrome` / `TopChromeFade`            | 顶栏高度含状态栏并 `rememberSaveable`；背后 `ProgressiveBlurFade(fromTop, tint=background, 0.7-0.8)` + 28dp 余量                                                                                                   | 静态                                                                                                                                                                                                                                                        | 顶部页标题 / 搜索 / 筛选行浮层                                   |
| 顶部五页切换（`FitNoteRoot` `TopTabSlide`）      | 整排轻推：新页从反侧滑入并淡入，旧页同向移出；内容 alpha `smoothstep(p)`，旧页 `1-0.55·smoothstep(p)`；滑页 ≥ 0.97 才触发新页错峰重播；底栏药丸同帧跟进度                                                                                              | 320ms 墙钟，`EmphasizedDecelerate(0.05,0.7,0.1,1)`，逐帧 `withFrameNanos`；可折返（折返时长为剩余距离比例）；起步前等 2 帧，反悔观察 90ms；`PageTabHold = max(720, 320×3+320)/scale` 夹 1440–2880ms                                                                                           | 自研，含保活、预组合（550/260/240ms 分帧）                         |
| 沉浸页进出                                    | 新页整宽 `translationX 100%→0`，旧页静止垫底；返回当前页 `slideOutHorizontally` 向右                                                                                                                                    | 进 280ms `EmphasizedDecelerate`；退 240ms `EmphasizedAccelerate`；NavHost 占位 `PagePushHold=1200ms`；进入后 1280ms 内接管系统返回                                                                                                                                         | tween 时长按 animator scale 反算保墙钟                       |
| 底栏随沉浸页隐藏                                 | alpha + 垂直位移 `it/6`                                                                                                                                                                                  | 进 `fadeIn(180)+slideInVertically(180)`；退 `fadeOut(120)+slideOutVertically(120)`；返回额外 `delay(264ms)`；共享转场时在容器 75%→100% 区间线性淡出                                                                                                                              | —                                                    |
| 主题切换（`theme/ThemeReveal.kt`）             | 圆形扩散，软边宽 = 最大半径 18%，状态栏 / 导航栏图标在圆前沿切换                                                                                                                                                                | 1000ms `CubicBezierEasing(0.25,0,0.15,1)`；减少动效 / 截屏失败 → 瞬切                                                                                                                                                                                                | 入口 `LocalThemeModeSwitcher` + `Modifier.onTapOrigin` |

### 3.3 表面、输入、下拉（`components/GlassControls.kt`、`GlassDropdown.kt`、`Common.kt`、`ShareOverlays.kt`、`PrivateShareSheet.kt`）



| 组件                                                                                              | 样式规格                                                                                                                                           | 动效                                                                   |
| ----------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------- |
| `Panel`（Common.kt）                                                                              | 轻量玻璃卡：圆角 24dp，渐变填充（深 White 11.5→5%，浅 White 74→46%）+ 1dp 亮边渐变 + 10dp 柔影，18dp 内距；不采样背景                                                           | 无                                                                    |
| `GlassPanel`（GlassControls L433）                                                                | 同 Panel 配方可点（ripple 裁切），默认 24dp/18dp，支持 `solidSurface` 实底                                                                                      | 无                                                                    |
| `fitLiquidGlassSurface` L138                                                                    | 页内玻璃面统一入口（blur 4dp、lens 16/22、亮边、柔影、内亮；无 backdrop / 减透明度 → `fallbackColor`）                                                                    | 无（静态）                                                                |
| `fitStaticGlassSurface` L80                                                                     | 键盘弹出降级：渐变底 + 1dp 亮边 + 阴影，保留玻璃观感                                                                                                                | 无                                                                    |
| `GlassSearchField` L265                                                                         | 胶囊，高 44dp，blur 4dp/lens 16/26/depthEffect，阴影 10dp/y2，前导图标 18dp，清除按钮 28dp 热区                                                                    | 无过渡（清除按钮瞬现）                                                          |
| `GlassInputField` L358                                                                          | 16dp 圆角，单行 min 50dp / 多行 min 96dp，label 小字 + BasicTextField，错误态 errorContainer 45%                                                             | 无 focus 过渡 / 校验抖动                                                    |
| `GlassDropdown` L63                                                                             | 触发胶囊高 34dp，blur 4dp/lens 12/20；展开染主色 22%；菜单为 `GlassPanel(18dp 圆角, solidSurface, 6dp 内距, 2dp 间距, maxHeight 292dp, minWidth 178dp)`，Popup 自动上下翻转 | 仅箭头旋转 180°（`animateFloatAsState` 默认弹簧 ≈320ms）；**菜单本体无进出动画**          |
| `ReportDialog` / `NoticeDialog` / `ReportMenuButton` / `TransientMessagePill`（ShareOverlays.kt） | 套 GlassDialog 或胶囊提示条                                                                                                                           | ReportMenuButton 的 Popup 无动画；TransientMessagePill 2400ms 自动消失（无进出动画） |
| `PrivateShareSheet` L29                                                                         | 组合 `GlassDialog`                                                                                                                               | 随 GlassDialog                                                        |

### 3.4 动效组件（`components/Motion.kt`、`StaggerEntrance.kt`、`SpringOverscrollEffect.kt`、`SwipeReorder.kt`、`WorkoutShareTransition.kt`、`BackupLiquidBall.kt`、`DampedSpring.kt`）



| 组件                                                          | 动效规格                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                               |
| ----------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `Motion` token（Motion.kt L36）                               | tween `Fast 120 / Base 220 / Slow 320 / TimerTick 1000(Linear)`；`StaggerItem 180 / StaggerStep 40`；`springBouncy(0.5,300)`（response 0.363s，过冲 16.3%）；`springSnappy(1,1000)`（0.199s）；`springSharedElement(1,300)`（0.363s）；`BarGrowItem 420 / Step 45 / Max 750`；`HistoryLineGrow 600 / Card 220 / Stagger 50`；`SharedStaggerStep 50 / ItemEnter 220 / Exit 140 / StartAt 0.96`；`SharedContainer 500 / Pop 450`，`CubicBezier(0.4,0,0.2,1)`；`PageTabSlide 320 / Hold 720`、`PagePushIn 280 / PopOut 240 / PushHold 1200`，Emphasized 曲线 |
| `InteractiveHighlight`（LiquidGlassMotion）                   | 按压 `spring(0.5,300,0.001)`，位置 `spring(0.5,300)`；Plus 混合 radial 高光（或 `Color.White 25%` 降级）                                                                                                                                                                                                                                                                                                                                                                                                                                          |
| `DampedDragAnimation`（同上）                                   | 值 `spring(1,1000,vis)`；按压 `spring(1,1000,0.001)`；缩放 X `spring(0.6,250,0.001)` / Y `spring(0.7,250,0.001)`；速度 `spring(0.5,300,vis×10)`；`release()` 前等值到 2.5% 量程                                                                                                                                                                                                                                                                                                                                                                     |
| `SpringOverscrollEffect`（L326）                              | 解析阻尼弹簧 `duration 0.5s / bounce 0.16`（ω≈12.57，ζ≈0.84，k≈157.9）；到 1% ≈ 440ms；越界上限 32dp；入口速度按 32dp 峰值越界反推封顶；半隐式欧拉 1ms 子步积分（`DampedSpring.kt`）                                                                                                                                                                                                                                                                                                                                                                                          |
| `StaggerEnterItem`（L134）                                    | 每项 `springSnappy`（α 0→1 + 16dp 上浮），相邻起步 50ms；顶页切回时滑页进度 ≥ 0.97 重播；后续滚动加载直接终态                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| `StaggerRevealState/Item`（Motion.kt L327/366）               | 单 0→1 总进度 `tween(180+(n-1)·40, Linear)` 切窗口；每项高度裁切 + 6dp 回位 + alpha；展开正序、收起逆序；摘要 `fadeIn(220)/fadeOut(120)`                                                                                                                                                                                                                                                                                                                                                                                                                        |
| `AnimatedCardEnter` / `AnimatedSetRow`                      | 新动作卡 `springBouncy`（1→0 上浮 16dp）；新组行 `springSnappy` 高度 0→满 + 10dp 上移 + 主色 16% 高亮延迟 160ms 后 `tween(320)` 淡出                                                                                                                                                                                                                                                                                                                                                                                                                         |
| `SwipeDragReorderColumn`（L171）                              | 行落位 `spring(0.82,520,vis 0.5)`≈0.25s；浮起 `spring(0.78,520,0.001)`≈0.26s；滑动露出 `spring(0.78,420,vis 0.5)`≈0.29s                                                                                                                                                                                                                                                                                                                                                                                                                       |
| `WorkoutShareOverlay` / `ShareStaggerItem` / `ShareSession` | 容器 500ms 展开、450ms 收回；标题 `spring(1,300)`；内容 50ms 错峰 `springSnappy`；返回淡出 140ms → `delay(156)` → pop → 回飞；全程屏蔽触摸直至完成；超时清理 1600/2000/350/420ms                                                                                                                                                                                                                                                                                                                                                                                         |
| `BackupLiquidBall`（L358）                                    | 自绘 2D 流体：注水下限 1.5s，液面弹簧 stiffness 34 / ζ≈0.9，高光 0.9s 扫一轮，64 列水波（阻尼 0.3、波速 0.9），失败淡入 167ms；每帧 `withFrameNanos` 4 子步                                                                                                                                                                                                                                                                                                                                                                                                                 |
| `rememberTickPulse` / `rememberFinishEmphasis`              | 最后 5 秒：1→1.08 `tween(120)` → `springBouncy`；结束：0→1 `tween(320)` 文字放大 6–8% + 外扩 12dp 涟漪 alpha 0.45→0                                                                                                                                                                                                                                                                                                                                                                                                                                |
| 日历训练中脉冲                                                     | 外圈 0.8→2.1 α 0.7→0 `tween(1500, FastOutSlowIn)` Restart 无限；圆点 α 0.72↔1 `tween(750)` Reverse                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| 休息倒计时                                                       | 圆环 `tween(1000, Linear)` 每秒补间                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| 统计柱状图                                                       | 单柱 420ms `EmphasizedDecelerate`，相邻 45ms，总上限 750ms                                                                                                                                                                                                                                                                                                                                                                                                                                                                                  |
| 动作历史折线                                                      | 600ms 生长（`EmphasizedDecelerate` 取头），圆点线头前 5% 弹入（`cubic-bezier(0.34,1.56,0.64,1)`）                                                                                                                                                                                                                                                                                                                                                                                                                                                  |
| 按压弹簧散落各处                                                    | `LiquidGlassFilterChip` 0.62/420 + 0.5/550；日历今日胶囊 `spring(0.55,520,0.001)`；备份历史行 `(0.6,520)`、Sheet 选项 `(0.55,520)`、玻璃主按钮 `(0.5,550)`、液态球 `(0.52,520)`；统计部位排序浮起 `(0.72,400)`                                                                                                                                                                                                                                                                                                                                                        |

### 3.5 仍在使用 Material3 默认外观 / 动效的地方（可被 mochi 思路改造）

对 `ui/**/*.kt` 的静态计数（含模板字符串与注释，量级参考）：



| Material 组件                                                       | 出现次数                                                                                                               | 现状                               | 候选改造                                                               |
| ----------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------ | -------------------------------- | ------------------------------------------------------------------ |
| `AlertDialog(` / `Dialog(`                                        | 约 24 处调用（分布在 BackupScreen 4、TrainingScreens 4、FitNoteRoot、CalendarScreens、StatsScreens、TrainingTextImportDialog 等） | 系统窗口默认动画、非玻璃                     | 统一到 `GlassDialog` + 采用 mochi 的 `onDismiss(reason)`、`holdToConfirm` |
| `Button(`                                                         | 约 200 处（大量为 `LiquidGlassButton` 子串命中，纯 M3 `Button` 需再筛）                                                            | 混用                               | 未拆分的 M3 按钮按场景换 `LiquidGlassButton` 并加 `mochiPressDeform`           |
| `Card(`                                                           | 约 30                                                                                                               | 实底 / 描边卡                         | 可叠 `mochiPressDeform` / `mochiPressGlow`                           |
| `OutlinedTextField(` / `TextField(`                               | 约 26 / 34                                                                                                          | 其中部分已用 `GlassInputField`，其余仍是 M3 | 表单可用 mochi `MochiTextField` 的 focus 描边、`inputShake` 校验失败           |
| `FilterChip(`                                                     | 约 27                                                                                                               | 与 `LiquidGlassFilterChip` 并存     | 统一到玻璃芯片                                                            |
| `Checkbox(`                                                       | 约 9                                                                                                                | M3 方框                            | 可选 `MochiCheckbox`（圆形勾选圈 + 一笔画对勾）                                  |
| `Switch(`                                                         | 2                                                                                                                  | `LiquidGlassToggle` 的降级回落        | —                                                                  |
| `Slider(`                                                         | 4                                                                                                                  | M3 滑杆（休息时长等）                     | 统一 `LiquidGlassSlider` 或移植 mochi 的 `steps/detents/origin`          |
| `LinearProgressIndicator` / `CircularProgressIndicator`           | 4 / 2                                                                                                              | M3                               | 可换 `MochiWavyProgress` / `MochiProgressRing`                       |
| `Snackbar`                                                        | 1                                                                                                                  | 基本未用                             | 换 `MochiToast` 队列                                                  |
| `DropdownMenu` / `DatePicker` / `TimePicker` / `ModalBottomSheet` | 0                                                                                                                  | FitNote 均自绘                      | 可直接引入 mochi 同类组件（如需要）                                              |



***

## 4. mochi-compose 组件・样式・动效全量清单（按官方分类）

> 粒度：每个组件给「是什么 / 样式要点 / 动效要点 / 与 FitNote 的关系」。「动效」列只写文档与源码里能确认的，没写到的属于文档未展开（通常是复用 
>
> `MochiMotionTokens`
>
>  的某档）。

### 4.1 动效内核（`ui.feice.mochi.anim`）



| API                                                                                                    | 规格                                                                                                                                                                                                                                                                              | FitNote 对照                                                 |
| ------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------- |
| `MochiMotionTokens.Page`                                                                               | spring (response 0.42, ζ 1.0) → k=223.7，无回弹；整页移动、标签页切换、侧栏、进度值                                                                                                                                                                                                                   | 无直接对应（FitNote 页面用 tween 280/320）                           |
| `.Present`                                                                                             | 0.42 / 0.86 → 过冲 0.5%；面板升起、Toast、标签栏搜索展开                                                                                                                                                                                                                                        | 介于 `springSnappy` 与 `springSharedElement`                  |
| `.Pop`                                                                                                 | 0.36 / 0.78 → 过冲 2.0%；对话框、索引气泡、日历弹层                                                                                                                                                                                                                                             | 介于两者之间                                                     |
| `.Control`                                                                                             | 0.34 / 0.86 → 过冲 0.5%；滑动行吸附、拖动排序、编辑态切换、手势取消弹回                                                                                                                                                                                                                                   | 覆盖 FitNote 现有的 `(0.82,520)`/`(0.78,420)`/`(0.72,400)` 一堆   |
| `.Settle`                                                                                              | 0.28 / 1.0，k=503.6；收起、高度变化、展开箭头、勾选                                                                                                                                                                                                                                              | 覆盖 FitNote 的 180–220ms 收起                                  |
| `.QuickSettle`                                                                                         | 0.16 / 1.0；短距离退场、镜片复位                                                                                                                                                                                                                                                           | 对应 FitNote `tweenFast 120ms` 的弹簧版本                         |
| `.Bounce`                                                                                              | 0.34 / 0.55 → 过冲 12.6%；角标冒出、选中框、弹一下                                                                                                                                                                                                                                             | 与 FitNote `springBouncy(0.5,300)`（0.363s，16.3%）几乎一致        |
| `.PressDown` / `.PressRelease`                                                                         | 0.22 / 0.62 与 0.38 / 0.62（过冲 8.4%）；按下、松开                                                                                                                                                                                                                                        | FitNote 缺失统一档，建议直接采用                                       |
| `.Fade` / `.FadeOut`                                                                                   | `tween(150, FastOutSlowIn)` / `tween(120, FastOutLinearIn)`；折叠行可乘剩余比例                                                                                                                                                                                                           | FitNote `Fast/Base/Slow` 120/220/320 默认 `FastOutSlowIn`    |
| `MochiTransition` / `ProvideMochiTransition`                                                           | 一次界面变化共用 spatial + fadeIn + fadeOut 三门规格；默认 `Settle` + Fade/FadeOut                                                                                                                                                                                                             | FitNote 无此抽象                                               |
| `MochiSprings.smooth/crisp/snappy/bouncy(durationMillis, extraBounce)`、`mochiSpring(duration, bounce)` | response/bounce → stiffness/dampingRatio 的便捷函数                                                                                                                                                                                                                                  | FitNote `DampedSpring.kt` 的 `duration/bounce` 模型等价         |
| `MochiMotions` 预设                                                                                      | `Ios26`（开 0.40/0.80、关 0.30/1.0）、`Ios27Menu`（0.30/0.80，contentAt 0.03s）、`IosSmooth/Snappy/Bouncy`（0.5s, 0/0.15/0.3）、`ExpressiveFast(0.6/800)`、`ExpressiveDefault(0.8/380)`、`ExpressiveSlow(0.8/200)`、`Standard(0.9/700)`、`Jelly(0.45/300)`、`Emphasized`（开 500ms / 关 200ms M3 曲线） | FitNote 可借 `Ios26/Ios27Menu` 给 GlassDropdown 菜单与下拉选择器补进出动画 |
| `MochiMotionScheme`（fast/default/slow × spatial/effects + menu）                                        | fast spatial 0.6/800；default 0.8/380；slow 0.8/200；effects 1.0/3800、1.0/1600、1.0/800                                                                                                                                                                                             | 可映射 FitNote 的 Feedback/Fast/Base/Slow                      |
| `MochiReduceMotion` / `mochiReduceMotion()`                                                            | 减弱动态开关                                                                                                                                                                                                                                                                          | 对应 `LocalMotionEnabled`                                    |

### 4.2 导航



| 组件                                                              | 样式 / 能力                                                                                                                                                                                 | 动效                                                                                                                                           | 与 FitNote 的关系                                                                             |
| --------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------- |
| `MochiLargeTitleScaffold` / `MochiCompactTitleScaffold`（navbar） | 大标题折叠、胶囊搜索栏（放大镜与圆头同心、占位淡入淡出、聚焦时滑入圆形 ✕ 按钮让位）、滚动边缘 `MochiScrollEdge` 四样式（GradientBlur/Frosted/SolidFade/TranslucentFade；默认 blur 22dp、fill 0.68/0.64、extent 20、softness 21.5/28）、下拉刷新、底栏留白 | 标题区惯性吸附（`Settle`）；列表增删淡入 / 平滑移动；越界时标题微放大                                                                                                     | FitNote 的 `TopChrome + ProgressiveBlurFade + GlassSearchField` 等价物；可借 "搜索聚焦让位 ✕" 与 "惯性吸附" |
| `MochiTabScaffold`（tabbar）                                      | ≥600dp 自动切 `MochiNavigationRail` 侧栏（Docked/Floating、Pill/Tile 指标）；保留各页状态与滚动位置；`swipeBetweenTabs`；自动录制底栏 backdrop；`LocalMochiBottomBarInset` 与 `contentBottomPadding()`                  | 选中块 `MochiFollowSpring(0.42, 0.72)` + 拖尾 `(0.24, 0.9)` + 位移 `(0.3, 0.62)`；文字 / 图标颜色随位置插值；按压缩放 `PressDown/PressRelease`；滚动收起为圆形胶囊；重选回顶；页切换带景深 | **不替换 FitNote 底栏**；可借 "滚动收起"" 侧栏自适应（未来平板）"                                                |
| `MochiTabBar`（独立）                                               | `search` 圆钮 + 上方 `accessory` 附件条；`showLabels` 竖排（未选图标下移 7dp，选中上移 + 10sp Semibold 标签）                                                                                                    | 标签模糊淡入 / 淡出（`MochiBlurTransitions.Appear`）；搜索展开 `Present`；按压发光                                                                               | 同上                                                                                        |
| `MochiTabRow`（tab-row）                                          | 页内文字标签 + 下划线；`scrollable` 时选中项居中；可接 `PagerState`                                                                                                                                        | 下划线滑到新标签（`Settle`），颜色跟手指                                                                                                                     | 可替换 FitNote 的顶部文字 Tab（若有）                                                                 |
| `MochiSidebar` / `MochiNavigationRail`                          | 宽屏侧栏 / 常驻侧栏，分组、目录、历史栈 `rememberMochiNavigationHistory`                                                                                                                                  | 弹簧开合（`Page`/`Settle`），子组件手势优先                                                                                                                | 未来平板 / 桌面形态可用                                                                             |
| `MochiNavHost` / `MochiNavDisplay`（navigation）                  | 字符串或任意类型页面；`MochiPageTransition` 预设；来源容器变形（整页从卡片长出）；容器内共享元素；共享顶栏（按压交接、融球分裂、玻璃槽位）；屏幕圆角裁切；可中途打断                                                                                           | `Present`/`Page` 弹簧；预测性返回进度（API 34+）；全屏右滑返回；侧推                                                                                               | FitNote 的共享元素（日历→训练页）是其 "容器变形" 的同类实现；**不换导航**                                             |
| `MochiListDetailScaffold`                                       | ≥840dp 列表 - 详情并排                                                                                                                                                                        | —                                                                                                                                            | 未来平板                                                                                      |
| `MochiGuideHost`                                                | 分步高亮引导（锚点 + 遮罩 30%/50%）                                                                                                                                                                 | Fade / Settle                                                                                                                                | FitNote 有 `FirstWorkoutGuideDialog`/`HelpGuideScreen`，可借                                  |
| `MochiToolbarScaffold` / `MochiToolbars` / `MochiHoldButton`    | 顶 / 底工具栏（前 / 后切换组、弹簧间距、顶栏按钮 44dp 不透明）；长按确认按钮（默认 1200ms，停顿 250ms 后 `stiffness=300` 退回）；长按识别触感                                                                                            | `Control`/`Settle`                                                                                                                           | `MochiHoldButton`**&#x20;可直接用于清空数据 / 删除云端备份 / 退出登录**                                      |

### 4.3 列表（list）



| 组件                                                                                                 | 样式 / 能力                                                          | 动效                                                                                                                                                                                                                                          | 与 FitNote 的关系                                                                                                                                                            |
| -------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `MochiListSection` / `MochiListCard` / `MochiListRow` / `MochiListExtras` / `MochiLazyListSection` | iOS 式分组列表：卡片 + 行间分隔线联动、整行点击 / 选中 /toggleable 语义、卡片高度动画、lazy 标题骨架 | 行按压高亮 `tween(350)`（松手）/ `tween(120)`（取消）；分隔线 `tween(160)`；`mochiAnimateHeight`（`spring(1, stiffnessFor(0.28), 0.5)`，即 Settle 档，0.5px 阈值，宽变化 / 玻璃形变 / 减弱动效直接跳）；懒加载新增 `tween(220)` 淡入、移动 `spring(1, StiffnessMedium, IntOffset(1,1))`、移除不驻留淡出 | FitNote 的列表是 Material `LazyColumn` + `Panel`/`GlassPanel`；可移植 `mochiAnimateHeight` 与 `MochiLazyItemDefaults`（MochiAnimateHeight.kt 153 行、MochiAnimatedLazyItems.kt 69 行） |
| `MochiSwipeRow`                                                                                    | 左滑多操作、可自定义几何                                                     | 吸附 `Control`                                                                                                                                                                                                                                | FitNote 有自研左滑（动作历史 / 模板排序）                                                                                                                                               |
| `MochiReorder`                                                                                     | 拖动排序（长按 / 把手）                                                    | `Control` / `Settle`                                                                                                                                                                                                                        | FitNote 有 `SwipeDragReorderColumn`，参数可统一到 `Control`                                                                                                                      |
| `MochiEditableGrid`                                                                                | 编辑态网格（抖动 / 勾选）                                                   | `Control`                                                                                                                                                                                                                                   | 增删排序场景（模板内动作）                                                                                                                                                            |
| `MochiIndexBar`                                                                                    | 字母索引条 + 气泡                                                       | `Pop` / `Settle`                                                                                                                                                                                                                            | 动作库按首字母索引可借                                                                                                                                                              |
| `MochiLoadMore` / `MochiLoadMoreEffect`                                                            | 触底自动加载下一页                                                        | —                                                                                                                                                                                                                                           | 模板广场 / 动作库分页可借                                                                                                                                                           |
| `MochiPullRefresh` + `rememberMochiRefreshState`                                                   | 下拉刷新（8 根辐条从 12 点逐根显出，空隙 8→28dp 渐显）                               | `Page` 驻留与弹簧收回；与 `MochiOverscrollEffect.offset` 联动                                                                                                                                                                                          | 广场 / 模板社区刷新                                                                                                                                                              |
| `MochiProgressRing` / `MochiWavyProgress`                                                          | 确定 / 不确定进度、波浪进度                                                  | `Page` / `Settle`                                                                                                                                                                                                                           | 备份 / 上传进度                                                                                                                                                                |
| `MochiTaskProgressCard`                                                                            | 任务进度卡                                                            | —                                                                                                                                                                                                                                           | 云备份进度                                                                                                                                                                    |
| `MochiMarqueeText`                                                                                 | 跑马灯（两端停 1200ms）                                                  | 匀速                                                                                                                                                                                                                                          | 长动作名                                                                                                                                                                     |
| `MochiScrollIndicator`                                                                             | 可拖滚动条（autoHide /longPress 拖动）                                    | 淡入 / 淡出                                                                                                                                                                                                                                     | `ActionsScreen` 长列表可选                                                                                                                                                    |
| `MochiVelocityBlur` / `MochiStretchyHeader` / `MochiScrollTransition`                              | 高速模糊、拉伸头图、滚动过渡                                                   | 速度驱动                                                                                                                                                                                                                                        | 统计 / 首页头图可选                                                                                                                                                              |

### 4.4 操作（按钮 / 芯片 / 分段 / 开关）



| 组件                                                                                                                                                                        | 样式                                                                                 | 动效                                                                                                                    | 与 FitNote 的关系                                                             |
| ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------- |
| `MochiButton`（`Filled/Tonal/Outlined/Text/ProminentGlass/Glass`）                                                                                                          | 默认文字按钮，无前缀图标；`ProminentGlass/Glass` 在无玻璃主题自动降级为 Filled/Tonal；`destructiveColors()` | 按下略微放大 + 发光（`MochiPressDeform` 0.96 + `mochiPressGlow`），拖出松手不触发、滚动中取消点击；`MochiFollowSpring(0.26, 0.6)` / `(0.3, 0.7)` | FitNote `LiquidGlassButton` 已有更强玻璃皮肤；可借 "按下发光 + 0.96 形变" 给非玻璃按钮           |
| `MochiIconButton`(48) / `MochiHeroIconButton`(64/72) / `MochiFloatingActionButton`(56) / `MochiBarIconButton`(44) / `MochiLabeledIconButton` / `MochiLabeledIconDropdown` | 多尺寸梯度；FAB 在 `MochiToolbarScaffold` 中实时折射滚动内容，纯色下自动双层影                              | 同上（按压形变 + 发光）                                                                                                         | FitNote 有 `LiquidGlassIconButton`；`MochiHeroIconButton` 可用于休息计时开始 / 暂停大按钮 |
| `MochiButtonGroup` / `MochiBarGroup`                                                                                                                                      | 成对按钮（撤回 / 重做、步进 -/+）                                                               | 按下时相邻按钮以**融球颈**连在一起                                                                                                   | **训练组重量 / 次数 -/+、休息时长 ± 非常适合**                                            |
| `MochiLoadingButton`                                                                                                                                                      | 加载中保持尺寸                                                                            | —                                                                                                                     | 登录 / 上传 / 恢复备份                                                            |
| `MochiDownloadButton`                                                                                                                                                     | 下载进度按钮                                                                             | —                                                                                                                     | App 内更新 / 备份导出                                                            |
| `MochiHoldButton`                                                                                                                                                         | 长按确认                                                                               | 填充进度动画 + 触感，松手 `stiffness 300` 退回                                                                                     | 危险操作                                                                      |
| `MochiChip` / `MochiChipGroup`                                                                                                                                            | 选择 / 筛选芯片，`onSurfaceVariant` 10%/18% 底；`wrap` 或单行滚动 + 边缘渐隐                         | 入场 `Pop`                                                                                                              | FitNote `LiquidGlassFilterChip` 的实体版；可借边缘渐隐与 FlowRow                      |
| `MochiSegmentedControl`                                                                                                                                                   | 胶囊轨道 + 滑块；`trackColor()`                                                           | 轻点 / 拖选：单胶囊拖尾（trail）、字重双层叠放连续交叉过渡、果冻拉伸、按压 `PressDown/PressRelease`、越界抬手取消、触觉                                          | FitNote `GlassSegmentedTabs` 的实体版；**trail + 字重交叉**可搬进玻璃分段                 |
| `MochiSwitch`                                                                                                                                                             | 轨道 + 圆形旋钮，`IosGreen #34C759` 可配，`gel 0.6`                                          | `MochiFollowSpring(0.36, 0.68)` 值 + 按压 `(0.24,0.7)`；点击时弹簧初速度滑向对侧、高速段沿移动方向果冻拉伸、到位压扁回弹；可拖动，过半切换；越中线轻震                   | FitNote `LiquidGlassToggle` 是玻璃透镜版；**果冻拉伸 / 压扁**与**越中线触感**可搬              |
| `MochiCheckbox`(24dp) / `MochiTriStateCheckbox`(触控 44dp) / `MochiRadioButton`                                                                                             | 圆环 1.5dp；选中主色圆从中心放大 + 对勾一笔画出                                                       | `Settle`                                                                                                              | 可替换 FitNote 的 9 处 M3 Checkbox（观感更统一）                                      |
| `M3Switch` / `M3Checkbox` / `M3TriStateCheckbox`（`mochi-material3`）                                                                                                       | M3 几何（52×32、G2 18dp 方盒）+ Mochi 动效                                                  | 滑动带轨道外带软弹、高速拉长模糊、描边淡出                                                                                                 | FitNote 已全面玻璃化，不需要                                                        |

### 4.5 数值



| 组件                     | 样式                                                                                                                | 动效                                                                           | 与 FitNote 的关系                                                               |
| ---------------------- | ----------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------- | --------------------------------------------------------------------------- |
| `MochiSlider`          | 轨道 + 圆钮；`ThumbWidth 38dp`、`MaxStretch 10dp`、`DetentPull 0.025`；`steps` 刻度点、`origin` 中点填充、`detents` 磁性吸附；`gel 0.6` | 值 `MochiFollowSpring(0.2, 0.82)`；按压 `(0.24, 0.7)`；拉伸 `(0.26, 0.62)`；越界橡皮筋；触觉 | **FitNote 滑杆只有连续值**：可把 steps/origin/detents/ 橡皮筋 / 果冻搬进 `LiquidGlassSlider` |
| `MochiVerticalSlider`  | 44dp × 180dp 竖向                                                                                                   | 同上                                                                           | 无对应                                                                         |
| `MochiStepSlider`      | 三同心层：外胶囊 56dp、内填充 8dp 内距、旋钮外露 4dp 主色环；每档圆点                                                                        | `PressDown/PressRelease`                                                     | 休息时长档位（1:00/1:30/2:00…）可选                                                   |
| `MochiListSliderRow`   | 列表行内滑杆（带 steps/detents）                                                                                           | 同上                                                                           | 设置项（休息时长、组间休息）                                                              |
| `MochiIntensitySlider` | 发光星点（14 颗）漂移、刻度淡出、满格爆散                                                                                            | 值 `Control`、按压 `PressDown/PressRelease`（32/28 倍）                             | 训练强度 RPE 可选                                                                 |
| `MochiStepper`         | 数值步进器                                                                                                             | —                                                                            | **重量 / 次数 / 组数 ± 步进**                                                       |

### 4.6 输入



| 组件                                       | 样式 / 能力                                              | 动效                                                                                                                | 与 FitNote 的关系                                                          |
| ---------------------------------------- | ---------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------- |
| `MochiTextField`                         | 胶囊 / 圆角输入框、`MochiRenameField` 原地重命名、占位淡入淡出、字数 / 清楚按钮 | focus 描边 `tween(160)`；底色 `spring(1, 500)`；行高亮 `350/120`；**校验失败&#x20;**`spring(0.16, 1100)`**&#x20;抖动**；转场期间暂停光标闪烁 | FitNote `GlassInputField` 没有 focus / 错误动效 → 可借 `inputShake` 与 focus 过渡 |
| `MochiSearchBar`                         | 胶囊搜索、聚焦滑入圆形 ✕ 并收窄让位                                  | `Control`/`Pop`/`Settle`/`Fade`                                                                                   | 顶栏搜索框                                                                  |
| `MochiSuggestionField`                   | 候选输入                                                 | —                                                                                                                 | 动作名输入联想                                                                |
| `MochiIntField` + `MochiKeypad`          | 整数输入 + 数字键盘；松手后按键底色淡回 420ms                          | —                                                                                                                 | **训练组重量 / 次数录入**（比系统键盘更适合单手训练场景）                                       |
| `MochiComposerBar` + 附件                  | 输入坞、附件条                                              | `Pop`/`Control`                                                                                                   | 反馈 / 社区发帖输入                                                            |
| `MochiMessageBubble` / `MochiMessageRow` | 聊天气泡（`primaryContainer`）                             | 新消息淡入 + 让位                                                                                                        | 反馈对话 / 公告可选                                                            |
| `MochiEditMenu`                          | 文本编辑菜单（放大镜 lens、多级）                                  | `PressDown/PressRelease`、Fade/FadeOut、镜片 `QuickSettle`                                                            | 输入框长按编辑（系统默认菜单的替代）                                                     |

### 4.7 菜单



| 组件                                                            | 样式 / 能力                                                                   | 动效                                                                        | 与 FitNote 的关系                                                                                                                |
| ------------------------------------------------------------- | ------------------------------------------------------------------------- | ------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------- |
| `MochiDropdown` / `MochiDropdownMenu`（DropdownOverlay 1677 行） | 从触发按钮**形变展开**（水滴 / 融球 morph）的选项面板，可滚动、多选 / 选中指示块、`dismissDelayMillis 150` | `MochiMotion` 预设（默认 Ios26 纯色 / Ios27Menu 玻璃）；打开可过冲；菜单项 `stagger`；减弱动效直接瞬开 | FitNote `GlassDropdown` 菜单本体零动画 → **最低成本方案：给 GlassDropdown 加&#x20;**`Pop`**&#x20;弹簧 + 120ms 淡出 + 选中指示块滑动**；整套 morph 体量太大不建议搬 |
| `MochiContextMenu`                                            | 长按菜单 + 预览卡片（`ContextMenuPreview`）                                         | 预览缩放、`PressRelease`                                                       | 列表长按菜单                                                                                                                       |
| `MochiPopover` / `MochiTipPopover`                            | 锚点气泡 + 融球颈（有底色锚点时）                                                        | 开合 `MochiMotion`；隐藏时模糊淡出并折叠高度                                             | 可替代零散 Tooltip / 气泡提示                                                                                                         |
| `MochiRadialMenu`                                             | 径向轮盘菜单                                                                    | —                                                                         | 一般用不到                                                                                                                        |

### 4.8 反馈



| 组件                                                   | 样式 / 能力                                                                                                                                                               | 动效                                                                                     | 与 FitNote 的关系                                                                     |
| ---------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------- |
| `MochiDialog` / `MochiConfirmationDialog`            | 居中卡片、可选警示图标、`actions`（Cancel/Primary/Destructive）、`holdToConfirm`、`dismissOnOutsideTap`、`onDismiss(reason: Action/OutsideTap/Back)`、`alertGlass` 厚玻璃（GlassRole.Alert） | `Pop`/`Control`/`Settle`；卡片放大落位；图标逐笔描绘；下滑关闭橡皮筋（松手 `Control` 复位）；开合期间玻璃切运动档，停稳后全分辨率重绘一次 | FitNote `GlassDialog` 可加：`onDismiss(reason)`、长按确认、图标描线；文本 / 按钮布局已有自己的约定（右上角 × 关闭） |
| `MochiToast` / `MochiNotification` / 横幅 / `showUndo` | 胶囊 Toast + 横幅卡片 + 通知栈；`duration = 2200ms`（toast）/ `2800ms`（banner）/ `5000ms`（undo）；按住暂停计时，松手至少保留 800ms；`inverseSurface` 配色                                            | `Settle`/`Control`/`PressDown/PressRelease`；原地替换                                       | **直接移植**，替 `TransientMessagePill`（2400ms）                                         |
| `MochiTooltip` / `MochiTip`                          | 图标 tooltip（系统长按时长）                                                                                                                                                    | —                                                                                      | —                                                                                 |
| `MochiCardStack`                                     | 通知堆叠卡（最多露 2 张后卡，共 3 层可见）                                                                                                                                              | `Present`/`Control`/`Settle`；新卡出现动画；可中途反向                                              | 站内通知列表顶部可选（`NotificationInboxScreen`）                                             |

### 4.9 面板



| 组件                                           | 样式 / 能力                                                                                                                | 动效                                                                          | 与 FitNote 的关系                                                                     |
| -------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------- | --------------------------------------------------------------------------------- |
| `MochiSheet` + `MochiSheetState`（1795+160 行） | `Medium`/`Large` 档位；圆角 + 导航栏透明；玻璃半屏 → 全屏不透明；`MochiSheetHeader`（返回 / 关闭 / 操作按钮）；`MochiSheetContent` 懒加载列表 + 底部留白；子页面返回栈 | 展开 `Present`/`Page`；拖动停靠 / 下滑关闭；**预测性返回跟手缩小（最大 90%）**；全屏后顶圆角 28/32dp 底直角；侧推 | FitNote `GlassSheetHost` 缺：多档位、拖拽、返回跟手缩放。**建议只借 "预测性返回缩放" 与 "半屏玻璃 / 全屏不透明"**，不整套换 |
| `MochiShareSheet`                            | 分享面板（应用行、操作行、预览头）                                                                                                      | 同上                                                                          | FitNote `PrivateShareSheet` / `TemplateSharingScreen` 可参考布局                       |
| `MochiBrowserSheet`                          | 内置浏览器面板（WebView + 工具条 + 毛玻璃）                                                                                           | 同上                                                                          | FitNote 无内嵌浏览器，不需要                                                                |

### 4.10 选择器



| 组件                                                                                     | 样式 / 能力                                        | 动效                                           | 与 FitNote 的关系                                                  |
| -------------------------------------------------------------------------------------- | ---------------------------------------------- | -------------------------------------------- | -------------------------------------------------------------- |
| `MochiWheelPicker` + `MochiDateTimePickers` + `MochiDateField` / `MochiDateRangeField` | 圆柱投影滚筒（日期 / 时间 / 时长 / 选项）；点击上下行滚动；`cyclic` 最短环 | 阻尼吸附、外部改值弹簧滚动、刻度轻震                           | **休息时长 / 提醒时间 / 体重日期** 可用 `MochiWheelPicker` 或 `MochiDateTime` |
| `MochiCalendar`                                                                        | 月历选择（单选 / 范围，`min..max` 禁用 40%）                | 选中圆与区间条动画（`Pop`/`Control`）、`Settle`；每次点选刻度轻震 | FitNote 日历是业务核心（训练标记 / 纪念日 / 共享元素源），**不替换**；可借区间条动画与触感         |
| `MochiColorPicker`                                                                     | 取色盘 + 预设 + 最近使用                                | `Settle`/`Pop`                               | 主题强调色自定义（若未来加）                                                 |
| `MochiSelectFrame`                                                                     | 单选预览卡片（预渲染静态截图当缩略图）                            | `Bounce`                                     | 模板 / 主题预览选择                                                    |

### 4.11 展示



| 组件                                                      | 样式 / 能力                                                         | 动效                                                                | 与 FitNote 的关系                                               |
| ------------------------------------------------------- | --------------------------------------------------------------- | ----------------------------------------------------------------- | ----------------------------------------------------------- |
| `MochiCarousel`（MochiCarousel.kt + pager.md）            | 绑定 `PagerState` 的横向轮播，相邻离焦卡 `SideAlpha 0.6`                     | 点按 `animateScrollToPage`，长按拖选 `scrollToPage`                      | 模板广场置顶轮播可选                                                  |
| `MochiPageControl`                                      | 页面指示点                                                           | `PressDown`/`Settle`                                              | —                                                           |
| `MochiLightbox` / `MochiFocusLens` / `MochiSpotlight`   | 图片灯箱 + 聚焦镜头；毛玻璃遮罩 72%/56%                                       | `Pop`/`Settle`/`Control`/`Present`；减弱动态停用镜头缩放                     | 分享图预览 / 身体数据图放大                                             |
| `MochiBadge` / `MochiAvatar` / `MochiGauge`             | 角标（位数向图标外侧变宽、数字上下滚动）；头像组；仪表盘                                    | `Bounce`/`Settle`；仪表 `Page`                                       | 角标数字滚动、统计仪表盘                                                |
| `MochiStat` / `MochiStatRow`                            | 大数字 + 小单位 + 名称；无卡片                                              | 数值变化逐位滚动、等宽数字、位数变化单位平滑移动                                          | **统计页 / 训练页读数**                                             |
| `MochiLogView`                                          | 日志视图                                                            | —                                                                 | 调试 / 备份错误详情                                                 |
| `MochiExpandableText`                                   | 长文本折叠（末行尾部淡出）                                                   | `PressDown/PressRelease`；组件自带高度动画（可中途反向）                          | 帮助说明 / 协议                                                   |
| `MochiMarkdown`（`mochi-markdown`）                       | Markdown 渲染（表格 / 任务列表 / 代码块），`LazyListScope.mochiMarkdown` 分段加载 | —                                                                 | **更新日志、用户协议、公告** 直接用                                        |
| `MochiBarChart` / `MochiLineChart` / `MochiSectorChart` | 柱 / 线 / 扇形；分组 / 堆叠切换动画；选择手势（其余项淡化 `dimAlpha 0.3`）；读屏逐点          | 首次显示和数据变化生长 / 描线 / 扫开（`Fade/FadeOut/Page/Settle/Control`）；减弱动态改淡入 | FitNote 统计图表高度定制（基线、部位趋势、训练概览）→ 保留自研；可借 "选中淡化其余项"" 数值注释气泡 " |

### 4.12 图形与效果（`ui.feice.mochi.effect.*`、`shape.*`）



| 能力          | API                                                                                                                                                                                                                                                      | 规格                                                                                                       | 与 FitNote 的关系                                                 |
| ----------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------- |
| 按压高光        | `rememberMochiGlowState` / `Modifier.mochiPressGlow` / `Modifier.mochiGlow`；`MochiGlowSpec(color, followResponse 0.32, followDamping 0.78)`                                                                                                              | Plus 混合权重 0.28；径向亮度 `0.85·exp(−r³·1.6)`；半径 `短边×1.2+长边×0.15` 限 40–160dp；滚动容器内按下等 90ms 再亮、滚动接管即收、快点补足 90ms | **高价值**：补 FitNote 普通控件无按压反馈的空白                                |
| 按压形变        | `Modifier.mochiPressDeform(scale 0.96, follow 3dp)`                                                                                                                                                                                                      | 按压缩 0.96、朝手指最多偏 3dp 并拉长、松手回弹；不消费触摸、不触发重组                                                                 | 同上；可叠在 `Panel`、`GlassPanel`、列表行                               |
| 弹性形变        | `rubberBand`、`Modifier.mochiRubberBand`（越界跟手 `0.24/0.86` 拉、越界回弹 `0.36/0.7` 松手，矩形平移 60%+ 拉伸 40%+ 垂直收窄 8%）、`Modifier.mochiJelly`（拉伸限幅 −0.10..0.16）、`MochiFollowSpring`（240Hz 子步）                                                                           | 见左                                                                                                       | 按钮 / 开关 / 滑杆果冻拉伸通用工具                                          |
| 融球连接        | `rememberMochiMetaballRenderer` / `drawMochiMetaball` / `proximityFuse` / `MochiMetaballShadow`                                                                                                                                                          | 两块 G2 圆角矩形靠近时用液态颈相连 + 双层影；High/Extra 档 AGSL/SkSL/GLSL；Mid 回退分开画                                          | 可给 `MochiButtonGroup` 式 "-/+" 按钮、底栏药丸与相邻控件联动                  |
| 渐变遮罩 / 边缘模糊 | `Modifier.mochiFadeMask`、`mochiScrollFadeMask`、`MochiFadeAmount`、`mochiProgressiveBlur`、`mochiScrollEdgeBlur`、`MochiSmoothGradient`                                                                                                                      | 顶栏模糊 `MochiScrollEdge` 四样式参数见 4.2                                                                        | FitNote 已有 AGSL 版 `ProgressiveBlurFade/TopBlur`，功能重叠          |
| 柔和投影        | `DrawScope.drawMochiShadow`（ambient + key 两层解析高斯，±0.5/255 抖动）                                                                                                                                                                                            | `MochiShadows` 7 档                                                                                       | 可借数值给 `Panel`                                                 |
| 液态玻璃        | `rememberMochiBackdrop`、`mochiBackdropSource`、`MochiGlassSurface`、`MochiGlassCapsule`、`MochiGlassGroup`、`MochiGlassItem`、`MochiGlassBlobs`、`MochiVibrant`                                                                                                | Regular/Thick/Frosted；`spacing 8dp` 内融合；adaptive 亮度取样；`GlassMotionWhile` 运动档                             | 不换；可借 `MochiGlassGroup` 的 "相邻玻璃融合" 思路做底栏 + 弹窗过渡               |
| 内容变换        | `MochiBlurCrossfade`、`MochiBlurText`、`MochiBlurVisibility`、`MochiBlurRevealText`、`MochiBlurPortal`、`MochiProgressiveImage`、`MochiCounterText`、`MochiDigitWheel`、`MochiStreamingText`、`MochiFlyInText`、`MochiMorphIcon`、`MochiBounce`、`mochiBlur(缓存/降采样)` | 模糊替换五预设；数字滚动；流式文字；图标轮廓配对变形                                                                               | **高价值**：替换 FitNote 零散 `AnimatedContent` 淡入缩放；数字滚动；图标变形        |
| 越界回弹        | `ProvideMochiOverscroll`、`MochiOverscrollFactory`、`rememberMochiOverscrollEffect`、`Modifier.mochiContainedScroll`、`MochiScrollDefaults.flingBehavior`；`MochiOverscrollSpec(rubberBand 0.65, stiffness 150, dampingRatio 1)`；减速 0.998 / 0.99              | 指数饱和越界 \`visible (x)=sign (x)・d・(1−e^{−                                                                  | x·c/d                                                         |
| 滚动效果        | `mochiScrollIndicator`、`mochiScrollTransition`、`MochiStretchyHeader`、`mochiVelocityBlur`                                                                                                                                                                 | 淡入淡出 / 长按拖动 / 速度模糊                                                                                       | 可选                                                            |
| 图标符号        | `MochiSymbol`、`MochiVariableColorSymbol`、`Modifier.mochiSymbolEffect`（Bounce/Pulse/Breathe/Rotate…）、`MochiSymbolReplaceStyle`（DownUp/UpUp/OffUp/Magic）                                                                                                   | `Bounce` 曲线；减弱动态改明暗                                                                                      | 底部 Tab 选中 / 训练开始图标可借                                          |
| 隐私遮罩        | `MochiPrivacy`、`MochiPrivacyDefaults`、`PrivacyPalette`、`PrivacyShaders`                                                                                                                                                                                  | 点云颗粒显隐，弹簧过渡可打断；旧机简化                                                                                      | 分享图 / 身体数据可选                                                  |
| 主题揭开        | `MochiThemeRevealHost` + 两种屏幕级过渡                                                                                                                                                                                                                         | PixelCopy 截图（API 26+）、羽化、减弱动态直接切                                                                         | FitNote `ThemeReveal` 已有 1000ms 圆形扩散；可借 "边缘羽化" 与 PixelCopy 实现 |
| 形状          | `MochiRoundedRectangle`、`MochiCapsule`、`MochiSuperellipse`、`MochiPolygon`、`MochiExpressiveShapes`（40 个）、`rememberMochiMorphShape`、`MochiMorphBox`、`MochiMorphIndicator`、`MochiConcentric`、`MochiBorder`、`MochiSurface`/ 分隔线                              | G2 连续圆角；形状弹簧变形（默认 `MochiShapeMorphDefaults.Spring`）；圆角动画 `CornerSpring`                                  | 圆角升级；加载指示器 `MochiMorphIndicator`                              |
| 触觉          | `MochiHaptics`（`IosLike` 等 profile）                                                                                                                                                                                                                      | 刻度 / 确认触感                                                                                                | FitNote 目前几乎没有触觉反馈 → 可借                                       |
| 图形档位        | `MochiGraphics`（`High/Mid/Extra`、`blurScale`、`glslEnabled`、`legacyFullLiquidGlass`）                                                                                                                                                                      | 统一降级开关                                                                                                   | FitNote minSdk 33 只需 High 档                                   |



***

## 5. 动效 Token 数值对照与重标定建议

换算口径：`response = 2π/√stiffness`，`越界百分比 = e^(−ζπ/√(1−ζ²))`（ζ<1 时）。



| FitNote 现有弹簧                                                                 | ζ / k                      | response     | 越界          | mochi 最接近档                                             | 结论与建议                                                 |
| ---------------------------------------------------------------------------- | -------------------------- | ------------ | ----------- | ------------------------------------------------------ | ----------------------------------------------------- |
| `springBouncy`（Motion.kt）                                                    | 0.5 / 300                  | 0.363s       | 16.3%       | `Bounce`（0.34 / 0.55）0.340s / 12.6%                    | 统一改为 `Bounce`；16% 过冲略 "果冻"，12.6% 更贴近 iOS              |
| `springSnappy`（Motion.kt）                                                    | 1.0 / 1000                 | 0.199s       | 0%          | `QuickSettle`（0.16 / 1.0）0.160s                        | 统一改为 `QuickSettle` 或保留 0.199s 作 "Snackbar / 面板进出" 专用  |
| `springSharedElement`（Motion.kt）                                             | 1.0 / 300                  | 0.363s       | 0%          | `Settle`（0.28 / 1.0）0.280s / `Page` 0.42s              | 共享元素标题可改 `Settle`（更跟手）                                |
| `InteractiveHighlight` 按压 / 位置                                               | 0.5 / 300（阈值 0.001）        | 0.363s       | 16.3%       | `PressDown` 0.22 / 0.62；`PressRelease` 0.38 / 0.62     | 按下用 `PressDown`（更快起）、松手用 `PressRelease`（8.4% 过冲）      |
| `DampedDragAnimation` 值 / 按压                                                 | 1.0 / 1000                 | 0.199s       | 0%          | `QuickSettle`                                          | 可用 `Control`（0.34 / 0.86，过冲 0.5%）让滑杆落位更有 "重量"         |
| `DampedDragAnimation` scaleX / scaleY                                        | 0.6 / 250；0.7 / 250        | 0.397s       | 9.5% / 4.6% | `PressRelease`（0.38 / 0.62）0.380s / 8.4%               | 合并为一条 `PressRelease`                                  |
| `InteractiveHighlight` 按压 `spring(0.5,300,0.001)`                            | 同 springBouncy             | 0.363s       | 16.3%       | `PressDown` / `PressRelease`                           | 同上                                                    |
| 滑杆速度挤压 `spring(0.5,300)`                                                     | 0.5 / 300                  | 0.363s       | 16.3%       | `MochiFollowSpring(0.26, 0.62)`（拉伸弹簧）                  | 改拉伸 `0.26 / 0.62`；值弹簧改 `MochiFollowSpring(0.2, 0.82)` |
| `LiquidGlassFilterChip` 选中 `spring(0.62,420)`                                | 0.62 / 420                 | 0.307s       | 8.4%        | `Control`（0.34 / 0.86）或 `PressRelease`                 | 可保留（已很接近 mochi 手感）                                    |
| `LiquidGlassFilterChip` 缩放 `spring(0.5,550)` / 备份玻璃主按钮 `(0.5,550)`           | 0.5 / 550                  | 0.268s       | 16.3%       | `Bounce` 或 `PressDown/PressRelease`                    | 改 `PressDown→PressRelease`                            |
| 日历今日胶囊 `(0.55,520)`、备份历史行 `(0.6,520)`、Sheet 选项 `(0.55,520)`、液态球 `(0.52,520)` | 0.52–0.6 / 520             | 0.276s       | 9.5–14.8%   | `Bounce` / `Control`                                   | 统一为 `Bounce`（按压缩放）与 `Control`（选中 / 落位）两档              |
| 统计部位排序浮起 `(0.72,400)`、降级药丸 `(0.72,360)`、排序行 `(0.78,420)`                     | 0.72–0.78 / 360–420        | 0.306–0.331s | 2.0–3.8%    | `Control`（0.34 / 0.86）                                 | 统一为 `Control`                                         |
| 排序行落位 `spring(0.82,520,0.5)`、浮起 `spring(0.78,520,0.001)`                     | 0.78–0.82 / 520            | 0.276s       | 1.1%        | `Control` / `Settle`                                   | 统一为 `Control`                                         |
| `SpringOverscrollEffect` `DampedSpringSpec(0.5s, 0.16)`                      | ω=12.566 → k≈157.9；ζ≈0.84  | 0.500s       | 0.77%       | `MochiOverscrollSpec(stiffness 150, dampingRatio 1.0)` | 直接换 mochi 回弹（见 §7 S-2）                                |
| 墙钟 tween：`PageTabSlide 320ms`                                                | EmphasizedDecelerate       | —            | —           | `Page` 0.42s（弹簧，可中断，按进度）                               | **保留 tween**：顶页轻推是进度驱动、需与底栏药丸逐帧 handover，不能换弹簧        |
| 墙钟 tween：`PagePushIn 280 / PopOut 240ms`                                     | Emphasized                 | —            | —           | `Present` / `Page`                                     | **保留 tween**：与 NavHost 占位、系统返回手势时序强绑定                 |
| 墙钟 tween：`Fast 120 / Base 220 / Slow 320`                                    | FastOutSlowIn              | —            | —           | `Fade 150` / `FadeOut 120`                             | 可保留；透明度类按 mochi 规则 "进场用 Fade、退场用 FadeOut"             |
| 主题揭开 `1000ms CubicBezier(0.25,0,0.15,1)`                                     | —                          | —            | —           | `MochiThemeRevealHost`（PixelCopy + 羽化）                 | 保留 FitNote 实现，可加羽化                                    |
| 容器变换 `500ms（进）/ 450ms（出）`，`SharedContainerPop 450`                           | `CubicBezier(0.4,0,0.2,1)` | —            | —           | `Present`                                              | 保留（与共享元素内容 50ms 错峰强绑定）                                |
| `StaggerItem 180 / Step 40`                                                  | tween                      | —            | —           | `Settle`（180ms 处约 0.9 进度）                              | 可保留 tween（需要总时长可预测）                                   |
| 柱状图 `420 / step 45 / max 750ms`、折线 `600ms`                                   | EmphasizedDecelerate       | —            | —           | `Settle` / `Page`                                      | 保留（自定义生长动画）                                           |
| `MochiLoadingButton`、`MochiToast 2200`、`MochiBanner 2800`、`MochiUndo 5000`   | —                          | —            | —           | —                                                      | 新引入时长，记入 `Motion.kt`                                  |

**建议落地形态（**`Motion.kt`**）**：



```
// 与 mochi 1:1 的 response/damping 档位（FitNote 仍用 Compose spring）
private fun <T> mochiSpring(response: Float, damping: Float, threshold: T) =
    spring(dampingRatio = damping, stiffness = (2f * PI.toFloat() / response).pow(2) * 1f)

object Motion {
    val Page = mochiSpring(0.42f, 1f, 0.0005f)
    val Present = mochiSpring(0.42f, 0.86f, 0.0005f)
    val Control = mochiSpring(0.34f, 0.86f, 0.0005f)
    val Settle = mochiSpring(0.28f, 1f, 0.0005f)
    val QuickSettle = mochiSpring(0.16f, 1f, 0.0005f)
    val Bounce = mochiSpring(0.34f, 0.55f, 0.0005f)
    val PressDown = mochiSpring(0.22f, 0.62f, 0.0005f)
    val PressRelease = mochiSpring(0.38f, 0.62f, 0.0005f)
    // 保留 FitNote 专有
    val Fast = tween<Float>(120, easing = FastOutSlowInEasing)
    val Base = tween<Float>(220, easing = FastOutSlowInEasing)
    val Slow = tween<Float>(320, easing = FastOutSlowInEasing)
    val PageTabSlide = 320; val PagePushIn = 280; val PagePopOut = 240
    val SharedContainer = 500; val SharedContainerPop = 450
}
```

> 换算时注意 mochi 的阈值是绝对像素 
>
> `0.0005`
>
> （部分组件按尺寸传入）。FitNote 现有阈值多为默认 
>
> `0.01`
>
>  或像素 
>
> `0.001/1px/0.5px`
>
> ，换档后尾段会变长一点，属于预期。



***

## 6. 玻璃与材质体系：对照与取舍



| 维度   | FitNote（Kyant Backdrop 2.0.2）                                                                                                           | mochi（自研玻璃引擎 + Kyant Backdrop）                                                                                                                                                               | 取舍                                                                                                  |
| ---- | --------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------- |
| 效果组合 | `vibrancy → blur(r) → lens(h, a, depthEffect, chromaticAberration)` + `highlight`（rim 渐变 + 2% 屏亮）+ `shadow` + `innerShadow(10dp 白 18%)` | 折射着色器（棱镜 / 渐变 / 压扁）+ 邻近玻璃融合（`MochiGlassGroup`，spacing 8dp）+ 亮度自适应 + 三档样式 Regular/Thick/Frosted + 运动档 / 静止档（`GlassMotion`）                                                                    | 保留 FitNote；理由：IME 降级、静态磨砂、底栏 `BottomBarGlass` 子组合跳过重组都已调优，性能经验（`fitnote-perf-keep-liquid-glass`）基于此 |
| 采样源  | `LocalGlassBackdrop`（整页各层） + `LocalSurfaceBackdrop`（环境底） + 页内显式 `rememberCombinedBackdrop`；每个玻璃从 `backdrop` 取已录制图层                      | `rememberMochiBackdrop` 自动采集窗口；`mochiBackdropSource` 供子树；`MochiVibrant` 只取色                                                                                                                  | 不换                                                                                                  |
| 降级   | `!isRuntimeShaderSupported` 或 `reduceTransparency` → `fallbackColor`；键盘弹出 → `fitStaticGlassSurface`（渐变磨砂保持观感）                           | `MochiGraphics` 档位（High/Mid/Extra）× API 级别回退（33+ AGSL，31–32 RenderEffect 毛玻璃，29–30 GLSL，23–28 实色）                                                                                            | FitNote minSdk 33，只走 AGSL，不需要 mochi 的旧机分支                                                           |
| 可借鉴  | —                                                                                                                                       | ① `GlassRole` 三档（Regular/Thick/Frosted）把 FitNote 各玻璃参数归类，减少散落的硬编码；② `MochiGlassGroup` 相邻玻璃融合（底栏药丸 ↔ 底栏底板、弹窗 ↔ 底栏）可做实验；③ `GlassMotion` 的 "运动档降低精度、停稳后重绘一次" 与 FitNote 底栏 "非交互时贴图缓存" 思路相同，可互相印证 | ★★ 实验性                                                                                              |



***

## 7. 逐项移植评估矩阵（核心）

图例：**S = 强烈建议（低风险高收益，先做）**；**A = 建议**；**B = 可选 / 需改造成本**；**C = 不建议**。

工作量：XS <半天，S ≈ 1 天，M ≈ 2–3 天，L ≈ 4–5 天，XL> 1 周。"mochi 参考" 列给的是源文件相对路径（`mochi-compose/src/commonMain/kotlin/ui/feice/mochi/` 下）和行数。

### Tier S：空白补齐，直接做



| #   | 能力                | FitNote 现状                                                                    | mochi 参考                                                                                                                                                      | 建议做法                                                                                                                                                          | 风险                                                                                                                        | 工作量  |
| --- | ----------------- | ----------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------- | ---- |
| S-1 | 普通控件按压反馈（高光 + 形变） | 只有玻璃按钮有 `InteractiveHighlight`；`Panel`、`GlassPanel`、`M3 Card/Button`、列表行无按压动效 | `effect/glow/MochiGlow.kt`(441)、`GlowAgsl.kt`(47)、`MochiPressIndication.kt`(175)、`effect/elastic/MochiPressDeform.kt`(238)、`gesture/MochiPressRhythm.kt`(121) | 引入依赖后给 `Panel`、`GlassPanel`、`GlassSearchField`、保存 / 提交等 M3 按钮统一挂 `Modifier.mochiPressGlow(state, shape)` + `Modifier.mochiPressDeform()`；滚动容器内自动获得 90ms 等待防误触 | 低：不消费事件，不改布局；需给 `mochiPressGlow` 的白色高光调成 FitNote 主色（`MochiGlowSpec(color=...)`）                                           | S    |
| S-2 | 越界回弹物理            | `SpringOverscrollEffect`：阻尼弹簧 0.5s/0.16 / 上限 32dp；`ComposeLtrPx(v)` 单位换算      | `effect/overscroll/MochiOverscroll.kt`(240) + `cresto/OffsetOverscrollEffect.kt`(431) + `WheelScrollInput.kt`(64)                                             | 全 App `ProvideMochiOverscroll()` 替换 `rememberSpringVerticalOverscrollEffect`；内嵌滚动用 `mochiContainedScroll`；列表统一 `MochiScrollDefaults.flingBehavior()`          | 低–中：需回归 "列表回弹幅度 / 惯性时长"；mochi 无 32dp 硬上限但指数饱和（rubberBand 0.65）观感接近；`OffsetOverscrollEffect` 来自 Cresto（Apache-2.0），拷贝需保留署名 | S    |
| S-3 | 数字滚动              | 训练计时、组数、重量、统计、备份进度全部 `Text` 直切                                                | `effect/content/MochiCounterText.kt`(190)、`MochiDigitWheel.kt`(479)、`stat/MochiStat.kt`(265)                                                                  | 训练页组数 / 重量 / 休息读数 → `MochiCounterText`（改变时逐位滚动）；统计页大数字 → `MochiStat`                                                                                          | 低：纯展示，等宽数字需配 `MochiTheme` 或自传 `TextStyle`                                                                                 | S    |
| S-4 | 内容切换模糊过渡          | 主题行 / 编辑按钮等零散用 `AnimatedContent + fadeIn + scale(0.55f)`                      | `effect/content/MochiBlurTransition.kt`(451)（5 预设）                                                                                                            | 用 `MochiBlurTransition(preset = ...)` / `MochiBlurCrossfade` 替换几处 `AnimatedContent`；配合 `rememberMochiCachedBlur`(355) 控制开销                                    | 低–中：每帧额外离屏渲染，同屏只放 1–2 处                                                                                                   | S    |
| S-5 | Toast 队列 + 撤销     | `TransientMessagePill` 2400ms，单条，无进出动画                                        | `basic/MochiToast.kt`(584)、`ToastTimeout.kt`(52)、`ToastAppearance.kt`(25)、`MochiUndoToastDefaults.kt`(16)                                                     | 替换 `TransientMessagePill` 与零散 `Toast/Snackbar`；删除模板 / 训练记录可用 `undo`（5000ms，按住暂停）                                                                              | 低：需在根部放 host；颜色映射到 FitNote `inverseSurface`                                                                               | S    |
| S-6 | 步进器 / 成对按钮融球      | 重量「-」/「+」是两个独立 `LiquidGlassIconButton`；休息时长等滑杆                                | `basic/MochiStepper.kt`(155)、`basic/ButtonGroupState.kt`(455)、`effect/metaball/MochiMetaball.kt`(744)                                                         | 方案 1：直接用 `MochiStepper`；方案 2：保留玻璃皮肤，只把 `ButtonGroupState` 按压时的融球颈移植过来                                                                                         | 低（方案 1）/ 中（方案 2 要接 AGSL）                                                                                                  | XS–M |
| S-7 | 长按确认              | 清空数据 / 退出登录等只有 AlertDialog 二次确认                                               | `basic/MochiHoldButton.kt`(282)                                                                                                                               | 危险操作改用 `MochiHoldButton`（1200ms 填充 + 松手 `stiffness 300` 退回）                                                                                                   | 低：需配 `MochiHaptics` 触感                                                                                                    | XS   |
| S-8 | 动效 Token 统一       | 6 套按压弹簧 + 5 套浮起弹簧散落各文件                                                        | `anim/MochiMotionTokens.kt`(106)、`anim/MochiMotionScheme.kt`、`anim/MochiMotions.kt`                                                                           | 按 §5 重写 `Motion.kt`，把 `LiquidGlass*.kt` 里的硬编码替换为 `Motion.PressDown/PressRelease/Bounce/Control/Settle`                                                        | 低：纯参数替换，安装后需逐页目检                                                                                                          | S    |

### Tier A：建议做（体验提升明显）



| #    | 能力                         | FitNote 现状                                   | mochi 参考                                                                                                                           | 建议做法                                                                                                                                                                                      | 风险                                                                        | 工作量 |
| ---- | -------------------------- | -------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------- | --- |
| A-1  | 滑杆行为升级（吸附 / 中点 / 橡皮筋 / 果冻） | `LiquidGlassSlider` 只支持连续值                   | `basic/MochiSlider.kt`(569)、`MochiStepSlider.kt`(305)、`MochiListSliderRow.kt`(215)、`effect/elastic/MochiElastic.kt`(348)           | 把 `steps`（刻度点）、`origin`（中点填充）、`detents`（磁性吸附 `DetentPull 0.025`）、越界 `MaxStretch 10dp` 橡皮筋、`gel 0.6` 果冻与触觉移植进 `LiquidGlassSlider`；休息时长设置可新增 `MochiStepSlider` 或 `MochiListSliderRow` 玻璃皮肤版 | 中：`LiquidGlassSlider` 目前只靠 `DampedDragAnimation`，要加 "值→吸附→回弹" 状态机，需回归连续拖动 | M   |
| A-2  | 分段控件拖尾 + 字重交叉              | `GlassSegmentedTabs` 药丸是 "跳到新位置"（单胶囊跟手），字重不变 | `basic/MochiSegmentedControl.kt`(484)                                                                                              | 搬运 trail 拖尾与 "字重双层叠放连续交叉"，颜色已用折射 tint 保持不变                                                                                                                                                | 中：折射文字需按 trail 进度重着色                                                      | M   |
| A-3  | 开关果冻拉伸 + 越中线触感             | `LiquidGlassToggle` 只有按压透镜，无拉伸与触感            | `basic/MochiSwitch.kt`(543)                                                                                                        | 在 `DampedDragAnimation` 里加 `velocity → gel 0.6` 的 X 拉伸 / Y 收窄（`Modifier.mochiJelly` 可直接用）；中点 `MochiHaptics` 轻震                                                                            | 低                                                                         | S   |
| A-4  | 下拉菜单进出动画                   | `GlassDropdown` 菜单瞬现、箭头默认弹簧                  | `basic/menu/DropdownMorph.kt`(330)、`DropdownOverlay.kt`(1677)、`MochiDropdownDefaults.kt`(253)；`anim/MochiMotions.kt` 的 `Ios27Menu` | **不搬整套 morph**；用 `Pop` 弹簧 + 120ms 淡出 + 选中行指示块滑动给 `GlassDropdown` 菜单加进出（`animateEnterExit`）                                                                                                | 低                                                                         | S   |
| A-5  | 表单 focus / 校验失败抖动          | `GlassInputField` 无任何动效                      | `basic/MochiTextField.kt`(779)、`TextFieldParts.kt`(394)、`basic/MochiIntField.kt`                                                   | focus 描边 `tween(160)`；校验失败 `inputShake = spring(0.16, 1100)`；`MochiIntField + MochiKeypad` 用于训练组录入                                                                                        | 低–中                                                                       | M   |
| A-6  | 数字键盘组件                     | 训练组录入用系统键盘                                   | `basic/MochiKeypad.kt` + `MochiIntField.kt`                                                                                        | 训练页重量 / 次数 / 休息时长录入换 `MochiIntField(keypad)`，配玻璃底                                                                                                                                         | 中：要适配训练页输入焦点与键盘避让                                                         | M   |
| A-7  | 图标动效                       | 底栏选中是 "折射变色"，其余图标静态                          | `effect/symbol/MochiSymbolEffect.kt`(156)、`SymbolCurves.kt`(279)、`effect/content/MochiMorphIcon.kt`(561)                           | 底栏选中图标可用 `MochiMorphIcon` 或 `MochiSymbolEffect(Bounce)`；训练开始 / 结束图标、备份成功图标                                                                                                                | 低–中：需提供轮廓配对（lucide 图标库可引 `mochi-icons`）                                   | M   |
| A-8  | 剩余 M3 AlertDialog 统一       | 约 24 处 `AlertDialog/Dialog` 直接用系统窗口          | `basic/MochiDialog.kt`(967)、`MochiConfirmationDialog.kt`(121)                                                                      | 统一改 `GlassDialog`，并吸收 mochi 的 `onDismiss(reason)`（Action/OutsideTap/Back）与 `holdToConfirm`；保留 FitNote 右上角圆形 × 约定                                                                          | 中：24 处调用要改签名，需逐个回归                                                        | M   |
| A-9  | 分段 / 芯片 / 输入框的按压形变         | 仅玻璃按钮有                                       | 同 S-1                                                                                                                              | 给 `LiquidGlassFilterChip` 的实体分支、`GlassPanel(onClick)`、`GlassDropdown` 触发胶囊也挂 `mochiPressDeform`                                                                                           | 低                                                                         | S   |
| A-10 | G2 连续圆角                    | `RoundedCornerShape(24/30/44/18/16dp)` 散落    | `shape/G2Shape.kt`(232)、`MochiContinuity.kt`(1031)、`MochiConcentric.kt`(82)、`basic/MochiShapes.kt`                                 | 新增 `FitNoteShapes` 对象用 `MochiRoundedRectangle(dp)`（或 kyant shapes 同源连续圆角），替换 `GlassDialog(30)`、`GlassSheetHost(44)`、`Panel/GlassPanel(24)`、`GlassDropdown 菜单(18)`、`GlassInputField(16)`   | 低：只换 Shape；需目检截图（刘海 / 嵌套圆角用 `MochiConcentric` 算内圆角）                       | S   |
| A-11 | 触觉反馈                       | 几乎没有                                         | `haptics/MochiHaptics.kt`（IosLike profile）                                                                                         | 开关过中点、滑杆过档、长按确认、选中芯片、完成一组时加轻震                                                                                                                                                             | 低：需确认用户机型触感策略                                                             | S   |

### Tier B：可选 / 需改造或评估后再定我看了一下你给的这个文档里面，S档的业界没它物理，我们目前不是已经有了吗？就是S2这个业界没它物理。然后然后



| #    | 能力                     | FitNote 现状                                 | mochi 参考                                                                                                              | 建议                                                                                                             | 工作量 |
| ---- | ---------------------- | ------------------------------------------ | --------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------- | --- |
| B-1  | 底部面板多档位 + 拖拽 + 预测性返回缩放 | `GlassSheetHost`：单档、无拖拽、BackHandler        | `basic/MochiSheet.kt`(1795)、`MochiSheetState.kt`(160)、`SheetGeometry.kt`(94)、`SheetBackdropShape.kt`(176)             | 保留 `GlassSheetHost`，只补：拖拽关闭把手（跟手位移 + `Control` 回弹）、API 34+ 预测性返回缩放（最大 90%）、半屏玻璃 / 全屏不透明                        | L   |
| B-2  | 列表高度动画 + 懒加载项动画        | `AnimatedCardEnter` / `AnimatedSetRow` 已自研 | `effect/content/MochiAnimateHeight.kt`(153)、`list/MochiAnimatedLazyItems.kt`(69)                                      | 用 `mochiAnimateHeight` 替换 `animateContentSize`（并遵守它 `enabled=false` 的场景约定）；模板 / 动作库列表用 `MochiLazyItemDefaults` | M   |
| B-3  | 长按上下文菜单                | 动作行只有左滑                                    | `basic/MochiContextMenu.kt`、`MochiPopover.kt`(549)                                                                    | 动作卡 / 日历日长按菜单 + 预览                                                                                             | M   |
| B-4  | 滚筒选择器（休息时长 / 提醒时间）     | M3 `TimePicker`/ 滑杆                        | `picker/MochiWheelPicker.kt`(502)、`picker/MochiDateTime.kt`(1255)                                                     | 休息时长改滚筒（1:00–5:00）；训练提醒时间                                                                                      | M   |
| B-5  | 方向 / 部位索引条             | 无                                          | `list/MochiIndexBar.kt`                                                                                               | 动作库按首字母 / 部位快速索引                                                                                               | S   |
| B-6  | 图表选择手势（其余项淡化 0.3）      | 统计图表点击选中未淡化                                | `chart/MochiBarChart.kt`(326)、`MochiLineChart.kt`(513)                                                                | 只搬交互语义：选中柱 / 点其余项 `alpha 0.3`，数据注解放柱顶                                                                          | S   |
| B-7  | 分享 / 通知卡堆              | `PrivateShareSheet` 套 `GlassDialog`        | `basic/MochiShareSheet.kt`(541)、`basic/MochiCardStack.kt`(435)                                                        | 分享面板重排参考；通知中心顶部卡堆                                                                                              | M   |
| B-8  | 更新日志 / 协议 Markdown     | 自绘文本                                       | `mochi-markdown` 模块、`docs/zh_CN/components/markdown.md`                                                               | 直接引 `mochi-markdown`（需 `MochiTheme` 包裹）                                                                        | S   |
| B-9  | 主题揭开羽化                 | `ThemeReveal` 1000ms 圆形，硬边 18% 软边          | `effect/content/MochiThemeReveal.kt`(518)、`MochiBackdrop` PixelCopy                                                   | 保留 FitNote 实现，只加边缘羽化（或对照其 PixelCopy 抓帧兼容性）                                                                     | M   |
| B-10 | 平板 / 宽屏形态              | 无（手机单列）                                    | `navigation/MochiTabScaffold.kt`（≥600dp → Rail）、`MochiListDetailScaffold.kt`（840dp → 85/15 视图）、`MochiSidebar.kt`(644) | 若做平板：借其断点与 Rail 样式；否则跳过                                                                                        | L   |
| B-11 | 表单错误抖动以外的内容动效合集        | —                                          | `MochiStreamingText.kt`(136)、`MochiFlyInText.kt`(686)、`MochiBounce.kt`(122)、`MochiBlurRevealText.kt`(562)             | 训练完成庆祝文字、备份完成提示可小范围尝试                                                                                          | S   |
| B-12 | 隐私遮罩                   | 无                                          | `effect/privacy/MochiPrivacy.kt`(960)                                                                                 | 分享图遮盖体重 / 身高数字                                                                                                 | M   |
| B-13 | 加载中按钮                  | 上传 / 恢复备份按钮文案变 "上传中…"                      | `basic/MochiLoadingButton.kt`                                                                                         | 保持宽度 + 转圈；或用 `MochiMorphIndicator.kt`(327)                                                                     | XS  |

### Tier C：不建议移植（保留 FitNote 自研 / 冲突 / 收益低）



| #    | 对象                                                                                                                                                      | 原因                                                                                                                                                                                                             |
| ---- | ------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| C-1  | `MochiTheme` 整套替换 FitNote 主题                                                                                                                            | FitNote 仍大量使用 Material3 组件与 `MaterialTheme.colorScheme`；整套换 `MochiColorScheme` 要重写所有页面取色并重做 `Type.kt`，收益仅是配色代码更统一                                                                                              |
| C-2  | `MochiNavHost / MochiNavDisplay / MochiPageTransition`                                                                                                  | FitNote 已深度定制：`NavHost(24 routes)` + 顶页保活 / 预组合 + 底栏药丸外部进度驱动 + 共享元素 `WorkoutShareOverlay` + `PagePushHold/ReturnTakeover` 时序。mochi 导航是另一套 `MochiNavigator`，换 = 重写 `FitNoteRoot.kt`（2100 行）与所有 `SharedAxis` 调用点 |
| C-3  | `MochiTabScaffold / MochiTabBar / MochiGlassTabBar` 替换 `LiquidBottomBar`                                                                                | FitNote 底栏已实现：选中药丸折射文字、页进度 handover、按压 `1+16dp/宽`、拖动切页整条反向偏移、`BottomBarGlass` 子组合跳过重组（性能关键）。mochi 底栏是另一套状态机（`TabBarState.kt` 397 行 + `MochiGlassTabBar.kt` 1298 行），替换后要重接顶页轻推与药丸 handover                      |
| C-4  | `MochiGlassSurface/MochiGlassGroup/MochiBackdrop` 替换 Kyant Backdrop 玻璃层                                                                                 | FitNote 的 IME 降级、静态磨砂、减透明度回退、`LocalSurfaceBackdrop` 组合采样都已调好且经过掉帧排查；mochi 玻璃更重（自适应取样 + 融合）                                                                                                                     |
| C-5  | `MochiButton(Tonal/Glass)、MochiIconButton` 替换 `LiquidGlass*`                                                                                            | FitNote 的玻璃皮肤（tint/Surface 双皮肤、compact 规格、按压 1+4dp / 高 跟手、选中透镜）已是项目设计语言；mochi 外观是纯色 / 另一套玻璃，替换只会让界面不统一                                                                                                         |
| C-6  | `MochiSlider / MochiSwitch / MochiSegmentedControl / MochiChip` 替换 `LiquidGlassSlider / LiquidGlassToggle / GlassSegmentedTabs / LiquidGlassFilterChip` | 同上；**只搬行为参数**（见 A-1/A-2/A-3）                                                                                                                                                                                   |
| C-7  | `MochiCalendar` 替换 FitNote 日历                                                                                                                           | FitNote 日历有训练标记、纪念日、今日胶囊共享元素源、周 / 月 / 连续布局、TopTab 进度联动，是业务核心                                                                                                                                                   |
| C-8  | `MochiBarChart/LineChart/SectorChart` 替换自研统计图                                                                                                           | FitNote 图表有基线、"全部 / 部位趋势"、柱顶注释、生长时序 (420/45/750ms) 与页面错峰重播协议                                                                                                                                                   |
| C-9  | `MochiComposerBar / MochiMessageBubble / MochiBrowserSheet / MochiDesktopWindow / MochiRadialMenu / MochiSpotlight / MochiColorPicker`                  | FitNote 无对应场景                                                                                                                                                                                                  |
| C-10 | `mochi-nothing` / `mochi-ios` 外观包、`mochi-navigation3`、`mochi-nav-typed`                                                                                 | 无场景（FitNote 不是 Nothing 风格、不用 Navigation3、路由是字符串）                                                                                                                                                               |
| C-11 | 整套 `MochiDropdown`（DropdownOverlay 1677 行 + Morph 330 + Geometry 253 + Scroll 273）                                                                      | 样式是 mochi 纯色 / 玻璃面板，与 `GlassDropdown` 的 `GlassPanel` 皮肤不一致；体量大；只借进出动画（A-4）                                                                                                                                     |



***

## 8. 集成方式、依赖与兼容性

### 8.1 三种落地方式对比



| 方式                 | 做法                                                                                                                     | 优点                                    | 缺点                                                                                                                                                                                                                                                              | 适用                                 |
| ------------------ | ---------------------------------------------------------------------------------------------------------------------- | ------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------- |
| **A. 只借参数 / 算法**   | 不改依赖，按 §5 重写 `Motion.kt`；手写 / 改写越界系数、按压高光衰减、果冻参数                                                                       | 零依赖、零包体、零许可风险                         | 新组件（CounterText/Toast/Stepper/TextField 等）要自己写                                                                                                                                                                                                                  | Phase 1、以及 C 类所有条目                 |
| **B. 拷贝单个源文件**     | 把需要的 `effect/*` 文件（Android 变体 `*.android.kt`）拷进 `app/src/main/java/ui/feice/mochi/...` 或改包名                            | 可控、可按需裁剪；不用引整个库                       | **许可义务**：文件均带 Apache-2.0 头，需保留版权声明；`OffsetOverscrollEffect` 来自 Cresto（Kyant & Nevoit, Apache-2.0）、玻璃 / 融球来自 liquid.refract.im（Kyant, Apache-2.0）、形状来自 Capsule（Kyant, Apache-2.0）、图标来自 Lucide（ISC）；`local.properties` 的 `mochi.license=commercial` 只对闭源分发有效，不能去头 | Phase 1 的 S-2（越界）若不想引依赖            |
| **C. 引入 Maven 依赖** | `implementation("io.github.feice11:mochi-compose:0.7.1")`（+ 可选 `io.github.feice11:mochi-icons:0.7.1`、`mochi-markdown`） | 一次接入即可用 `effect.*` 全部工具与独立组件；后续可跟版本升级 | 引入 4+ 个传递依赖；包体 / 构建时间增加；需要 `MochiTheme` 才能拿到正确颜色 / 字体；与 FitNote 传递依赖版本需要验证                                                                                                                                                                                      | Phase 2 起（S-1/3/4/5/7、A-5/6/7、B 类） |

### 8.2 依赖兼容性检查清单（方式 C 必做）



| 项                                                | FitNote                              | mochi 0.7.1 声明                                                                            | 判断与动作                                                                                                                                                                          |
| ------------------------------------------------ | ------------------------------------ | ----------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Kotlin                                           | 2.4.21                               | 2.3.21                                                                                    | 2.4 编译消费 2.3 元数据 OK                                                                                                                                                            |
| AGP                                              | 9.5.0                                | 9.0.1                                                                                     | 库是 AAR，OK                                                                                                                                                                      |
| compileSdk / minSdk                              | 37.2 / 33                            | 36 / 23                                                                                   | OK（minSdk 33 使旧机分支成死代码，R8 可裁）                                                                                                                                                  |
| Compose BOM                                      | 2026.02.01                           | 2026.02.00                                                                                | OK；`org.jetbrains.compose.*:1.12.2` 在 Android 上映射到 androidx 产物                                                                                                                 |
| **Kyant Backdrop**                               | `io.github.kyant0:backdrop:2.0.2`    | Android 目标 `implementation(kyant.backdrop 1.0.6)`；common `kyant.backdropCmp 2.0.1`        | ⚠️ Gradle 解析冲突时取最高 2.0.2。需 `./gradlew :app:dependencies --configuration releaseRuntimeClasspath \| findstr backdrop` 确认无 1.0.6 残留；并在真机冒烟 mochi 的玻璃相关路径（若不使用 mochi 玻璃则影响面几乎为 0） |
| **Kyant Shapes**                                 | 1.2.1                                | 1.1.0                                                                                     | 取 1.2.1，需检查 `Capsule()` 旧参数 `smoothing`/`capRounding` 是否已移除（失败就改 `capRounding = 1f` 并清 lambdas），并目检圆角                                                                          |
| kotlinx-collections-immutable                    | 未引入                                  | `api:0.5.2`（`MochiTabItem` 等用 `ImmutableList`）                                            | 会被自动带入，OK                                                                                                                                                                      |
| androidx.graphics.shapes                         | 未引入                                  | `1.1.0`（implementation）                                                                   | 自动带入，OK                                                                                                                                                                        |
| material-kolor utilities                         | 未引入                                  | `4.1.1`（implementation）                                                                   | 自动带入，OK                                                                                                                                                                        |
| navigationevent / backhandler / activity-compose | 1.1.0 / 1.12.2 / 1.13.0              | mochi 自带编译期依赖，实际需看 POM                                                                    | 若做版本对齐：`ui-backhandler` 可能与 Compose BOM 的版本不一致，需 `resolutionStrategy` 检查                                                                                                       |
| R8 / 体积                                          | 开 `optimization` 与 baseline profiles | 库自带 `baseline-prof.txt`（自动合并）                                                             | 实测 release APK 增量；如果只用 `effect.*`，R8 会裁掉未用的组件（但 `MochiTheme` 等被引用会带入较多）                                                                                                        |
| 许可                                               | 闭源分发                                 | Apache-2.0 + THIRD\_PARTY\_NOTICES（liquid.refract.im / Cresto / Capsule / miuix / Lucide） | 引依赖无碍；**拷贝源码** 必须保留头部并随包附带声明                                                                                                                                                   |

### 8.3 使用方式 C 时的最小接入骨架



```
// 1) 主题：只提供 Mochi 组件需要的色/字/动效，不替换 FitNote 的 MaterialTheme
@Composable
fun FitNoteMochiTheme(content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    MochiTheme(
        // MochiColorScheme 是 data class（isDark + primary/onPrimary/…/surface/onSurface/surfaceContainer/onSurfaceVariant/inverseSurface/error 等，见 theme/MochiColorScheme.kt）
        colors = MochiColorScheme(
            isDark = dark,
            primary = c.primary, onPrimary = c.onPrimary,
            surface = c.surface, onSurface = c.onSurface,
            surfaceContainer = if (dark) c.surfaceContainerHigh else c.surfaceContainerLowest,
            // ……其余角色按 §2.1 映射到 FitNote palettes
        ),
        // textStyles / shapes / motionScheme / materials 用库默认即可（Bounce/Settle/Control 与 §5 一致）
        content = content,
    )
}
```



```
// 2) 根部：越界回弹一次提供（替换现有 rememberSpringVerticalOverscrollEffect）
ProvideMochiOverscroll { /* NavHost … */ }
```



```
// 3) 普通面板补上按压反馈（签名已核对：mochiPressDeform 不带 shape；mochiPressGlow(state, shape, radius)）
val glow = rememberMochiGlowState()
Box(
    Modifier
        .fitLiquidGlassSurface(shape = shape)
        .mochiPressGlow(glow, shape)          // 高光：Plus 混合，跟手弹簧 0.32/0.78
        .mochiPressDeform()                    // 形变：0.96 + 3dp 跟手（默认 scale/follow）
        .clickable(indication = null, interactionSource = null) { onClick() }
)
```



***

## 9. 推荐路线图



| 阶段                    | 内容                                                                                                                                                                                                                                                                                                                                                    | 退出条件（验收）                                                                                                             |
| --------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------- |
| **Phase 1：零依赖，1–2 天** | S-8 统一 `Motion.kt` 到 mochi 8 档（保留 tween 页转场）；S-2 若不想引依赖可用方式 B 拷 `MochiOverscroll.kt`+`OffsetOverscrollEffect.kt`；A-3 开关果冻拉伸参数（`gel 0.6`，`0.26/0.62` 拉伸弹簧）；A-1 滑杆 `steps/detents/origin/MaxStretch 10dp`；A-4 `GlassDropdown` 菜单 `Pop` 进出 + 箭头 `Settle`；A-11 增加 `MochiHaptics`- 等价轻震                                                                    | 安装到设备后：按压弹簧全部来自 `Motion` 新档；滑杆有刻度吸附；下拉菜单有进出动画；越界手感可达标                                                                |
| **Phase 2：引依赖，3–5 天** | 加 `io.github.feice11:mochi-compose:0.7.1`（+ `mochi-icons`）；跑 8.2 全部检查；S-1 给 `Panel/GlassPanel/列表行/M3 Button` 挂 `mochiPressGlow + mochiPressDeform`；S-3 训练 / 统计数字滚动；S-4 替换 3–5 处 `AnimatedContent`；S-5 换 Toast；S-7 危险操作 `MochiHoldButton`；A-5 `GlassInputField` 抖动；A-10 G2 圆角；A-7 图标动效；A-8 清 24 处 `AlertDialog` 到 `GlassDialog`（加 `onDismiss(reason)`） | release APK 体积增量可接受（建议记录前后差值）；掉帧不劣于现状（重点测 60Hz 下底栏 / 顶页 / 列表回弹）；所有 `AlertDialog` 清零；`am broadcast` 通知 → `MochiToast` |
| **Phase 3：体验打磨，可选**   | A-6 `MochiIntField + Keypad`；A-2 分段 trail + 字重交叉；B-1 面板拖拽 + 预测性返回缩放；B-2 `mochiAnimateHeight`；B-6 图表选中淡化；B-8 `mochi-markdown` 用于更新日志 / 协议；B-10 平板自适应（若需要）                                                                                                                                                                                              | 按项验收                                                                                                                 |

**建议先做的 5 件事（如果只想花半天）**：S-8（统一 `Motion.kt`，改 1 个文件） → S-1（`Panel`/`GlassPanel` 挂按压高光，改 2 个文件） → S-2（`MochiOverscroll` 替换，改 1 个文件） → S-5（Toast）→ S-3（训练页读数数字滚动）。



***

## 10. 需要你拍板的点



1. **是否接受引入第三方依赖**（`io.github.feice11:mochi-compose:0.7.1`）？接受 → Phase 2 按计划走；不接受 → 只做 Phase 1 + 方式 B 拷贝少量文件（注意 Apache-2.0 署名）。

2. **是否允许改动现有&#x20;**`Liquid*`**&#x20;玻璃组件的视觉 / 手感参数**：如把按压过冲 16.3% → 8.4%、给 `LiquidGlassSlider` 加刻度吸附、给 `LiquidGlassToggle` 加果冻拉伸、圆角改 G2 连续圆角。这些会改变现有 "手感基准"，需你确认。

3. `GlassDialog`**&#x20;是否统一替换剩余&#x20;**`AlertDialog/Dialog`（约 24 处；会改动弹窗调用签名 `GlassDialogHostHostState.show(...)` 模式）。

4. **阶段顺序**：是否同意「先动效内核与按压 / 越界（Phase 1）→ 再引依赖补组件（Phase 2）」。



***

## 附录 A：换算公式与误差说明



* `stiffness = (2π / response)²`；`dampingRatio = ζ`。

* FitNote 的 `DampedSpring.kt` 用 `durationSeconds / bounce` 参数化：`ω = 2π / duration`，`ζ = 1 − bounce`，`stiffness = ω²`。默认 `duration = 0.5s, bounce = 0.16` ⇒ `ω ≈ 12.566, ζ = 0.84, k ≈ 157.9`（源码注释已写明）。它与 mochi `MochiOverscrollSpec(stiffness 150, dampingRatio 1.0)` 的回弹时长接近（ω≈12.25），差别只在 mochi 是临界阻尼、无过冲，且没有 32dp 硬上限。

* 注意 `MochiMotionScheme` 里的 `0.6 / 800ms`、`0.8 / 380ms`、`1.0 / 3800ms` 是 **字面值&#x20;**`dampingRatio / stiffness`（800f、380f、200f、3800f、1600f、800f），不是毫秒。换算成 response：`0.6/800 → 0.222s`，`0.8/380 → 0.322s`，`0.8/200 → 0.444s`，`1.0/3800 → 0.102s`，`1.0/1600 → 0.157s`，`1.0/800 → 0.222s`；`MochiMotions` 的 `Ios26=0.40/0.80`、`Ios27Menu=0.30/0.80`、`ExpressiveFast=0.6/800`、`ExpressiveDefault=0.8/380`、`ExpressiveSlow=0.8/200`、`Standard=0.9/700`、`Jelly=0.45/300` 同理是 `dampingRatio / stiffness`。本报告统一用「ζ /k」对照，不把它们当毫秒时长。

* 换算只在两个体系对照时使用；FitNote 内部不引入 mochi 时无需改编译依赖。

## 附录 B：本报告核对的源码索引

**FitNote（**`D:\FitNote\app\src\main\java\com\fitnote\app\`**）**



* `ui/components/Motion.kt`：L36 起动效 token 全部常量

* `ui/components/DampedSpring.kt`：阻尼弹簧解析解

* `ui/components/LiquidGlass.kt`：L170 `LiquidGlassButton` / L298 `LiquidGlassIconButton` / L404 `DialogCloseIcon` / L428 `LiquidGlassFilterChip` / L549 `LiquidGlassToggle` / L834 `LiquidGlassSlider` / L1067 `GlassSheetHost` / L1258 `GlassDialogHost` / L1381 `ProgressiveBlurFade` / L1444 `ProgressiveTopBlur`

* `ui/components/LiquidGlassMotion.kt`：`InteractiveHighlight`、`DampedDragAnimation`

* `ui/components/LiquidBottomBar.kt`：L96 `LiquidBottomBar`

* `ui/components/LiquidSegmentedTabs.kt`：L91 `GlassSegmentedTabs`

* `ui/components/GlassControls.kt`：L59 `fitGlassHighlight` / L80 `fitStaticGlassSurface` / L138 `fitLiquidGlassSurface` / L227 `fitGlassCardSurface` / L265 `GlassSearchField` / L358 `GlassInputField` / L433 `GlassPanel`

* `ui/components/GlassDropdown.kt`：L63 `GlassDropdown`

* `ui/components/TopChrome.kt`：L72 `TopChrome` / L93 `TopChromeFade` / L112 `LiquidGlassGlyphButton`

* `ui/components/SpringOverscrollEffect.kt`、`StaggerEntrance.kt`、`SwipeReorder.kt`、`WorkoutShareTransition.kt`、`BackupLiquidBall.kt`、`ShareOverlays.kt`、`PrivateShareSheet.kt`

* `ui/theme/Color.kt` / `Theme.kt` / `Type.kt` / `ThemeReveal.kt`

* `ui/FitNoteRoot.kt`：tabs（L111）、`TopTabSlide`（L195）、`TopTabPagesHost`（L366）

* `ui/Common.kt`：`Panel`

* `docs/specs/2026-12-26-motion-durations-inventory.md`

**mochi-compose（**`C:\Users\liao\AppData\Local\Temp\mochi-compose\`**，浅克隆 main @ c6a7cf0）**



* `mochi-compose/src/commonMain/kotlin/ui/feice/mochi/anim/MochiMotionTokens.kt`、`MochiMotionScheme.kt`、`MochiMotions.kt`、`MochiSprings.kt`、`MochiMotion.kt`

* `.../theme/MochiDefaults.kt`、`MochiShapes.kt`、`MochiGlass.kt`、`MochiMaterials.kt`、`MochiShadows.kt`、`MochiMotionScheme.kt`

* `.../basic/*`（Button / Chip / SegmentedControl / Switch / Slider / StepSlider / IntensitySlider / TextField / Dropdown / Dialog / Sheet / Toast / TabBar / TabRow / Stepper / HoldButton / ShareSheet …）

* `.../effect/glow/`、`effect/elastic/`、`effect/overscroll/`、`effect/content/`、`effect/glass/`、`effect/metaball/`、`effect/mask/`、`effect/scroll/`、`effect/symbol/`、`effect/privacy/`

* `.../shape/G2Shape.kt`、`MochiContinuity.kt`、`MochiShapeMorph.kt`、`MochiConcentric.kt`

* `docs/zh_CN/guide/{spring-system,effects,overscroll,theme,compatibility,navigation,content-transitions}.md`、`docs/zh_CN/components/*.md`