# 自定义程序接口规范

给写程序的人（目前就是 AI 作者本人）看的最小规范。实现都在 `app/src/main/java/rocks/gorjan/gokixp/apps/custom/` 里：Program.kt（粗接口和登记表）、DeclaredPrograms.kt（数据声明的解析、校验和三种声明程序）、StatsView.kt、DesktopDialogueView.kt。接进 MainActivity 的点：initializeCustomPrograms()、getCustomProgramsList()、findInternalApp()、openProgramWindow()、attachDesktopDialogues()。

## 一、粗接口（主接口）

一个程序就是一段代码，实现这个约定，登记进总表，就能在桌面和开始菜单出现、点开运行。窗口大小、内容怎么画、行为，全由程序自己决定，接口不约束，也不要求声明式写法。

```kotlin
interface Program {
    val pkg: String                 // 身份：声明程序是 "custom.<id>"，内置程序以后迁进来用现有的 "system.<id>"
    val name: String                // 显示名
    fun icon(context: Context): Drawable?   // 图标，拿不到就给 null，列表那边有兜底图
    fun launch(activity: MainActivity)      // 被点开时干什么，完全由程序自己决定
}
```

常见情形（一个内容视图 + 标准窗口）不用自己开窗，继承现成的方便基类：

```kotlin
abstract class WindowProgram : Program {
    open val title: String get() = name     // 窗口标题，默认就是程序名
    open val widthDp: Int = 440             // 初始窗口宽（dp）
    open val heightDp: Int = 340            // 初始窗口高（dp）
    open val resident: Boolean = false      // 常驻标记：true 的程序启动时由启动器自己打开
    open fun residentPositionDp(screenWidthDp: Int, screenHeightDp: Int): Pair<Int, Int>? = null
                                            // 常驻程序的首次窗口位置（左上角，dp）；只在没有存过窗口状态时用
    abstract fun buildView(activity: MainActivity): View   // 交出窗口内容
    open fun onWindowClosed() {}            // 窗口关掉时的收尾，可不写
    // launch 已实现：走 MainActivity.openProgramWindow，走现成的窗口外壳
}
```

登记表是一个 object（Program.kt 里的 ProgramRegistry）：

```kotlin
object ProgramRegistry {
    fun register(program: Program)   // 按 pkg 存，后登记的覆盖先登记的
    fun clearDeclared()              // 只清 custom. 开头的（声明程序每次启动按设置重建）
    fun find(pkg: String): Program?
    fun all(): List<Program>         // 按登记顺序
}
```

登记之后还差一步才点得开：MainActivity 把每个登记程序往 systemAppActions 动作表里放一条 `{ program.launch(activity) }`（initializeCustomPrograms 里做的）。代码写的程序要登记，照着 initializeCustomPrograms 的写法做：ProgramRegistry.register(...) 加 systemAppActions[pkg] = { ... }，时机要在 initializeCustomPrograms 之后（它会 clearDeclared，只清 custom. 的；如果代码程序也用 custom. 包名，要在它之后登记）。

启动和列表的现成路子（不用再接）：

- 开始菜单程序列表、桌面图标、固定、快捷启动栏都从 findInternalApp / getCustomProgramsList 取到声明程序；启动统一走 launchSystemApp（动作表）。
- MainActivity.isSystemApp() 现在认 system. 和 custom. 两个前缀，含义是"启动器内部程序"（不是真实安装的包）。靠这一条，pruneUninstalledIcons 自动跳过 custom. 图标（那个大坑不用再单独处理，但改 isSystemApp 时别把 custom. 弄丢）。
- 桌面图标的图标走 loadAppIcon 的 custom. 分支 → ProgramRegistry.find(pkg).icon()。
- 窗口标识（windowIdentifier）就是 pkg，任务栏跟踪、重复打开聚焦都现成。

## 二、细接口（数据声明，不用写代码）

设置键 `custom_programs`，值是 JSON 数组字符串，和 desktop_icons 一样的存法，普通导入导出和完整导出都自动带走（就是个普通字符串值，FullBackup 不用特殊处理）。每条声明一个程序：

```json
[
  {"id": "taskmgr", "name": "Task Manager", "icon": "game:icon_desktop_game.png",
   "type": "stats", "params": {"followers": 1024, "stress": 35, "affection": 55, "darkness": 10}},
  {"id": "note1", "name": "备忘", "icon": "game:icon_desktop_text.png",
   "type": "text", "params": {"title": "备忘", "text": "这里写要显示的话。"}},
  {"id": "jine_dialogue", "name": "超天酱", "icon": "game:icon_cho.png",
   "type": "dialogue",
   "params": {"name": "超天酱", "portrait": "game:icon_cho.png", "visible": true,
              "lines": ["第一句。", "第二句。"]}}
]
```

顶层字段：

