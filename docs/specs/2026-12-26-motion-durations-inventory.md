# FitNote 动效时长总览（2026-12-26 快照）

> 范围：`app/src/main/java/com/fitnote/app`（Jetpack Compose 全量 UI）；文末附录 `backend/admin-web` 的 CSS 动效。
> 说明：Compose 的 spring 没有固定时长，表中给出 **到达 1% 误差的近似收尾时间**（默认 `visibilityThreshold = 0.01`；标 `*` 的为 `visibilityThreshold = 0.001`，即到 0.1% 的时间，主行程通常只有 150–250ms）。
> 全局开关：`LocalMotionEnabled`（系统 animator duration scale = 0 时为 false，所有动效直接落终态）；页面切换类按墙钟时长除以系统 animator scale，保证真实时长不被 0.5× 缩放砍半。

---

## 1. 核心 Token：`ui/components/Motion.kt`

| Token | 值 | 曲线 / 规格 | 主要使用处 |
|---|---|---|---|
| `Motion.Fast` | 120 ms | `tween` 默认 `FastOutSlowInEasing` | GlassDialog / GlassSheet 退场、卡片收起摘要淡出、tick 脉冲上升段 |
| `Motion.Base` | 220 ms | 同上 | 卡片摘要行淡入、演示页展开体显隐 |
| `Motion.Slow` | 320 ms | 同上 | 休息结束强调、新组行高亮回落 |
| `Motion.TimerTick` | 1000 ms | `LinearEasing` | 休息倒计时圆环每秒补间 |
| `Motion.StaggerItem` | 180 ms | 线性总进度上的单项窗口 | 动作卡展开 / 收起逐行铺开 |
| `Motion.StaggerStep` | 40 ms | 相邻项起步间隔 | 同上；总时长 = `180 + (n-1)*40` ms |
| `Motion.springBouncy()` | `spring(0.5, 300)` | 轻微回弹（峰值过冲约 16%） | 新动作卡入场、tick 回落、玻璃参数库默认 |
| `Motion.springSnappy()` | `spring(1, 1000)` | 临界阻尼不打弹 | 弹窗 / 底部面板进场、stagger 条目、共享元素错峰项、新组行 |
| `Motion.springSharedElement()` | `spring(1, 300)` | 临界阻尼，约 380~420 ms 收尾 | 日历→训练页飞行标题 |
| `Motion.BarGrowItem` | 420 ms | 单根柱子生长窗 | 统计柱状图 |
| `Motion.BarGrowStep` | 45 ms | 相邻柱间隔；总数多时自动压缩 | 同上 |
| `Motion.BarGrowMaxTotal` | 750 ms | 整张图总时长上限 | 同上 |
| `Motion.HistoryLineGrow` | 600 ms | 线性墙钟 + 减速曲线取线头 | 动作历史折线生长 |
| `Motion.HistoryCardItem` | 220 ms | 语义值；实际用 `springSnappy` | 动作历史卡片 |
| `Motion.HistoryCardStagger` | 50 ms | 卡片 / 列表条目错峰间隔 | `StaggerEnterItem`、动作历史卡片 |
| `Motion.SharedStaggerStep` | 50 ms | 共享元素内容错峰间隔 | 训练页入场内容 |
| `Motion.SharedItemEnter` | 220 ms | 语义值；实际用 `springSnappy` | 同上 |
| `Motion.SharedContentExit` | 140 ms | `tween` 默认曲线 | 训练页返回内容淡出、环境底淡出 |
| `Motion.SharedContentStartAt` | 0.96（进度） | 容器铺满阈值 | 容器进度 ≥96% 才交接并开始内容入场 |
| `Motion.SharedContainer` | 500 ms | `CubicBezierEasing(0.4, 0, 0.2, 1)` 对称缓动 | 容器表面展开到全屏 |
| `Motion.SharedContainerPop` | 450 ms | 同一曲线 | 容器反向缩回源格 / 胶囊 |
| `Motion.PageTabSlide` | 320 ms（墙钟） | `EmphasizedDecelerate = (0.05, 0.7, 0.1, 1)` | 顶部五页整排轻推 |
| `Motion.PageTabHold` | 720 ms（墙钟占位） | 无视觉（淡入 0.99→1 占位） | NavHost 保留旧页；实际 `tabHoldMs = max(720, 320×3+320) / scale`，夹在 1440~2880 ms |
| `Motion.PagePushIn` | 280 ms（墙钟） | `EmphasizedDecelerate` | 沉浸页从右整宽滑入 |
| `Motion.PagePopOut` | 240 ms（墙钟） | `EmphasizedAccelerate = (0.3, 0, 0.8, 0.15)` | 沉浸页向右滑出返回 |
| `Motion.PagePushHold` | 1200 ms（墙钟占位） | 无视觉 | NavHost 进入沉浸页占位；按 animator scale 反算夹在 1200~3600 ms |
| 其他 | — | — | `PageTabBackHold = 48 / scale`，夹在 48~180 ms；页面宽度位移，顶部页内容 alpha：新页 `smoothstep(p)`，旧页 `1 − 0.55·smoothstep(p)`；内容入场在进度 ≥ `TopTabLandedProgress = 0.97` 时启动 |

