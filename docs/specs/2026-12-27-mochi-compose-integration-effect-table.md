# FitNote × mochi-compose 接入对照表（接入前 / 接入后效果）

- 日期：2026-12-27
- 口径：现有页面级液态玻璃（kyant backdrop 玻璃底栏、弹窗、底部面板、玻璃按钮/开关/滑杆/输入框/下拉菜单/Toast 等）像素级不变；接入的 mochi 组件一律保持默认纯色材质（不传 `mochiGlassMaterials()`、不挂 `MochiTheme` 根主题），在用到的地方局部包一层 `MochiHostTheme`（或 `mochi-material3` 的 `MochiMaterialTheme`）把 FitNote 的配色 / 字体 / 圆角喂给它。
- 依赖口径：`io.github.feice11:mochi-compose:0.7.0`（Maven Central 当前最新；本地 `D:\mochi-compose` 存档为 0.6.6）。
- 统计：官方 52 个组件页中，**21 页可接（部分仅新场景 / 可选）**，**30 页不接（保留现有玻璃或自研实现）**，**1 页不适用（桌面窗口）**；另附导航与转场 1 条。

图例：✅ 可接（纯色，不动现有玻璃）｜🔶 只借做法 / 新场景可选 ｜❌ 不接（保留 FitNote 现有玻璃或自研）｜➖ 不适用

## 一、组件对照表（按 mochi 官方分类顺序）