| 字段 | 必填 | 规则 |
|---|---|---|
| id | 是 | 只许小写字母、数字、下划线；包名 = "custom." + id |
| name | 是 | 非空字符串，显示名 |
| icon | 否 | 图标引用，格式见第三节；缺省或图读不到时列表用兜底图 |
| type | 是 | "text"、"stats"、"dialogue" 三选一 |
| params | 否 | 对象，按 type 校验；缺省按空对象处理 |

各 type 的 params 字段：

**text**（开一个窗口显示一段话，正文可滚动）

| 字段 | 必填 | 规则 |
|---|---|---|
| text | 是 | 非空字符串，正文 |
| title | 否 | 字符串，窗口标题；缺省用 name |

窗口固定 440×360dp。

**stats**（假任务管理器面板：粉丝大字 + 压力/好感/阴暗三行带走势图 + 点行看评语；数值只在窗口开着时每秒缓慢漂移，规则和评语原文搬自独立版，见 StatsView.kt。第 8 步起数值只有一份：存在共用状态 AmeState 里（见第六节），面板只是看它的窗口；下面这四个参数改成只在第一次运行时给共用状态播种，之后以共用状态为准，声明里写什么都不再覆盖）

| 字段 | 必填 | 规则 |
|---|---|---|
| followers | 否 | 数字，≥0；缺省 3842 |
| stress | 否 | 数字，按 0..100 收；缺省 42 |
| affection | 否 | 数字，按 0..100 收；缺省 55 |
| darkness | 否 | 数字，按 0..100 收；缺省 18 |

窗口固定 400×520dp。四个状态图标在 assets/custom_program_stats/ 里（从独立版搬的），不在图标池里。

**dialogue**（桌面对话框，不是窗口：挂在桌面层右下角，窗口会盖住它，回到桌面它还在；点一下换下一句，停在最后一句）

| 字段 | 必填 | 规则 |
|---|---|---|
| lines | 是 | 字符串数组，至少一条，每条必须是字符串 |
| name | 否 | 字符串，名牌；缺省 "超天酱" |
| portrait | 否 | 头像引用，格式同 icon；缺省不显示头像 |
| visible | 否 | 布尔；缺省 true。false 时桌面上不挂，但程序仍在列表里，点开会把对话框显示出来 |

多个 dialogue 程序同时 visible 时，对话框从右下角向上叠（每个约 168dp 间距）。台词内容由声明给，归用户定；代码里只有一条占位示例（DeclaredPrograms.DEFAULT_JSON，设置键缺失时才用）。

## 三、包名和图标约定

- 包名：声明程序一律 "custom." + id。id 不许带点，所以冒充不了 system.。
- 图标引用只有一种写法：`game:<文件名>`，文件在安装包的 assets/custom_program_icons/ 里（21 张游戏图标那个池子），文件名带扩展名（如 icon_cho.png），不许带路径分隔符和 ".."。池子里没有的图，先把图加进那个文件夹再引用。
- 图标读不到不算声明错误：列表和桌面用兜底图（programs_98），程序照常能开。只有引用格式写错（不是 game: 开头、带路径）才整条跳过。

## 四、校验规则全表

解析在 DeclaredPrograms.parse，一条一条来，任何一条不合格只跳过它并 Log.w（tag 是 DeclaredPrograms），不影响其他条目，更不会让应用崩。整个值不是合法 JSON 数组时，一条都不登记，只记一条日志。

| 检查 | 不合格的后果 |
|---|---|
| 条目不是 JSON 对象 | 跳过这条 |
| id 缺失、不是字符串、空白、含小写字母数字下划线以外的字符 | 跳过这条 |
| 包名和内置程序（systemAppActions 已有键）或先前已接受的条目重名 | 跳过这条 |
| name 缺失、不是字符串、空白 | 跳过这条 |
| type 缺失、不是字符串、不在三种之内 | 跳过这条 |
| icon / portrait 存在但不是字符串，或不是合法的 game: 引用 | 跳过这条 |
| params 存在但不是对象 | 跳过这条 |
| text：params.text 缺失、不是字符串、空白 | 跳过这条 |
| text：params.title 存在但不是字符串或空白 | 跳过这条 |
| stats：四个数值字段存在但不是 JSON 数字 | 跳过这条（是数字但超范围不跳过，按边界收） |
| dialogue：params.lines 缺失、不是数组、为空、含非字符串元素 | 跳过这条 |
| dialogue：params.name 存在但不是字符串或空白 | 跳过这条 |
| dialogue：params.visible 存在但不是布尔 | 跳过这条 |

## 五、内置程序以后怎么迁进来

下一步的事，这一批没做。迁法已经留好口子：