---

## 2. 弹窗 / 浮层

| 组件 | 进场 | 退场 | 位移 / 缩放 | 位置 |
|---|---|---|---|---|
| **GlassDialog**（所有自绘玻璃弹窗，约 40+ 处调用） | 遮罩 + 卡片共用进度 `spring(1, 1000)` ≈ 210 ms；遮罩不透明度按进度，黑色 45%（深）/ 28%（浅） | `tween(120)` 同时淡出卡片与遮罩，播完才清空 entry | 卡片从下方 `12 dp` 上浮 / 回落 12 dp；不缩放（避免阴影抖动） | `ui/components/LiquidGlass.kt:1258` |
| **GlassSheetHost**（底部玻璃面板） | `spring(1, 1000)` ≈ 210 ms | `tween(120)` | 整个面板按自身高度 `translationY = (1-p)·height` 上滑 / 下滑；遮罩同进度淡变 | `ui/components/LiquidGlass.kt:1067` |
| **GlassDropdown** 下拉菜单 | 箭头旋转 180°：`animateFloatAsState` 默认 `spring(StiffnessMediumLow=400, NoBouncy, vis 0.01)` ≈ 320 ms；菜单本体 `if (expanded) Popup` **无进出动画**（瞬现瞬隐） | 同左 | 仅箭头旋转 | `ui/components/GlassDropdown.kt:83` |
| **MePanel 主题切换行**（更多面板里的一行） | 图标旋转 90°：`tween(250)`；`AnimatedContent` 淡入 + `scaleIn(0.55)`：`tween(250)` | 淡出 + `scaleOut(0.55)`：`tween(250)` | 缩放 0.55→1 | `ui/MePanel.kt:375-396` |
| **Material `AlertDialog` / `Dialog`**（导入确认、删除确认、月份选择、休息弹窗无 Host 回退等） | **未自定义**，走系统窗口默认动画 | 系统默认 | 无自绘 | 多处（CalendarScreens / TrainingScreens / BackupScreen / FitNoteRoot / StatsScreens 等） |
| **ShareOverlays 的「···」更多菜单**（`ReportMenuButton`） | `if (expanded) Popup`，菜单本体**无进出动画**（瞬现瞬隐） | 无 | — | `ui/components/ShareOverlays.kt:66` |
| **PrivateShareSheet** | 仅组合 `GlassDialog`，无自绘动画 | 同 GlassDialog | — | `ui/components/PrivateShareSheet.kt` |

---

## 3. 页面与导航转场（`ui/FitNoteRoot.kt`）