| # | mochi 组件（官方页 / 类名） | 结论 | 接入前：FitNote 现在的效果 | 接入后：会变成的效果 |
|---|---|---|---|---|
| 1 | 上下文菜单与预览：`MochiContextMenu`、`MochiReactionBar`、`MochiWebPreviewCard` | 🔶 | 卡片、动作行、模板卡长按无菜单，只有点按或左滑排序；没有网页预览。 | 长按卡片抬起预览，旁边浮出分离式操作菜单 / 快捷表情回应条；网页预览仅 Android 可用。适合动作库卡片、模板卡长按。 |
| 2 | 下拉菜单：`MochiDropdown`、`MochiIconDropdown`、`MochiBarIconDropdown`、`MochiBarGroupDropdownItem` | ❌ | `GlassDropdown`：玻璃托盘下拉，选项列表在玻璃面板里，点选后换字。 | 换成 mochi 后是纯色（或它自家玻璃）面板，支持按下直接滑到某行松手选中、拖出边界橡皮筋回弹。会丢掉现有玻璃托盘观感，只借滑选与进出场动画。 |
| 3 | 任务进度卡：`MochiTaskProgressCard` | ✅ | 更新下载（`UpdateDialogHost`）、云备份上传/刷新（`CloudBackupPanel`）、导入导出等用 M3 `LinearProgressIndicator` + 一行文字，没有速率、没有行尾取消/重试，标题长了直接截断。 | 统一的任务进度卡：标题（超长自动往返跑马灯）、状态文案、速率、确定/不确定进度条、行尾取消/重试按钮，纯色分组底，放进现有玻璃弹窗或页面内都不冲突。 |
| 4 | 侧边栏：`MochiSidebarLayout` | ❌ | 手机单列，无侧边抽屉。 | 起始侧推开抽屉或浮动面板 + 搜索头 + 分组高亮项，右滑 1:1 跟手打开。FitNote 没有多文件夹 / 账号切换的抽屉场景。 |
| 5 | 候选输入：`MochiSuggestionField` | ✅ | `GlassSearchField` 搜索框只能输入，没有联想候选；没结果靠 `EmptyStateView` 提示。 | 输入框获焦后在下方内联展开候选列表，后续内容顺势下推，点一行或回车选中、Esc 收起。可补到动作库搜索、模板搜索。 |
| 6 | 分享：`MochiShareSheet` | ❌ | `PrivateShareSheet` + `ReportDialog` / `NoticeDialog` 玻璃面板，用于计划 / 模板私密分享与举报。 | mochi 是半屏玻璃 / 全屏堆叠面板 + 最近联系人 + 应用列表 + 可排序操作项，和 FitNote 自研玻璃分享面板重复，换了会改分享观感。 |
| 7 | 分步引导：`MochiGuideHost` | ✅ | 首次训练用 `FirstWorkoutGuideDialog`（图文弹窗），帮助是整页 `HelpGuideScreen`。 | 就地遮罩压暗、高亮真实页面上的目标控件，用户直接在原页面上一步步点，不弹离页说明。适合首次训练引导。 |
| 8 | 分段选择：`MochiSegmentedControl` | ❌ | `GlassSegmentedTabs`：玻璃药丸轨道，选中块折射文字。 | mochi 是中性灰纯色胶囊轨道 + 亮色选中滑块，带拖尾拉伸和字重过渡。换了丢玻璃，只借拖尾和字重变化。 |
| 9 | 分组、编辑与索引：`MochiListSection`、`MochiListRow` | 🔶 | 「我的」/ 设置页是玻璃卡片 + 自绘行。 | mochi 是实色圆角分组卡片 + 行（标题 / 副标题 / 行尾控件）。现有页面换会变实色，不建议；新的设置类子页可整套用它。 |
| 10 | 列表与详情：`MochiListDetailScaffold` | ❌ | 手机单列，靠 `NavHost` 进出页面。 | 宽度 ≥840dp 才左列表右详情双栏。FitNote 没有平板 / 宽屏场景。 |
| 11 | 刷新与进度：`MochiPullToRefreshBox`、`MochiEmptyState` 及进度指示器族 | ❌ | `CompactPullRefresh` 自研玻璃下拉刷新、`EmptyStateView` 空状态、M3 圆形 / 线性进度。 | mochi 是 iOS 式下拉刷新、图文空状态和一组纯色进度环 / 进度条。现有刷新与空状态保留；进度指示可随 #3 一起接。 |
| 12 | 单选按钮：`MochiRadioButton` | ✅ | `BodyDataPanel`、`TrainingTextImportDialog` 两处仍在用 M3 `RadioButton`。 | 实色圆环圆点单选，可单独用或放进 `MochiListRow`；替换这 2 处 M3 残留可统一成纯色观感。 |
| 13 | 可编辑网格：`MochiEditableGrid` | ❌ | 无仪表盘工具卡网格。 | 多列等高卡片，长按拖拽换位、底部手柄按列调宽。FitNote 没有这种工具卡场景。 |
| 14 | 图标：`MochiLucideIcon`、`MochiLucide`、`MochiIonicon`、`MochiIonicons` | 🔶 | 40 个 `res/drawable` 矢量图标（80 处引用）。 | 引入 `mochi-icons` 后可用 2170 个 Lucide 描边图标（可选实心 / 直角、按字重调线宽），还能叠加符号动效。会和现有自绘图标混风格、增加包体，暂不急。 |
| 15 | 图表：`MochiBarChart`、`MochiLineChart`、`MochiSectorChart` | 🔶 | 自研 Canvas 图表：部位趋势（`PartTrendPanel`）、统计页（`StatsScreens`），带基线、柱顶注解、生长时序和错峰重播。 | mochi 是柱状图、单调三次样条折线（可带面积）和环形 / 饼图占比，按住 300ms 选点、其余项淡化，纯色绘制。现有图表不替换，新的统计卡片 / 新页面可接。 |
| 16 | 实色容器与分隔线：`MochiSurface` | ❌ | `fitFlatCardSurface` 扁平卡片 + G2 连续圆角 + M3 `HorizontalDivider`。 | 只是一个同形状裁切底色与内容的纯色容器，无内边距无阴影，和现有 FlatCard 重复。 |
| 17 | 对话框：`MochiDialog`、`MochiConfirmationDialog`、`MochiConfirmationDialogBox` | ❌ | `GlassDialog` / `GlassDialogHost` + `GlassAlert`（玻璃卡片 + 右上角圆形 ×）；另有 3 个文件仍用 M3 `AlertDialog`（`CloudBackupPanel`、`NotificationInboxScreen`、`TrainingTextImportDialog`）。 | mochi 对话框是纯色带投影卡片，或它自家厚玻璃。替换会改弹窗玻璃观感；那 3 处 M3 残留也应换成 FitNote 的 `GlassDialog` 而不是 mochi。 |
| 18 | 工具提示：`MochiTooltip` | ✅ | 图标按钮只有无障碍描述，没有长按提示。 | 长按图标弹出胶囊文字说明，轻点仍执行原操作，定位和配色自动跟随主题。 |
| 19 | 工具栏：`MochiBottomToolbar`、`MochiFloatingToolbar`、`MochiSelectionToolbar`、`MochiSearchToolbar`、`MochiKeyboardToolbar`、`MochiHoldButton`、`MochiToolbarScaffold` | ✅ | 只有 `LiquidBottomBar` 底部标签栏；没有底部悬浮操作栏、列表多选批处理栏、底部搜索栏、键盘上方辅助栏。 | 纯色模式下底部悬浮胶囊操作栏、多选批处理栏、底部搜索框；`MochiHoldButton` 长按 1.2s 填充确认，可直接给清空数据、删云备份等危险操作。 |
| 20 | 常驻侧栏：`MochiNavigationRail`、`MochiTabItem`、`MochiMorphIcon`、`MochiBlurText` | ❌ | `LiquidBottomBar` 玻璃浮动底栏：药丸选中、拖动切页、文字折射。 | mochi 是另一套选中指示块 + 图标形变 + 弹簧状态机，≥600dp 自动变侧栏。替换会丢现有玻璃底栏与药丸动效。 |
| 21 | 底部面板与懒加载列表：`MochiSheet`、`MochiSheetState` | ❌ | `GlassSheetHost`：半屏 / 全屏两档吸附的半透明玻璃抽屉，带拖拽、键盘展开降级磨砂。 | mochi 面板自带玻璃（另外一套）或纯色表面，半屏悬浮、全屏不透明过渡。替换会改底部面板的玻璃观感。 |
| 22 | 开关、复选框与三态选择：`MochiSwitch`、`MochiCheckbox`、`MochiTriStateCheckbox` | ✅（仅复选框） | 开关是 `LiquidGlassToggle` 玻璃开关；复选框有 9 个文件仍用 M3 `Checkbox`；没有三态框。 | 开关保留玻璃版；`MochiCheckbox` 替换 M3 遗留复选框（实色圆角方框 + 弹性勾选），三态暂无处可用。 |
| 23 | 弹出层与轮盘菜单：`MochiPopoverButton`、`MochiPopoverBox`、`MochiConfirmationDialogBox`、`MochiTipCard`、`MochiTipPopover`、`MochiRadialMenu` | 🔶 | 没有锚定在控件旁的弹出层、气泡卡片或轮盘菜单。 | 控件旁弹出小面板 / 气泡说明 / 环形轮盘菜单（纯色），弹簧展开显影。能力齐全，但 FitNote 暂没有明确入口，属可选。 |
| 24 | 强度调整条：`MochiIntensitySlider` | ❌ | 无。 | 一体式胶囊轨道调推理强度 / 通透度，高值段有渐变着色。FitNote 没有这类调节场景，现有 `LiquidGlassSlider` 够用。 |
| 25 | 形状与变形：`MochiRoundedRectangle`、`MochiCapsule`、`MochiPolygon`、`MochiExpressiveShapes`、`MochiShapeMorph`、`MochiMorphBox`、`MochiMorphIndicator`、`MochiContainedMorphIndicator` | ❌ | `G2Shape` 连续圆角 + kyant shapes；已有融球步进器、备份液球等自绘形状。 | G2 圆角与 40 项预设、圆角多边形连续变形、变形加载指示器。圆角已有；变形加载指示器可在新加载态借用。 |
| 26 | 徽标、头像与仪表：`MochiBadge`、`MochiBadgedBox`、`MochiAvatar`、`MochiAvatarButton`、`MochiAvatarGroup`、`MochiFramedAvatar`、`MochiGauge`、`MochiLinearGauge` | 🔶 | 状态角标是自绘 `StatusBadge` / `DeltaBadge`；账号页有头像图；没有仪表盘（进度用 M3 圆 / 线进度条）。 | 图标角红点 / 未读数、首字母或图片头像与头像组、描边头像、环形与线性有界仪表（如周训练完成度、体重目标进度）。纯色，新场景可接。 |
| 27 | 按钮与按钮组：`MochiButton`、`MochiIconButton` | ❌ | `LiquidGlassButton`、`LiquidGlassIconButton`、`LiquidButtonGroup`、`LoadingGlassButton`、`LongPressConfirmButton` 一整套玻璃按钮。 | mochi 按钮是纯色 Tonal / Filled 或它自家玻璃，按压放大 + 发光。替换会改全应用按钮观感。 |
| 28 | 提示队列、撤销与横幅：`MochiToastHost`、`MochiNotificationHost`、`MochiUndoToastDefaults` | ❌ | `FitToastHost` 玻璃胶囊 Toast 队列（`ToastQueue.kt`），带撤销。 | mochi 是顶部胶囊提示 + 宽幅顶部通知横幅（玻璃或纯色）。队列已有玻璃版；横幅样式可在需要顶部通知时借用。 |
| 29 | 整数输入：`MochiIntField` | ✅ | 没有带上下限的整数输入框；组数 / 次数用 `GlassStepper` 或手输。 | 单行有界整数输入：可暂时清空 / 只写负号，越界和溢出显示错误，失焦自动回显合法值。适合组数、次数、提醒间隔。 |
| 30 | 文本框：`MochiTextField`、`MochiInlineTextField`、`MochiListTextFieldRow`、`MochiListFormRow`、`MochiDialogTextField`、`MochiCodeField` | ❌ | `GlassInputField` / `GlassSearchField` 玻璃输入框；另有 16 个文件仍用 M3 `OutlinedTextField`。 | mochi 输入是纯色 / 半透明填充、无边框；单行 48dp 胶囊。玻璃输入框保留；M3 残留应换成 FitNote 玻璃输入框，而不是换成 mochi 纯色框（会变成两种风格）。 |
| 31 | 日历：`MochiCalendar`、`MochiDateField`、`MochiDateSelection` | 🔶 | `CalendarScreens` 自研训练日历（训练标记、今日胶囊、周 / 月布局）+ `YearCalendarScreen`。 | mochi 是月历网格：按月分页、原地切年月滚筒、单日或日期区间连续圆角高亮。现有日历不替换；新场景（选日期区间、单日选择）可接。 |
| 32 | 日志：`MochiLogView` | ❌ | 无。 | 只读等宽滚动日志区，自动跟随末尾、长行折行。FitNote 没有诊断日志界面。 |
| 33 | 标签栏：`MochiTabBar`、`MochiGlassTabBar` | ❌ | 同 #20：`LiquidBottomBar` 玻璃浮动底栏。 | 同 #20，不替换。 |
| 34 | 标题与搜索：`MochiLargeTitle`、`MochiTitleBar`、`MochiNavBarItem`、`MochiBackButton`、`MochiSearchBar` | ❌ | `TopChrome` / `TopChromeFade` / `LiquidGlassGlyphButton` + `ProgressiveTopBlur` 玻璃顶栏；`GlassSearchField`。 | mochi 是大标题上滑收进顶栏、后退按钮、可折叠搜索栏。页面骨架和顶栏玻璃都是自研，不接入；大标题收起效果可在新页面借鉴。 |
| 35 | 桌面窗口：`MochiDesktopWindow`、`MochiDesktopTopBar`、`MochiDesktopTopBarScaffold`、`MochiWindowTitleBar`、`MochiWindowTrafficLights`、`MochiWindowBackState`、`MochiWindowTooltip` | ➖ | Android 手机应用。 | 仅 desktop JVM 目标，Android 用不上。 |
| 36 | 横向与竖向滑块：`MochiSlider`、`MochiStepSlider`、`MochiVerticalSlider`、`MochiListSliderRow` | ❌ | `LiquidGlassSlider` 玻璃滑杆。 | mochi 是纯色 G2 胶囊轨道（可带刻度、中点填充、磁性吸附、越界橡皮筋）。不替换玻璃滑杆；只借吸附 / 刻度 / 橡皮筋行为。 |
| 37 | 步进器：`MochiStepper` | ❌ | `GlassStepper` 玻璃融球步进器（− / + 与数值）。 | mochi 是纯色 Tonal 的 − / + 胶囊按钮 + 滚动计数值。和现有玻璃融球步进器重复。 |
| 38 | 浏览器：`MochiBrowserSheet`、`MochiBrowserView`、`MochiBrowserState` | ✅ | 更新日志、协议等链接用系统外部浏览器 `ACTION_VIEW` 打开。 | 应用内从底部升起面板直接打开网页（半屏 / 全屏可拖），不离开 FitNote、不跳外部浏览器。 |
| 39 | 滚动效果：`MochiScrollIndicator`、`MochiStretchyHeader`、`mochiScrollTransition`、`mochiVelocityBlur` | 🔶 | `ProgressiveTopBlur` / `ProgressiveBlurFade` 滚动渐隐 + `SpringOverscrollEffect` 越界回弹；没有头图拉伸、快速甩动模糊。 | 可拖拽滚动条、视口边缘子项缩放过渡、下拉拉伸弹性头图、快速甩动单向运动模糊。已有滚动淡出与回弹保留；新页面可用拉伸头图 / 速度模糊。 |
| 40 | 滚筒与日期时间：`MochiWheelPicker`、`MochiDatePicker`、`MochiTimePicker`、`MochiDurationPicker`、`MochiDateField`、`MochiTimeField`、`MochiListPickerRow` | 🔶 | `FitWheelPicker` 3D 滚筒（休息时长、训练数值、日历滚轮）。 | mochi 滚筒带三维圆柱透视，日期 / 时间 / 时长选择器可装在表单行尾弹出胶囊里。现有滚筒不替换；日期时间选择新场景可接。 |
| 41 | 灯箱与焦点镜头：`MochiLightbox`、`MochiFocusLens` | ✅ | 没有全屏看大图或局部放大。 | 缩略图从原位放大到全屏、背景模糊随单指拖拽消退、双击放大单指平移；焦点镜头在目标处显示锐利放大镜（外圈模糊）。新场景可接。 |
| 42 | 符号效果：`Modifier.mochiSymbolEffect`、`MochiSymbol`、`MochiSymbolVisibility`、`MochiVariableColorSymbol` | 🔶 | 图标没有动效（底栏选中的是文字折射变色）。 | 矢量图标离散触发弹跳 / 旋转 / 原位显隐替换 / 分层变色。需要配 Lucide 图标体系；仅当引入 `mochi-icons` 后再考虑。 |
| 43 | 编辑菜单：`MochiEditMenu`、`MochiEditMenuBox`、`ProvideMochiTextToolbar`、`MochiTextToolbar` | ✅ | 文本选择用系统默认浮动菜单。 | 选中文字后在上方弹出胶囊快捷栏（剪切 / 复制 / 粘贴 / 全选），纯色胶囊 + 双层投影。可接。 |
| 44 | 跑马灯：`MochiMarqueeText` | ✅ | 26 处 `TextOverflow.Ellipsis`，长标题 / 长名称直接截断。 | 固定宽度放不下的单行文字自动滚到末尾再回开头，两端渐隐，换内容时原位模糊过渡。可接。 |
| 45 | 轮播：`MochiCarousel`、`MochiPageControl` | 🔶 | 3 处 `HorizontalPager`（日历页、体重页、年历页）标准分页。 | 焦点卡片轮播：左右露邻卡、随滑动缩放淡化 + 胶囊形变页码（可点按翻页、长按拖选）。现有分页不换；新引导页 / 画廊可接。 |
| 46 | 输入坞与附件：`MochiComposerBar`、`MochiBlurCrossfade` | ❌ | 无聊天 / 评论输入区。 | 底部同心增高输入胶囊、+ 附件展开、发送 / 次要动作弹簧切换。FitNote 没有对话场景。 |
| 47 | 选择卡片：`MochiSelectFrame`、`MochiMiniature`、`MochiSelectionCheck` | 🔶 | 外观主题用列表行切换。 | 带迷你界面预览的单选卡片（浅色 / 深色 / 跟随系统等），同心选中环 + 弹性按压。可选用在外观设置。 |
| 48 | 选择芯片：`MochiChip`、`MochiChipGroup`、`MochiRemovableChip` | ❌ | `LiquidGlassFilterChip` 玻璃过滤芯片；另有 14 个文件仍用 M3 `FilterChip`。 | mochi 是 34dp 高的纯色胶囊芯片，扫过即把事件让给滚动。不接：玻璃芯片保留，M3 残留建议换 FitNote 玻璃过滤芯片。 |
| 49 | 通知堆叠：`MochiCardStack` | ✅ | `NotificationInboxScreen` 普通列表逐条展示通知。 | 同组通知折叠成一摞卡片（首张完整 + 下面两层缩小叠边），轻点纵向展开成等距列表，可再点「收起」。可接。 |
| 50 | 隐私遮罩：`MochiPrivacyBox`、`MochiPrivacyScreen`、`Modifier.mochiPrivacy` | ✅ | 无；切后台 / 最近任务里能看到内容，分享图不遮体重、身高。 | 隐藏时只画低分辨率同色系色块（截图锐化也还原不了原文）；切后台整页自动打码。适合隐私模式和分享图遮挡敏感数值。 |
| 51 | 页内标签：`MochiTabRow` | ❌ | `LiquidSegmentedTabs` 玻璃分段 + `UnderlineTextTabs` 下划线标签。 | mochi 是均分或横滚的下划线标签条，选中项自动滚入视野。已有两套，重复。 |
| 52 | 颜色：`MochiColorWell`、`MochiColorPickerSheet`、`MochiSeedPalette`、`MochiSeedSwatch` | ❌ | `TemplateColorPicker` 自研 HSV 取色 + 最近使用色。 | 底部面板取色器 + 取色块 + Material You 种子色。和现有自研取色重复，且面板材质是 mochi 那套。 |