1. 每个内置程序写一个 Program 实现：pkg 用它现有的 "system.<id>"，name 用现有显示名，icon() 返回它现在在 getSystemAppsList 里用的那张图，launch() 里调它现有的 showXxxDialog()（或者改成 WindowProgram，把内容视图交出来）。
2. 在 initializeSystemApps 里（或紧挨着的地方）把它们 register 进 ProgramRegistry，动作表照旧登记——动作表本来就是它们的，不用动。
3. getSystemAppsList() 改成从登记表生成（或者直接让 findInternalApp 先查登记表），原来那张手写清单就可以删掉。
4. isSystemApp、prune、图标、任务栏这些路子认的是前缀和动作表，不认清单来源，所以迁移过程中行为不变。一个一个迁，迁一个验一个；没迁的继续走老清单，两边可以共存（findInternalApp 先查 system 清单再查登记表生成的 custom 清单，迁移时把查登记表放在查老清单前面，或者让 getSystemAppsList 本身从登记表出）。

## 六、共用状态 AmeState（第 8 步起，接口的一部分）

几个程序要互相沟通时，不要互相直接调用，共用一份状态：`apps/custom/AmeState.kt` 里的 object AmeState。它就是原版游戏里 StatusManager 的位置：粉丝数、压力、好感、阴暗、在不在直播，只此一份，任何程序读到的都是同一组数。

```kotlin
object AmeState {
    var followers: Long; var stress: Int; var love: Int; var yami: Int; var streaming: Boolean  // 只读，改走下面的口子
    fun init(context: Context)                 // 从设置仓库读入，反复调没事
    fun setFollowers(v: Long); fun setStress(v: Int); fun setLove(v: Int); fun setYami(v: Int)  // 0..100 收边（粉丝只收下限），写回仓库并通知
    fun setStreaming(on: Boolean)
    fun tick()                                 // 一秒漂移（假任务管理器的老规则），任务管理器开着时由它每秒调
    fun pokePhone()                            // 喊一声"她正在看手机"（WHAT_PHONE），不是数值，是一下子
    fun seedIfNeeded(followers, stress, love, yami)  // 只在第一次运行时（ame_seeded 没置位时）播种
    fun addListener(l: (String) -> Unit); fun removeListener(l: (String) -> Unit)
    fun notifyChanged(what: String)            // WHAT_STATS / WHAT_STREAMING / WHAT_PHONE 三种
}
```

规矩就三条：

- 存的地方是同一个设置仓库，新键前缀 `ame_`（ame_followers、ame_stress、ame_love、ame_yami、ame_streaming、ame_seeded），跟随导入导出，关掉重开还在。
- 通知是最简的那种：谁改了状态就喊一声（带一个 what 标签说明改的是哪类），登记过的监听者自己决定要不要反应。没有事件对象、没有队列、没有优先级。
- 以后新程序要用她的数值，一律读 AmeState，不要自己再存一份；要影响别的程序，就改 AmeState 并让通知自己走。

## 七、常驻程序（第 8 步的三个代码程序）

登记在 `apps/custom/ResidentPrograms.kt`，由 MainActivity.initializeResidentPrograms() 在声明程序之后登记（顺序就是打开顺序）：

| pkg | 程序 | 内容 |
|---|---|---|
| custom.jine | JINE | 聊天窗口，引擎在 JineEngine.kt，界面在 JineView.kt |
| custom.taskmgr | Task Manager | StatsView 绑共用状态 |
| custom.webcam | Webcam | 摄像头窗口，规则和素材见下 |

三者都带 resident 标记，启动时自动打开；首次位置由 residentPositionDp 给（webcam 右上、JINE 靠左、任务管理器居中偏下），之后按用户拖过的位置恢复。

**webcam 的素材**：`assets/webcam_ame/`——index.json 是每个动画的关键帧表（开始秒数 + 帧图文件名），每个动画一个同名文件夹放帧图，帧图和时间都从游戏的动画 bundle 里逐帧提出来的；bg_stream.png 和银/金盾背景图也在这个文件夹根下。播哪个动画的规则在 WebcamView 里，照原版 WebCamManager 移植（分档、压力换表情、摸头、活动动画的同档级联）。

**JINE 的数据**：`assets/jine/linemaster_cn.json`——flow 是游戏 LineMaster 数据表按原顺序的简体中文正文（说话人 ame/pi，带图消息标了 image 编号，但图本体没找到落点，界面只显示文字）；replies 是她对玩家表情包的罐头回复池（Jine_Reply_*）。表情图在 `assets/jine/stamps/`，文件名就是回复池的键（ok、saikouka、pien、doudemoii、gomen、sibou、love、sorena）。进度和聊天记录存 ame_jine_next、ame_jine_history 两个键。推进方式是桌面替代做法（原版靠剧情节点）：按表顺序小段定时推进，选项处停住等点，详见 CHANGES.md 第 8 步。