| 场景 | 时长 / 曲线 | 细节 |
|---|---|---|
| **顶部五页互切**（日历 / 模板 / 动作 / 统计 / 备份） | 320 ms 墙钟，`EmphasizedDecelerate`，逐帧 `withFrameNanos` 驱动 | 两页首尾相接整排轻推；新页内容 alpha `smoothstep(p)`，旧页 `1 − 0.55·smoothstep(p)`；可中途折返，折返段时长按剩余距离成比例；起步前等 2 帧防抖，反悔观察 90 ms；`PageTabHold` 占位按 `max(720, 320×3+320)/scale` 夹 1440~2880 ms |
| **进入沉浸页**（详情 / 训练 / 设置等） | 280 ms 墙钟，`EmphasizedDecelerate` | 新页自绘整页 `translationX` 从 100% → 0；首帧画完后 `withFrameNanos` 再起跑；旧页静止垫底；NavHost 占位 `PagePushHold` 1200 ms；进入后 1280 ms 内接管系统返回（`PagePushHold + 80`） |
| **返回顶部页** | 240 ms 墙钟，`EmphasizedAccelerate` | 当前页 `slideOutHorizontally` 整页向右滑出；占位期内立即返回：从当前偏移按比例时长折返（最短 25% 时长），滑完再出栈 |
| **底栏随沉浸页隐藏 / 出现** | 进：`fadeIn(180)` + `slideInVertically(180) { it/6 }`；退：`fadeOut(120)` + `slideOutVertically(120) { it/6 }`；返回时再额外 `delay(PagePopOut + 24 = 264 ms)` | 训练页共享元素转场时，底栏 alpha 在容器进度 75%→100% 区间线性淡出、反向回来恢复 |
| **日历→训练页共享元素（正向）** | 标题：`spring(1, 300)` ≈ 380–420 ms；容器面：`tween(500)` `cubic-bezier(0.4,0,0.2,1)`；内容错峰：首项起步延迟 `index×50 ms`，单项 `springSnappy ≈ 210 ms`（0→1 + 16dp 上浮） | 容器进度到 96% 才 `contentStarted=true`（日历切走到训练页环境底，同帧交接）；首项后 240 ms 关入场窗口；顶栏（instant）同帧显示；转场全程屏蔽触摸直到 `forwardCompleted` |
| **日历→训练页共享元素（反向）** | 内容淡出 `140 ms` → 等 `140+16 = 156 ms` 才 pop → 标题回飞 `spring(1,300)`；容器缩回 `tween(450)`、环境底淡出 `tween(140)`；最终等容器收回结束（`containerJob.join()`）才标记完成 | 容器比标题弹簧（~380 ms）晚，约 450 ms 总时长；反向期间 NavHost popExit 为 `None`（不走 240 ms 滑出） |
| **深浅主题切换** | 圆形扩散 `1000 ms`，`CubicBezierEasing(0.25, 0, 0.15, 1)` | 软边宽度 = 最大半径的 18%；状态栏 / 导航栏图标在圆前沿扫过时切换；系统减少动效或截屏失败 → 瞬切 |
| **操作完成 / 页面重播** | 列表错峰在顶部页切回时重播：滑页进度 ≥ 0.97 才开始（缓动尾段约 120 ms 与入场重叠） | — |

---

## 4. 按压 / 状态切换