## 二、导航与页面转场（指南，不在 52 个组件页内）

| 项 | mochi 类名 | 结论 | 接入前：FitNote 现在的效果 | 接入后 / 处理方向 |
|---|---|---|---|---|
| 导航与页面转场 | `MochiNavHost`、`MochiNavigator`、`MochiPageTransition`、`NavSwipeBack`、`MochiNavCoverBackdrop`、`MochiTabPageTransition`、`MochiTitleBar`、`MochiBackButton` | 🔶（不整层接，按 Q5=A 借做法） | AndroidX `NavHost` 24 条路由 + 自研预测性返回：拖动时子页缩成 86% 圆角卡片并压暗，松手后用 `PixelCopy` 抓整窗帧裁成静态图飞回来源；只有 `template/{id}`、`workout/{date}`、`action-history/{actionId}` 三条路由登记了来源，其余子页松手只是缩小淡出；全屏右滑不自绘。容器变换（日历格 → 训练页、模板卡 → 详情、动作历史 → 详情）由 `WorkoutShareTransition` / `ContainerTransform` / `WorkoutShareOverlay` 自绘。整体上「进入容器变形 → 退出缩回容器」两段式，衔接不够顺。 | 换成 mochi 导航是整层另一套：String 路由栈 + 侧推转场 + 跨页共享顶栏 + 手势进度直接驱动页面几何 + 全屏右滑（34 处 navigate、25 处 popBackStack、12 个文件、顶部五页常驻宿主和玻璃弹窗/面板宿主都要重接，还要碰 Mochi 的 backdrop 栈）。不整层接；只把 mochi 的「一个进度值全程驱动页面几何」做法移植到现有 `NavHost` 的预测性返回和容器变换上：拖动 / 松手 / 取消共用同一进度，取消弹簧回弹、提交按手指速度，容器变形进入和退出用同一条进度线，其余子页补来源，替代抓帧飞静态图的两段式。 |

## 三、配套主题与依赖（接入边界）

| 项 | 处理 |
|---|---|
| `MochiTheme` 根主题（配色 / 字阶 / 圆角 / 系统栏 / 刷新率 / 宽色域窗口效果） | 不接，FitNote 保持 `FitNoteTheme`。 |
| `MochiHostTheme` / `mochi-material3` 的 `MochiMaterialTheme` | 只在用到 mochi 组件的子树局部包一层，把 FitNote 的 `colorScheme` / `typography` / `shapes` 映射过去。 |
| `mochiGlassMaterials()` 与 mochi 玻璃引擎（`effect/glass/*`、GL 着色器） | 不启用，全部走默认纯色材质；玻璃只用 FitNote 的 kyant backdrop 玻璃。 |
| `MochiTheme(materials = …)` 默认值 | 默认即纯色（`MochiMaterials()` 全为 `null`），不传材质参数就不会出现 mochi 玻璃。 |