| 组件 | 状态变化 | 规格 | 近似时长 |
|---|---|---|---|
| **LiquidGlassButton / LiquidGlassIconButton**（全 App 玻璃按钮） | 按下高光 + 抬升 + 跟手位移 | `InteractiveHighlight`：按压进度 `spring(0.5, 300, vis 0.001)*`；位置回弹 `spring(0.5, 300)`；缩放 `1 → 1 + 4dp/按钮高度`；跟手位移 `tanh` 映射；松手同一弹簧回落 | 主行程 ~200 ms；到 0.1% 约 800 ms* |
| **LiquidGlassFilterChip**（筛选胶囊） | 选中 / 未选中、按压 | 选中渐变 `animateFloatAsState(spring(0.62, 420, 0.001))` ≈ 0.36 s（0.1% ≈ 0.58 s*）；缩放 `spring(0.5, 550, 0.001)` ≈ 0.39 s（0.1% ≈ 0.59 s*）：按下 0.93 / 选中 1.04 / 常态 1.0 | ~350–400 ms |
| **LiquidGlassToggle** 开关 | 点击切换 / 拖动 | `DampedDragAnimation`：位移 `spring(1, 1000)` ≈ 210 ms；按压进度 `spring(1, 1000)`；按压缩放：X `spring(0.6, 250)` ≈ 0.49 s、Y `spring(0.7, 250)` ≈ 0.42 s；松手速度挤压 `spring(0.5, 300)`；按下旋钮 1.5× | 切换 ~210 ms；缩放 ~420–490 ms |
| **LiquidGlassSlider** 滑块 | 拖动 / 点击轨道跳转 | 同上 `DampedDragAnimation`，`visibilityThreshold = 0.01`，按压 1.5×；点击轨道走 `animateToValue`：值 `spring(1,1000)` + 按压/缩放并行 | ~210 ms |
| **底部导航 LiquidBottomBar** | 切换 Tab / 拖动药丸 | 药丸位置复用 `DampedDragAnimation`：`spring(1, 1000)` ≈ 210 ms；按压缩放 78/56 ≈ 1.393×（X 0.49 s / Y 0.42 s）；文字缩放 1→1.2 跟 `pressProgress`；高光 `InteractiveHighlight` `spring(0.5,300)`；横向拖动超出时轨道偏移 `spring(1, 300)` ≈ 380 ms；`waitForPillArrival` 超时上限 500 ms；**顶部页互切时药丸改由页面轻推进度（320 ms）逐帧驱动**，到位后 `releasePress()` 回弹 | 点击 ~210 ms，拖拽落位 ≤500 ms |
| **分段切换 LiquidSegmentedTabs**（统计页 / 模板筛选等） | 切换 / 拖动 | 同 `DampedDragAnimation`；按压缩放 1.12×（轨道较矮收窄）；文字缩放 1→1.2；无玻璃降级版药丸位移 `spring(0.72, 360, 0.001)` ≈ 0.34 s（0.1% ≈ 0.51 s*） | ~210 ms（降级 ~340 ms） |
| **日历「今日训练」胶囊** | 按下 | scale 0.965，`spring(0.55, 520, 0.001)` ≈ 0.37 s（0.1% ≈ 0.55 s*） | ~370 ms |
| **日历「回到今天」按钮出现** | 非本月时显示 | `fadeIn() + scaleIn(initialScale = 0.85)` / `fadeOut() + scaleOut(0.85)`，**未显式给 spec** → Compose 默认 `spring(StiffnessMediumLow = 400, NoBouncy)` ≈ 320 ms | ~320 ms |
| **备份页历史行按压** | 按下 | scale 0.985，`spring(0.6, 520, 0.001)` ≈ 0.34 s（0.1% ≈ 0.51 s*） | ~340 ms |
| **备份页 Sheet 选项按压** | 按下 | scale 0.975，`spring(0.55, 520, 0.001)` ≈ 0.37 s | ~370 ms |
| **备份页玻璃主按钮按压** | 按下 | scale 0.95，`spring(0.5, 550, 0.001)` ≈ 0.39 s | ~390 ms |
| **备份液态球按压** | 按下 | scale 0.955，`spring(0.52, 520, 0.001)` ≈ 0.39 s（0.1% ≈ 0.58 s*） | ~390 ms |
| **动作历史 / 模板排序拖拽** | 拖动、浮起 | 行落位 `spring(0.82, 520, vis 0.5)` ≈ 0.25 s；浮起 `spring(0.78, 520, 0.001)` ≈ 0.26 s（0.1% ≈ 0.39 s*）；左滑露操作 `spring(0.78, 420, vis 0.5)` ≈ 0.29 s | ~250–290 ms |
| **统计「部位状态」拖拽排序** | 拖动、浮起 | 行位移 `spring(0.82, 520, vis 0.5)` ≈ 0.25 s；浮起 `spring(0.72, StiffnessMediumLow=400)` ≈ 0.32 s（0.1% ≈ 0.48 s*） | ~250–320 ms |

---

## 5. 列表与内容入场

| 动效 | 规格 | 明细 |
|---|---|---|
| **StaggerEnterItem**（动作库列表、日历纪念日卡等） | 每项 `springSnappy ≈ 210 ms`（0→1 alpha + 16dp 上浮），相邻起步 `50 ms`，第 n 项延迟 `n×50 ms` | 顶部页切回时等滑页进度 ≥ 0.97 再重播；首帧只对首批组合项播放，后续滚动加载直接终态 |
| **ShareStaggerItem**（训练页内容错峰） | 每项 `springSnappy`，间隔 `50 ms`，上浮 `16 dp`；返回淡出 `tween(140)` | 内容在容器进度 96% 时统一起步；之后新增动作卡不参与 |
| **AnimatedCardEnter**（训练页新动作卡） | `springBouncy = spring(0.5, 300)` ≈ 0.53 s；alpha + 16dp 上浮 | 仅首次出现时播一次 |
| **AnimatedSetRow**（新组行） | 出现 `springSnappy`（alpha + 10dp 上移 + 高度 0→满高裁切）；高亮：起始 alpha 0.16 主色 → 等 `160 ms` → `tween(320)` 淡出 | — |
| **动作卡展开 / 收起**（StaggerReveal） | 单项 `180 ms`、相邻 `40 ms`、总时长 `180+(n-1)×40` ms，`LinearEasing` 总进度切窗口；每项内部高度裁切 + 6dp 回位 + alpha；收起逆序 | 摘要行与展开体互斥：摘要进 `fadeIn(tween(220))`，出 `fadeOut(tween(120))` |
| **动作历史页卡片** | 延迟 `n×50 ms` → `springSnappy`（16dp 上浮 + 淡入） | 与 `StaggerEnterItem` 相同参数 |
| **动作历史折线图** | 线头生长 `600 ms`（线性墙钟 + `EmphasizedDecelerate` 取头）；圆点线头前 5% 跨度开始弹入，过冲曲线 `cubic-bezier(0.34, 1.56, 0.64, 1)`；仅 1 个点时 260 ms 内弹出 | 进页重播 |
| **统计柱状图（部位趋势）** | 单柱 `420 ms`，相邻 `45 ms`，总时长 = `420 + 45×(n-1)`，上限 750 ms；单柱 `EmphasizedDecelerate` | 页面可见 / 切回 tab 时重播；切回子 tab 有额外 `delay(420 ms)` 后再补组合隐藏页 |
| **备份液态球（BackupLiquidBall）** | 注水表演下限 `1.5 s`（瞬时 100% 也至少 1.5 s 线性注水）；液面弹簧 `stiffness=34, ζ≈0.9`；高光扫过 `0.9 s` 一轮；水波 64 列、阻尼 0.3、波速 0.9；失败淡入 `1/6 s ≈ 167 ms` 时间常数 | 每帧 `withFrameNanos`，帧间隔上限 50 ms，4 次子步 |

---

## 6. 循环 / 节拍类

| 动效 | 规格 |
|---|---|
| 日历「训练中」外圈脉冲 | 缩放 0.8→2.1、alpha 0.7→0，`tween(1500, FastOutSlowInEasing)`，`RepeatMode.Restart` 无限循环 |
| 日历「训练中」圆点呼吸 | alpha 0.72↔1，`tween(750, FastOutSlowInEasing)`，`RepeatMode.Reverse` 无限循环（完整呼吸 1.5 s） |
| 休息倒计时圆环 | 进度每秒 `tween(1000, LinearEasing)`；切到结束态目标 0，同 1000 ms |
| 最后 5 秒数字脉冲（`rememberTickPulse`） | 每秒节拍：1→1.08 `tween(120)` → 回 1 `springBouncy` ≈ 0.53 s |
| 休息结束强调（`rememberFinishEmphasis`） | 0→1 `tween(320)`：文字放大约 +6%~8%，圆盘外扩涟漪半径 +12dp、alpha 0.45→0 |

---

## 7. 手势 / 弹簧专用

| 动效 | 规格 |
|---|---|
| **列表越界回弹（SpringOverscrollEffect）** | 阻尼弹簧 `duration = 0.5 s`、`bounce = 0.16` ⇒ ω≈12.57、ζ≈0.84、stiffness≈157.9；到 1% 约 440 ms；越界上限 `32 dp`；入口速度按「峰值越界 32dp」封顶 |
| **DampedDragAnimation 全局参数**（开关、滑块、底栏、分段） | 值 `spring(1, 1000)` ≈ 210 ms；按压 `spring(1, 1000)`；缩放 X `spring(0.6, 250)` ≈ 490 ms、Y `spring(0.7, 250)` ≈ 420 ms；松手速度挤压 `spring(0.5, 300)`；`release()` 前先等值接近目标（阈值 2.5% 量程）再收起按压 |
| **InteractiveHighlight 全局参数**（玻璃按钮、底栏高光） | 按压进度 `spring(0.5, 300, 0.001)*`；跟手位置回弹 `spring(0.5, 300)` |

---

## 8. 非视觉的时序 / 占位 / 防抖（与动效节奏耦合，建议一起纳入规范）

| 位置 | 时长 | 用途 |
|---|---|---|
| FitNoteRoot 顶部页预组合 | `550 ms` → 每次 `260 ms` → 帧后 `240 ms` | 首屏稳定后后台预组合模板 / 动作页 |
| FitNoteRoot 顶页回退占位 `tabBackHoldMs` | `48 / scale`（48~180 ms） | 轻推结束收尾导航 |
| FitNoteRoot 进入沉浸页返回闸门 | `PagePushHold + 80 = 1280 ms` | 期间系统返回被接管为自绘滑出 |
| FitNoteRoot 共享元素等待 / 清理 | 等目标布局最长 1600 ms；内容入场窗口关闭再等 240 ms；标题等待 2000 ms；未认领会话 350 ms 清理；非反向离开 420 ms 清理 | 训练页共享转场 |
| TrainingScreens 模板写入超时回退 | `1800 ms` | 共享入场等待快照 |
| TrainingScreens 历史提示回填 | 等 `contentStarted`（≤1200 ms）后再 `700 ms` | 避免打断入场 |
| TrainingScreens 休息时长滑块保存防抖 | `400 ms` | 拖动结束落库 |
| TrainingScreens 计时刷新 | `1000 ms` 轮询 | 秒表 / 休息倒计时 |
| StatsScreens 隐藏子页延迟组合 | `420 ms` | 等滑页轻推完再组合重内容 |
| ProfileScreen 保存防抖 | `400 ms` | 输入防抖 |
| 广场页提示条 | `2400 ms` | 自动消失（非动画） |
| TemplateCenterScreens / BackupScreen / PlanSquareScreen 等 | 若干 `withFrameNanos` 两帧分批组合 | 防长帧的分帧调度，不是视觉动效 |
| MotionDemoScreen | 休息演示 `1000 ms` 节拍；`AnimatedVisibility` 淡入 `tween(220)` / 淡出 `tween(120)` | 动效演示页（走同一套 token，无独立数值） |

---

## 9. 现状盘点：不统一的地方（规划时优先处理）

1. **按压弹簧有 6 套参数**：`(0.5, 300)`、`(0.55, 520)`、`(0.6, 520)`、`(0.52, 520)`、`(0.5, 550)`、`(0.62, 420)`，时长 0.34~0.53 s 不等，且大多带 `visibilityThreshold = 0.001`（尾部拖到 0.5~0.8 s）。
2. **未走 token 的硬编码时长**：底栏进出 `180 / 120 ms`、MePanel `250 ms`、主题扩散 `1000 ms`、训练脉冲 `1500 / 750 ms`、排序 / 浮起弹簧 5 套（`0.78/520`、`0.82/520`、`0.78/420`、`0.72/400`、`0.72/360`）、`AnimatedVisibility` 默认弹簧（回到今天按钮）。
3. **弹窗两套体系**：自绘 `GlassDialog / GlassSheet`（进 springSnappy≈210 ms、退 120 ms）与 Material `AlertDialog / Dialog`（系统默认，未定义）。
4. **GlassDropdown 菜单本体没有进出动画**（瞬现瞬隐），箭头却用了默认弹簧。
5. **入场错峰有 3 套**：`StaggerEnterItem`（50ms×springSnappy）、`StaggerReveal`（40ms×180ms 窗口）、柱状图（45ms×420ms）、历史线（600ms 整体）。
6. **tween 默认缓动混用**：`Fast/Base/Slow` 用 `FastOutSlowInEasing`，页面切换用 M3 Emphasized，容器用 `(0.4,0,0.2,1)`，主题扩散用 `(0.25,0,0.15,1)`。

## 10. 建议的统一档位（供讨论）

| 档位 | 时长 | 曲线 | 用途 |
|---|---|---|---|
| Instant | 0 / snap | — | 减动效 |
| Micro | 100–120 ms | FastOutSlowIn | 退场、按压回落、高亮淡出 |
| Short | 180–220 ms | FastOutSlowIn | 弹窗 / 面板进出、tween 状态切换 |
| Medium | 280–320 ms | EmphasizedDecelerate | 页面推入、Tab 轻推、展开 |
| Long | 450–500 ms | Emphasized | 容器变换、主题扩散（或保留 600–1000 作为特例） |

- 按压弹簧统一 1 档：`spring(dampingRatio = 0.55f, stiffness = 550f)`（≈380 ms 主行程），`visibilityThreshold` 统一 0.01 或按视觉验收定 0.001。
- 位移 / 浮起弹簧统一 1 档：`spring(0.82, 520)`（≈250 ms）；回弹入场统一 1 档（`spring(0.5, 300)` 或改 M3 默认 `0.55/400`）。
- 弹窗统一：进 `springSnappy`（或 tween 200），退 120 ms；`AlertDialog` 全部替换为 `GlassDialog` 或显式指定同样节奏；`GlassDropdown` 菜单补充 120/160 ms 淡入缩放。
- 错峰统一 `step = 40~50 ms`，单项 180~220 ms。

---

## 附录：`backend/admin-web` CSS 动效（Vue）

| 时长 | 出现处 |
|---|---|
| `0.12 s` | UserDetail 图标缩放 / 过滤、UserList 背景 |
| `0.14 s` | UserDetail 浮层透明度 / 位移 |
| `0.15 s`（最多） | 全局 hover 背景 / 文字 / 边框 / 阴影（LayoutMain、theme.css、liquid-glass.css、各列表页） |
| `0.16 s` | UserDetail 颜色 / 边框 / 背景过渡 |
| `0.2 s ease` | LayoutMain `.fade` 路由 / 面板淡入淡出 |
| `0.25 s cubic-bezier(0.22,0.61,0.36,1)` | LayoutMain 侧栏 / 菜单位移 |
| `0.4 s cubic-bezier(0.22,0.61,0.36,1)` | UserDetail 部位占比条宽度 |
| `0.6 s cubic-bezier(0.16,1,0.3,1)` | Login 登录卡入场（PC 与移动端两套 keyframes） |
| `1.2 s ease-in-out infinite` | 骨架屏脉冲 `fn-skeleton-pulse`（theme.css / liquid-glass.css） |