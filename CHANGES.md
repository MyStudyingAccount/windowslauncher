# 魔改总变更说明

这份文件记录这一批魔改一共改了什么：五步（样式接口、完整导出、快捷启动栏、中文界面、字体自定义）每一步改了哪些文件、加了哪些设置键、导入导出的格式有什么变化。文件路径都相对于源码树根目录 `src/windowslauncher-2.1.7/` 写。没有做"自定义程序接口"（原设计 B），按要求推迟了，它的任何部分都不在这批改动里。

硬约束的落实情况：设置仓库的名字（taskbar_widget_prefs）和原有备份 JSON 的结构都没有动，新键只增不改，老的导入文件在新版上继续能导入；包名保持 rocks.gorjan.gokixp；本机没有尝试构建（内存不够），构建验证走 GitHub Actions。

## 新增设置键清单（全部键）

样式类（值都是字符串，存在同一个设置仓库里，能跟随导入导出）：

- style_title_start、style_title_end：积极状态窗口标题栏渐变的起止颜色，写 "#RRGGBB"。
- style_title_inactive_start、style_title_inactive_end：非积极状态标题栏渐变的起止颜色。
- style_face：窗口底色。
- style_border_dark：边框深色线的颜色。
- style_title_text：标题文字颜色。
- style_frame_outer：最外圈再加一圈的颜色，可选，不写就没有这一圈。
- style_frame_image：边框图的文件名，图放在应用私有目录的 imported_icons 文件夹里。
- style_frame_slice：边框图的四个切边数，写成"左,上,右,下"，单位是图上的像素。
- style_frame_mode：边框的边怎么变长，"stretch" 是拉伸（默认），"tile" 是平铺。
- style_font_file：字体文件名（.ttf 或 .otf），文件放在应用私有目录的 fonts 文件夹里。

功能类：

- quick_launch_apps：任务栏上快捷启动排的应用列表（第 3 步原本放在开始菜单底部，第 9 步挪到任务栏），包名用逗号连成一个字符串，格式和原有的 pinned_apps 一样，内置程序（system. 开头的名字）也可以放。
- ame_jine_last_day：JINE 上次发送"每日一条"消息的日期（第 9 步新增，格式 "YYYY-MM-DD"，本机日期）；ame_ 开头的其他键见第 8 步。

另外还有一处不是新键、是原有键的新值写法：custom_icons 系列键里，某个应用的图标路径可以写成 "asset:<文件名>"，指向应用内置的图标素材池（见第 2 步）。

---

## 第 1 步：样式接口（颜色 + 边框图案）

### 做法说明

样式的值统一由一个新文件 StylePrefs 读取：每次 ThemeManager 构造的时候（也就是任何窗口画出来之前）把 style_ 开头的键读一遍，读不到或者格式不对就当没有设置，所有地方退回原版颜色，所以没写样式键的导入文件行为和原版一模一样。只有 Windows Classic 这一个外观吃这套样式，其他外观（XP、Vista、7、3.1）不看这些键。

颜色的接法：标题栏渐变、窗口边框、按钮这三样在原版里共用同一套画法，新代码在它们原来取颜色和取背景图的位置先问一遍样式，样式有值就用样式的值现画一份，没有就走原来的资源文件。窗口正文的底色走的是应用已有的 Plus! 主题换色通道：没有 Plus! 主题生效时，样式的底色顶替那个位置，这样窗口正文、开始菜单面板、对话框内容区会跟着底色一起变，不会出现边框变了、正文还是灰色的情况。标题栏上的最小化、最大化、关闭、还原四个按钮在原版里是整张图片（灰底黑字），构建时按游戏配色重画了：粉色底（#F0D1F1）、白色亮边、紫色暗边（#7B59D2 和 #4D23CF）、紫色符号（#4D21CB），符号的形状是从原图上量下来的，没有改位置和大小。

边框图案的接法：新写了一个九宫格绘制类 NinePatchDraw，用户给一张完整的边框图，它按四个切边数把图切成九块来画（四个角原样、四条边拉伸或平铺、中间填底色），画法细节和量切边数的方法写在 MOD-PLAN.md 的附录二里。窗口框架（WindowsDialog）在 Classic 外观下先试边框图，图能读到就用图当框架背景，并按切边数留出内容边距；读不到就退回颜色画法。默认不内置任何边框图，不设置边框图时外观和原版完全一样。MOD-PLAN 附录二里还写了以后用游戏原图 windowbase_active.png 做默认糖糖边框图的可行性结论：可行，图的结构天生就是层叠的边框带，切边数很好量。

### 改动文件

新增：

- app/src/main/java/rocks/gorjan/gokixp/winui/StylePrefs.kt（样式键的定义和读取）
- app/src/main/java/rocks/gorjan/gokixp/winui/NinePatchDraw.kt（九宫格绘制）
- app/src/main/java/rocks/gorjan/gokixp/winui/StyleDrawables.kt（按样式现画标题栏渐变和边框）

修改：

- app/src/main/java/rocks/gorjan/gokixp/winui/WinPalette.kt（Classic 的调色板在底色被设置时整体换色）
- app/src/main/java/rocks/gorjan/gokixp/winui/dialog/WinSkin.kt（调色板改成每次取用时现算，给 Classic 留出换色余地）
- app/src/main/java/rocks/gorjan/gokixp/winui/dialog/ClassicSkin.kt（Classic 改走会读样式的调色板入口）
- app/src/main/java/rocks/gorjan/gokixp/winui/WinWindow.kt（winui 窗口的标题栏渐变接样式）
- app/src/main/java/rocks/gorjan/gokixp/theme/ThemeManager.kt（构造时刷新样式读取；新增"当前实际底色"的查询，给换色通道用）
- app/src/main/java/rocks/gorjan/gokixp/WindowsDialog.kt（窗口框架接边框图和颜色边框；标题栏接渐变和标题文字颜色；聚焦和失焦时切换积极和非积极两套）
- app/src/main/java/rocks/gorjan/gokixp/FloatingWindowManager.kt（窗口显示时按样式底色给正文换色）
- app/src/main/java/rocks/gorjan/gokixp/MainActivity.kt（新增 classicBorderBackground() 统一入口，按钮的五处取背景改走它；Plus! 换色的回落底色改成实际底色；开始菜单打开后给两个面板补回样式边框）
- app/src/main/java/rocks/gorjan/gokixp/apps/briefcase/BriefcaseDialogs.kt（公文包对话框的按钮背景改走同一个入口）
- app/src/main/res/drawable/win98_title_bar_minimize.jpg、win98_title_bar_maximize.jpg、win98_title_bar_close.jpg、win98_title_bar_restore.jpg（四张标题按钮图按游戏配色重画，尺寸仍是 89×77）

MOD-PLAN.md 末尾新增了附录二（边框图案的九宫格做法）。

---

## 第 2 步：图标 asset: 写法 + 完整导出（带全部媒体资源）

### 图标 asset: 写法

custom_icons 的对应关系里，图标路径新增第三种写法 "asset:<文件名>"，指向打进应用里的图标素材池：app/src/main/assets/custom_program_icons/，这一批把之前做好的 21 张游戏图标 PNG 放了进去。素材池里的图随应用走，永远不会丢，所以读取失败时不会像导入图那样把对应关系删掉（原代码读不到图就删对应关系，对素材池的图改成了保留）。解析对应关系的老 bug 一并修了：原来是按每一个冒号切分，一条只能切出两段，asset: 的值自带第二个冒号会被整条丢掉；现在只按第一个冒号切，包名里没有冒号，老数据切出来的结果和原来一模一样。换图标的选图窗口里也多了一个"Game Icons"分组，能直接从素材池里挑图（挑中后存的是素材路径写法，和 asset: 等价）。

### 设置键审计（哪些键指向文件）

做完整导出之前，把设置仓库里所有值是文件路径或者 URI 的键审计了一遍，结果如下：

| 键 | 现在存的形式 | 完整导出怎么处理 |
|---|---|---|
| wallpaper_classic_uri、wallpaper_xp_uri、wallpaper_vista_uri、wallpaper_win7_uri、wallpaper_win31_uri（五种外观各一份壁纸） | content:// URI，用户从系统选图器选的图 | 读出图片本体打包，导入时落到私有目录并把键改写成指向新文件的 file:// 地址 |
| screensaver_custom_video（屏保的自定义视频） | content:// URI，用户选的视频 | 同上，读出视频本体打包并改写 |
| wallpaper_classic_path 等五个 path 键 | 安装包内素材的路径（wallpapers/…、plus95/… 这类） | 图在应用安装包里，换设备装的还是同一个应用，不用打包，清单里标成 bundled |
| user_icon_path（开始菜单里的用户头像） | "default" 或者安装包内素材路径 | 同上，标 bundled |
| custom_icons_98、custom_icons、custom_icons_vista、custom_icons_7、custom_icons_31（五组图标对应关系） | "包名:路径"用分号连成的对应表，路径是 imported_icons/<文件名>（私有目录相对路径）或者素材路径 | imported_icons 文件夹整个打包；值本身是相对名，换设备不用改写 |
| style_frame_image（边框图） | imported_icons 文件夹里的文件名 | 同上，跟着文件夹走 |
| style_font_file（字体） | fonts 文件夹里的文件名 | fonts 文件夹整个打包，跟着走 |
| start_banner_98（开始菜单侧边条） | 看着像文件，其实是资源名字符串（start_banner_2000 这类），对应应用内置的一张图 | 不是文件，不处理。审计时特别记下，免得以后误判 |

其余的键（desktop_icons、window_states、记事本的笔记、天气数据、自定义名字等）存的是 JSON 或者纯文本，本身就在设置文件里面，跟着设置走，不涉及文件。

### 完整导出的格式

导出时选单里多了一项"Full Backup (ZIP file)"（导出到本地文件；普通 JSON 的本地和 Google Drive 两个选项不变）。ZIP 里有四类东西：

- settings.json：就是原来的设置备份，里面的值一个字不改。
- manifest.json：清单，记录上面审计表里每个键的去向——值是什么形式（content_uri、file_uri、file_path、bundled、private_file）、文件打进了包里的哪个位置（status 是 packed）、本来就在应用里（bundled）、跟着整个文件夹走（folder）、还是读不到（missing）。
- media/<键名>.<扩展名>：单个文件键背后的文件本体（五张壁纸、屏保视频），用键名命名，所以同一个键每次导出的位置都一样。
- files/imported_icons/<原文件名>、files/fonts/<原文件名>：两个私有文件夹的全部文件，按原名打包，包括暂时没有键指向的文件，保证导出和导入是文件夹的原样镜像。

某个文件读不到（比如选图时给的读取授权被系统收回了），导出不会失败：清单里把这个键标成 missing，其余照常导出，导出完成后界面上会提示哪几个键的文件没带上。

导入时先看文件头两个字节：是 "PK" 就按完整备份走，不是就按原来的 JSON 备份走，老的 JSON 文件导入路径一行没动。完整备份的导入顺序是固定的：先校验 settings.json 是合法的 JSON 对象（校验不过就整体放弃，现有设置一个字不动），然后把文件全部落到私有目录（files/ 下的按原相对位置落，media/ 下的落到 files/bundled_media/<键名>.<扩展名>，同一个键永远落到同一个位置，重复导入结果一致），再按清单改写设置里对应的键（packed 的改写成指向新落点的 file:// 地址；missing 的把键删掉，让它回到默认，而不是留一个指向旧设备的死地址），最后才把改写后的设置整体恢复并重启界面。

有一处配套的小改动：屏保视频原来的读取代码要求这个 URI 必须持有系统的持久读取授权，完整备份搬过来的视频是私有目录里的 file:// 地址，没有这种授权、也不需要，旧代码会把它当成"授权丢了"直接忘掉。所以读取处加了一条：地址是私有目录内的 file:// 且文件确实在，就直接认可。这条只对应用自己目录里的文件生效，外部地址仍然走原来的授权检查。

### 跨设备导入后"一模一样"的覆盖范围

保证带过去的：

- 全部设置本身（桌面布局和分页、图标对应关系、任务栏固定、快捷启动列表、样式键、字体键、窗口状态、各内置程序的设置、记事本笔记等文本数据）。
- 五种外观各自的自定义壁纸图片本体（导出时读得到的前提下）。
- 屏保的自定义视频本体（同上）。
- imported_icons 文件夹的全部文件：用户导入的图标图片、边框图。
- fonts 文件夹的全部文件：字体文件。
- 素材路径类的值（内置壁纸、用户头像、asset: 图标）不用带文件，装的同一个应用里本来就有。

带不过去或者这次没覆盖的，老实列出来：

- 普通 JSON 导出（包括 Google Drive 那一份）仍然不带任何文件，和原版一样；只有完整导出带。
- 导出时就读不到的文件（授权被收回、原文件被删）带不过去，清单标 missing，导入后那个键回到默认设置。
- 指向设备公共存储的文件不在打包范围：比如 Winamp 播放列表里存的歌曲地址，播放列表文本会跟着设置过去，但歌曲文件本体在手机存储里，不打包，换设备后列表还在、歌不在。
- 不在设置仓库里的东西不归备份管：用 Shizuku 设的默认桌面指向、系统层面的权限授予状态、各应用在别处存的数据（比如公文包同步下来的文件本体）。
- content:// 的读取授权本身不迁移，也不需要迁移：文件本体已经搬进应用私有目录，导入后键指向的是私有文件。
- 从官方版本迁到魔改版的那一次仍然要手选一遍 21 张图标图：官方版本没有完整导出功能，这一次省不掉；在魔改版里做过一次完整导出之后，再换设备就是一份 ZIP 的事。

### 改动文件

新增：

- app/src/main/java/rocks/gorjan/gokixp/FullBackup.kt（完整导出的打包、清单、解析全在这里）
- app/src/main/assets/custom_program_icons/（21 张游戏图标 PNG，素材池）

修改：

- app/src/main/java/rocks/gorjan/gokixp/MainActivity.kt（对应关系解析改成只切第一个冒号；取图新增 asset: 分支且失败不删对应关系；选图窗口加"Game Icons"分组；导出选单加完整导出一项并新增对应的导出启动器；导入改成先按文件头分流 ZIP 和 JSON；新增 importFullBackup()；屏保视频读取认可私有目录文件）

---

## 第 3 步：搜索栏改快捷启动栏

Classic 开始菜单底部原来是一整条搜索框，现在换成一排快捷启动图标：最多 6 个，图标 28dp，一点就打开对应的应用（打开方式和在应用列表里点它一样，内置程序走内置程序的打开路径），打开后菜单自动收起。这一排的最右边留了一个搜索按钮（用的还是原来搜索框上那个运行图标），点它会在原地把这一排换成原来的搜索输入框并自动聚焦、弹出键盘；菜单关掉再打开时会自动回到图标排。其他外观（XP、Vista、7、3.1）的开始菜单没有动，尤其是 3.1 的搜索框还兼作命令行输入用，没有碰。

应用列表存在新键 quick_launch_apps 里，格式和 pinned_apps 一样，普通备份和完整备份都能带走。这一版没有做在应用里编辑这一排的界面，列表靠导入设置文件来改（在导入文件里写好 quick_launch_apps，导入之后底部那排就是写好的样子），和原计划一致。

改动文件：

- app/src/main/res/layout/start_menu_98.xml（底部条改成"快捷启动排 + 隐藏的搜索框"两件套，搜索框的原有属性全部保留）
- app/src/main/java/rocks/gorjan/gokixp/MainActivity.kt（新键常量和上限常量；读取列表、填充图标排、展开和收起搜索框的函数；开始菜单的设置、打开、带搜索打开、关闭四处接上）

---

## 第 4 步：中文界面

### 做了的部分

新增了 app/src/main/res/values-zh-rCN/strings.xml，把 res/values/strings.xml 里的 16 条字符串全量翻成了简体中文（app_name 保留英文原名，是应用名；lorem_ipsum 是占位用的拉丁文假文，原样保留；Windows 3.1 程序管理器的四个菜单项按 Windows 中文版的习惯写成"文件(F)"这种形式，保留了快捷键字母）。用词按大白话和 Windows 中文版的习惯来，比如设置、屏幕保护、下一步。

### 语言切换的现状和建议

应用里没有任何语言切换设置，也没有自带的多语言机制（查过代码，没有语言相关的设置键和切换入口）。安卓应用的标准行为是跟随系统语言：手机系统是简体中文时，系统会自动用 values-zh-rCN 里的中文；系统是英文时用默认的英文。他的手机系统本来就是中文，所以跟随系统就够了，不需要自造切换器。这一条只是现状说明，没有为此改任何代码。

### 写死的英文字符串清单（这次没有改的部分）

原版应用的界面文字绝大部分不走 strings.xml，是直接写死在布局文件和代码里的，所以上面那份翻译能覆盖的只是很小一部分。清点结果：

- 布局文件里写死的文字（android:text、android:hint、android:contentDescription 直接写英文）：一共约 273 处。最多的几个文件：res/layout/wallpaper_selection_content.xml 约 61 处（壁纸选择窗口），start_menu_win7.xml 约 15 处，windows_explorer_31.xml 约 14 处，windows_explorer_98.xml 约 9 处，program_notepad.xml 约 8 处，start_menu_31.xml 约 7 处，start_menu_98.xml、start_menu_xp.xml、program_wmp_98.xml、program_welcome_31.xml 各约 6 处，其余散在各个任务栏和程序窗口的布局里。
- 代码里写死的文字：给控件赋文字（.text = "…"）约 53 处，通知文字（showNotification）约 41 处，对话框标题（setTitle）约 20 处，另外还有菜单项、按钮文字、提示气泡等散处，没有逐条数完。
- 这一批魔改自己新加的英文也算在内：选图窗口的"Game Icons"分组名、导出选单的"Full Backup (ZIP file)"、完整导出导入的几条通知文字，都是写死在代码里的英文。

要把界面真正全量中文化，需要把这些写死文字逐条抽进 strings.xml 再逐条翻译，是一项独立的大工程，这次按要求只列清单、没有动代码结构。

---

## 第 5 步：字体自定义

### 做法说明

新键 style_font_file 存字体文件名，文件放在应用私有目录的 fonts 文件夹里。这个文件夹已经在第 2 步的完整导出里整个打包（files/fonts/），导入时先落文件、再恢复设置，和图片是同一套机制，所以字体能跟着备份走。默认不内置任何字体文件，仓库里那份 Zpix 字体这次没有放进去，留着以后打示例包时再用。

新写了一个 FontHelper，只负责一件事：按 style_font_file 把字体文件读成 Typeface，读不到就返回空。读出来的字体按文件名、大小、修改时间缓存，换了一个同名文件不用重启应用就能生效。

接入点找的是应用原有的统一字体入口：MainActivity 的 getThemePrimaryFont() 和 getThemeSecondaryFont() 是全应用拿主题字体的两个源头，在这两个源头上让用户字体优先返回，下游所有走它们的控件就都换了。具体覆盖到：

- 开始菜单的应用列表（AppsAdapter 从主字体源头取字体）。
- 开始菜单的命令列、桌面图标的名字、右键菜单（都走 applyThemeFontToTextView，它从两个源头取字体）。
- 对话框内容（applyThemeFontsToDialog 改成优先把用户字体刷到整个对话框的文字控件上）。
- 记事本、快速查看小部件（它们也从主字体源头取字体）。
- 窗口标题（WindowsDialog 的标题文字单独接了 FontHelper，因为它不走上面两个源头）。
- 任务栏：时钟、托盘和开始区域的文字（任务栏的文字字体写在布局里，不走源头，所以在任务栏每次重建时把用户字体刷一遍整个任务栏）；任务栏上的窗口按钮文字（WindowsDialog 建按钮时单独接）。

没有覆盖到的，老实列出来：

- winui 工具包自己画的文字（显示属性那类窗口内部的文字是它自己的画笔按资源字体画的，不走上面两个源头），这次没有接。
- 各个内置程序窗口里直接在布局里写了字体属性的文字（比如播放器、时钟程序内部），没有逐个去接。
- 其他外观（XP、Vista、7）里做成图片的文字（比如开始按钮本身是图片）换不了，那是图片不是字体。
- 任务栏重建之后动态加进去的托盘小项，可能要等任务栏下一次重建才换上字体。

没设置 style_font_file、或者文件不在、或者文件损坏读不出来时，所有接入点都退回原来的主题字体，外观和原版一模一样。

### 改动文件

新增：

- app/src/main/java/rocks/gorjan/gokixp/winui/FontHelper.kt（读字体文件并缓存）

修改：

- app/src/main/java/rocks/gorjan/gokixp/winui/StylePrefs.kt（新增 style_font_file 键的定义和读取）
- app/src/main/java/rocks/gorjan/gokixp/MainActivity.kt（两个主题字体源头优先返回用户字体；对话框字体刷子优先用户字体；任务栏重建时刷用户字体）
- app/src/main/java/rocks/gorjan/gokixp/WindowsDialog.kt（窗口标题和任务栏按钮文字接 FontHelper）
- app/src/main/java/rocks/gorjan/gokixp/FullBackup.kt（fonts 文件夹列入完整导出的打包范围，style_font_file 在清单里记为跟着 fonts 文件夹走）

---

## 自查结果

本机没有构建（内存不够、Gradle 守护进程起不来，按约定不尝试），构建验证走 GitHub Actions。写完之后做的静态自查：

- 改动过的 12 个 Kotlin 文件逐个做了括号配平检查（大括号、圆括号、方括号都配平，差值为 0）。
- 改过的两个 XML（start_menu_98.xml、values-zh-rCN/strings.xml）都通过了 XML 解析，没有格式错误。
- 样式键名一致性：StylePrefs 里定义的 12 个键和 FullBackup、MainActivity 里引用的键名逐个对过，没有拼写出入。
- 快捷启动栏用到的四个新控件 id（search_bar_container、quick_launch_row、quick_launch_icons、quick_launch_search_button）在布局和代码两边都有，搜索按钮用的 ic_run_98 图标文件存在。
- 重画的四张标题按钮图用工具打开验过：尺寸 89×77 不变，底色是游戏粉，边是白色亮边。
- 图标素材池的 21 张 PNG 已实际复制进 app/src/main/assets/custom_program_icons/ 并清点过数量。
- 没有改 PREFS_NAME，没有改原有备份 JSON 的结构，没有新增第三方依赖（九宫格绘制和完整导出都只用系统自带的类）。

---

## 构建修复记录（2026-12-02 晚）

- 第一次魔改构建失败，唯一报错是 MainActivity.kt:5034:13 "No value passed for parameter 'transparency'"。原因：本机源码树取自 v2.1.7 标签，而上游 main 在此之后给桌面小部件的右键菜单加了"透明度"调节项（ContextMenuItem.kt 的 getDesktopWidgetMenuItems 多了一个 MenuStepper 参数），本地的 MainActivity.kt 没传它。修法：在 showDesktopWidgetContextMenu 里补传 MenuStepper，两头各调 DesktopWidgetManager.changeOpacity 一步（±OPACITY_STEP），不新增任何功能。
- 教训：以后再改代码前先拿上游 main 的最新版对一遍，不能只信标签版；这次构建只报了这一个错，说明其余文件和新版上游没有冲突。

---

## 第 6 步：内置程序内部颜色与纹理

### 用户要解决的问题

窗口的边框、标题栏、按钮归样式接口的底色管，但窗口*里面*是每个内置程序各画各的：资源管理器的菜单栏、记事本的正文区这些表面，在各自的布局里写死了 Classic 的灰（或者白），底色设置改不到它们。这一节把这些内部表面归成一类，给一个统一的设置：一个颜色，或者一张平铺的纹理图。

### 新增设置键

和以前一样存在同一个设置仓库里，能跟随普通导入导出；只有 Windows Classic 外观吃这两个键，其他外观不看。

- style_interior_color：内部表面的统一颜色，写 "#RRGGBB"。
- style_interior_image：纹理图片的文件名，图放在 imported_icons 文件夹里（和边框图同一个文件夹）。完整导出里已按老规矩登记（FullBackup 的 FOLDER_REFERENCE_KEYS 加了一条 style_interior_image → imported_icons），导出的 ZIP 会把图带走，导入时跟着文件夹一起落回来，不用改写。

两个键的优先关系：设了图片就用图片平铺；图片读不到（文件不在、解码失败）就退回颜色；两个都没设，所有程序保持原版样子，一点都不变。

### 统一入口 InteriorStyle

新增文件 app/src/main/java/rocks/gorjan/gokixp/winui/InteriorStyle.kt，只用系统自带的类，没有新依赖。它对外就三件事：

- background(上下文)：现造一个背景——纹理图读得到就给 BitmapDrawable（横竖两个方向都是 TileMode.REPEAT，一段一段拼接，不拉伸），否则给颜色的 ColorDrawable，都没设就给 null。每次调用都造新的，因为一个 Drawable 只能有一套边界，两个控件不能共用同一个实例。纹理图的解码结果按文件名、大小、修改时间缓存（和 FontHelper 一个做法），换图不用重启应用。
- applyTo(某个控件)：把上面的背景放到这一个控件上，没设内部样式时什么都不做。
- applyToTree(内容区根控件)：把内容区整棵树走一遍，把"内部表面"换成内部背景。认表面的标准是：背景是一张纯色 ColorDrawable，且颜色是已知的内部颜色之一——原版 Classic 的底色灰 #D3CEC7、Classic 主题的窗口背景色 #D4CEC6、任何一个 Plus! 主题的菜单色（被 Plus! 刷过的表面仍然是内部表面）、样式底色 style_face 本身（窗口打开时底色那一遍刚刷上的表面）。渐变、斜面边框、整张图片这类背景一律不碰——那是图片和边框，不是平的内部地面。白色也不在这个通用标准里：白的功能性表面太多（画图画布、图片查看区都是白的），认错代价大；真正属于内部的白色地面由程序自己点名用 applyTo 接（见下面资源管理器和记事本两条）。

挂载点只有一个：FloatingWindowManager.showWindow 里，原来那遍 Plus!/底色刷色之后，Classic 外观下且内部样式有设置时，对窗口的内容区（dialog_content_area）跑一遍 applyToTree。只走内容区——边框、标题栏和标题按钮在内容区之外，归底色管，不会被内部样式碰到。winui 工具包那类自己拿调色板画的程序不走控件背景，走调色板那条路，见下一段。

### winui 调色板那条路（只有颜色，没有纹理）

winui 工具包的程序（显示属性那一类自绘窗口）内部表面是从 WinPalette 取的颜色画出来的，没有控件背景可换。所以内部颜色在 Classic 调色板的推导（WinPalette.styled()）里落：设了 style_interior_color 时，调色板里整个"底色家族"（face、light、按钮上下、标题条上下、工具栏上下、任务面板上下）改用内部颜色，窗口白（window 字段）和与它相等的悬停洗色（hover、hoverEnd）也改用内部颜色。没设内部颜色时推导和以前完全一样（只有 style_face 起作用）。调色板里只有颜色、没有图片，所以这类程序只有内部颜色、没有纹理——这是做法本身的边界，不是漏接。

### 接入覆盖清单

通用入口（FloatingWindowManager 内容区一遍）覆盖到的，是布局里用 ?windowBackgroundColor（运行时就是 #D4CEC6 的纯色背景）的表面，包括：

- 资源管理器（windows_explorer_98.xml）：窗口根、顶部菜单栏。地址栏行和状态栏不在内，原因见"没覆盖"。
- 记事本（program_notepad.xml）：窗口根、顶部菜单栏、底部状态条的外框行（状态条里的三张切片图不在内，原因同上）。
- 时钟（program_clock.xml）、Internet Explorer（program_internet_explorer.xml、program_internet_explorer_7.xml）、扫雷（program_minesweeper.xml）、纸牌（program_solitare.xml）、壁纸目标对话框（wallpaper_target_dialog_content.xml）：各自布局里用 ?windowBackgroundColor 的根和条带。

点名接的白色地面：

- 资源管理器的文件区：图标网格外面那张白纸（网格的父布局），在 MyComputerApp.setupApp 里 Classic 下用 applyTo 接。网格本身没背景，透出来的就是这张纸。
- 记事本的正文区：编辑器本体、它所在的白容器、上面的图片条，在 NotepadApp.setupApp 里 Classic 下用 applyTo 接。笔记列表里"当前笔记"那一条的白底是选中高亮，代码里单独设的，没动。

winui 调色板覆盖到的：所有在 Classic 下用 WinPalette 画内部的自绘程序（显示属性那类窗口），表面范围是上面调色板那段列的字段。

### 没覆盖的清单（老实列出）

- 资源管理器的工具栏行和状态栏、记事本底部的状态条：这几条是整张画好的图片切片（explorer_98_top_*、explorer_98_bottom_*、window_bottom_*），按钮、地址栏的凹槽、状态栏的刻线都画在图里。整条换成颜色或纹理会把这些画好的东西一起抹掉，所以没动。它们旁边的菜单栏走了属性颜色，已经覆盖。
- 资源管理器左侧的装饰图（explorer_98_middle_design）和文件夹大图标区：是图画本身，不是表面。
- 画图程序的画布、照片查看器的看图区、播放器视频区：功能性的白/黑表面，按要求没动；它们的窗口根和菜单条如果用了 ?windowBackgroundColor，通用入口照常覆盖。
- winui 自绘程序只有内部颜色、没有纹理（调色板里没有图片，见上）。
- 纸牌、扫雷这类游戏的游戏区本身（牌桌绿、雷区格子）：是程序的功能画面，没动；扫雷、纸牌布局里 ?windowBackgroundColor 的部分（窗口根等）照常覆盖。
- 各个程序代码里零星写死的文字颜色、选中色、记事本正文的 markdown 底纹灰（NoteMarkdown 的 shade）：不在这次范围。
- 其他外观（XP、Vista、7、3.1）一律不看这两个键，和其他 style_ 键一致。3.1 的文件管理器菜单走 winui 调色板，但 of() 给 3.1 的是未加样式的 WIN31，所以也不受影响。

### 改动文件

新增：

- app/src/main/java/rocks/gorjan/gokixp/winui/InteriorStyle.kt（统一入口：背景生成、单控件应用、内容区整树刷内部表面）

修改：

- app/src/main/java/rocks/gorjan/gokixp/winui/StylePrefs.kt（新增 KEY_INTERIOR_COLOR、KEY_INTERIOR_IMAGE 两个键常量，Values 加 interiorColor、interiorImage 两个字段和 hasInterior 判断，refresh 里解析）
- app/src/main/java/rocks/gorjan/gokixp/winui/WinPalette.kt（Classic 调色板推导 styled() 接内部颜色：底色家族和窗口白改用内部颜色，没设时和以前一样）
- app/src/main/java/rocks/gorjan/gokixp/FloatingWindowManager.kt（showWindow 里在原刷色之后，对 Classic 窗口的内容区跑 InteriorStyle.applyToTree）
- app/src/main/java/rocks/gorjan/gokixp/FullBackup.kt（FOLDER_REFERENCE_KEYS 加 style_interior_image → imported_icons，注释同步）
- app/src/main/java/rocks/gorjan/gokixp/apps/explorer/MyComputerApp.kt（setupApp 里 Classic 下把文件区的白纸接 applyTo）
- app/src/main/java/rocks/gorjan/gokixp/apps/notepad/NotepadApp.kt（setupApp 里 Classic 下把编辑器、白容器、图片条接 applyTo）

底子核对（按上次构建的教训）：MyComputerApp.kt、NotepadApp.kt 不在上一批已推送清单里，动手前已和 fork 当前检出（wl-check）逐字对过，内容相同，本机这份就是最新版，才直接改的。这一批没有动任何布局 XML。

### 自查结果

本机没有构建（按约定，构建走 GitHub Actions）。静态自查：

- 改过和新建的 7 个 Kotlin 文件做了括号配平检查（先剥注释、字符串、字符字面量再数）：StylePrefs、InteriorStyle、WinPalette、FloatingWindowManager、MyComputerApp 五个文件三类括号全部配平。FullBackup 和 NotepadApp 表面上差一位，核过是检查脚本被老代码里的字符串内容骗了（FullBackup 里有 "content://" 这类带 // 的字符串、NotepadApp 里有检查脚本处理不了的老写法），把这次新加的代码块单独拿掉再数，差值和没加之前一模一样，新加的块自身配平，所以不是这次改动弄坏的。
- 键名一致性：style_interior_color、style_interior_image 在 StylePrefs 的常量、Values 字段、refresh 解析、FullBackup 的登记、InteriorStyle 和 WinPalette 的引用，逐个对过，没有拼写出入。
- 没有改 PREFS_NAME，没有改原有备份 JSON 的结构，没有新增第三方依赖（纹理平铺只用 BitmapDrawable 自带的 TileMode）。这一批没有改任何 XML 文件，所以没有 XML 解析检查。

---

## 第 7 步：自定义程序接口（粗接口 + 数据声明）

### 用户定的口径（覆盖 MOD-PLAN 设计 B 的旧描述）

接口分两层。粗接口是主的：一个程序就是一段代码，实现一个很小的约定（报编号、名字、图标，交出窗口内容或者自己决定怎么打开），登记进一张总表就能在桌面和开始菜单出现、点开运行；窗口大小、内容怎么画全由程序自己决定，接口不约束、不要求声明式写法。细接口是粗接口之上的方便层：不用写代码的简单程序，用设置里的一份数据声明（custom_programs 键）生成，先做三种类型（text、stats、dialogue）。这套接口目前只有 AI 作者一方用来加程序，所以格式按机器写着顺手来设计，键名短、注释不多、不考虑人类手写的方便程度；但格式校验要做全（见下面校验一节）。轻量：没搞新框架、没加新依赖，全部顺着应用现有的 system.* 登记路子扩。

规范单独写了一份薄文档：~/workspace/nso-mtz/windows-launcher-mod/PROGRAMS-SPEC.md（粗接口的约定签名、登记表位置、细接口的 JSON 格式和每种类型的 params 字段表、校验规则全表、包名和图标约定、内置程序以后的迁法）。

### 粗接口（新增文件 apps/custom/Program.kt）

- interface Program：val pkg（身份，声明程序是 "custom.<id>"）、val name、fun icon(context): Drawable?、fun launch(activity)。就这四样。
- abstract class WindowProgram：常见情形的方便基类——交出一个内容视图（buildView），窗口外壳（边框、标题栏、任务栏按钮、聚焦、移动）走现成的，launch 已实现成走 MainActivity.openProgramWindow；可覆盖 title（默认等于 name）、widthDp/heightDp（默认 440×340）、onWindowClosed。
- object ProgramRegistry：总登记表（LinkedHashMap 按登记顺序）。register / find / all / clearDeclared（只清 custom. 开头的，声明程序每次启动按设置重建；代码写的程序要在 initializeCustomPrograms 之后登记，规范里写明了）。
- object PoolIcons：读 "game:<文件名>" 图标，指向 assets/custom_program_icons/ 那个池子（和 custom_icons 的 asset: 是同一个池子、两种前缀，照 MOD-PLAN 的既定分工）；isWellFormed 做格式校验（必须 game: 开头、文件名非空、不许带 /、\ 和 ..）。

### 细接口（新增文件 apps/custom/DeclaredPrograms.kt）

新键 custom_programs：普通字符串值，存 JSON 数组，就是 PrefsBackup 里的一个普通键，普通导入导出和完整导出自动带走，FullBackup 没动（这一批按要求没碰 FullBackup.kt）。每条 {id, name, icon, type, params}，包名 = "custom." + id。

解析在 DeclaredPrograms.parse：一条一条校验，不合格只跳过这条并 Log.w（tag DeclaredPrograms），不连累其他条目；整个值不是合法 JSON 数组时一条都不登记、只记一条日志。校验规则（全表在 PROGRAMS-SPEC.md 第四节）：id 必填、只许小写字母数字下划线、包名不能和 systemAppActions 已有键及先前已接受条目重名；name 必填非空；type 必须是三种之一；icon/portrait 存在时必须是合法的 game: 引用（格式错整条跳过；格式对但图读不到不算错，列表用兜底图 programs_98）；params 存在时必须是对象，各类型字段按类型校验（text 的 text 必填；stats 的四个数值存在时必须是 JSON 数字，超范围按边界收不跳过；dialogue 的 lines 必须是非空字符串数组、visible 存在时必须是布尔）。

三种声明程序：

- TextProgram（text）：WindowProgram，440×360，内容是 ScrollView 包一个 TextView（正文 params.text，标题 params.title 缺省用 name，字体走 FontHelper 的用户字体）。
- StatsProgram（stats）：WindowProgram，400×520，内容是 StatsView（见下）。
- DialogueProgram（dialogue）：直接实现 Program（不是窗口），launch 是把它的对话框在桌面上显示出来。

设置键缺失时用一条内置示例声明（DeclaredPrograms.DEFAULT_JSON）：一个 dialogue 程序，台词是三句占位性质的中性句子（"这里是示例台词的第一句。"这类），不是给糖糖编的正式台词；规范里写明了正式台词以后由用户在声明里给定。

### stats 的搬运（新增文件 apps/custom/StatsView.kt）

把独立版假任务管理器（~/workspace/nso-mtz/fake-task-manager/ 的 TaskManagerView.java）的内容用 Kotlin 重写搬进来：粉丝大号裸数字、压力/好感/阴暗三行（数字 + /100 + 30 格走势图、过 80 变红）、点一行在底部说明框出她对那项数值的评语——评语四条、标签、配色、漂移规则（粉丝只涨、压力偏涨、好感中间晃并向中间拉、阴暗慢涨、每秒一步、历史播种方式）全部照原文件搬，没有自己编。两处按环境改了：独立版自己画的窗口边框、标题栏、关闭按钮不搬（启动器的真窗口外壳提供）；字体不再从自己的 assets 读 zpix，改走 FontHelper（用户在样式里设的字体），没设就用等宽字体兜底（和独立版读不到字体时的兜底一致）。数值只在视图挂在窗口上时漂移（onAttachedToWindow 开、onDetachedFromWindow 停），关窗即停，没有后台运行。初始值从声明 params 来，缺省用独立版的起始值（粉丝 3842、压力 42、好感 55、阴暗 18）。四个状态图标从独立版的 assets 拷进了本工程的 assets/custom_program_stats/（icon_status_follower/stress/love/yami.png）。

### dialogue 的实现（新增文件 apps/custom/DesktopDialogueView.kt）

对话框视图本体：竖排布局，上方一条粉色标题条（头像 34dp + 紫色名牌），下面是正文，右下角有 ▼ 提示还有下一句；点整框换下一句，到最后一句停住、▼ 消失。外框在代码里按游戏窗口的层叠画（薄荷绿带 + 紫描边 + 粉白底），不用图片。字体走 FontHelper。

挂载：MainActivity.attachDesktopDialogues()（onCreate 里 setupDesktopPages 之后调用）把每个 visible 的 dialogue 程序的对话框作为 desktopContainer（desktop_icons_container）的直接子视图加上，右下角锚定，底边距 118dp 让开任务栏，多个对话框向上叠（每个 +168dp），elevation 5dp 压在桌面图标之上（图标是后加载的，不给 elevation 会被盖住）。因为它在桌面图标容器里、窗口容器是排在它后面的兄弟容器，真窗口天然盖住它——它只存在于桌面层，不进窗口系统、没有任务栏按钮，这正是当初否掉悬浮窗之后要的正位做法。visible=false 的程序不挂，但仍在列表里，点开（DialogueProgram.launch → MainActivity.showDesktopDialogue）会把对话框建出来显示。导入新设置后应用会重启界面，onCreate 重跑，对话框按新声明重挂。

### MainActivity 的接法（只改了 MainActivity.kt 一个已推送文件）

- initializeCustomPrograms()：紧挨 initializeSystemApps() 调用（onCreate 里）和定义。流程：ProgramRegistry.clearDeclared() → 读 custom_programs（缺失用示例声明）→ DeclaredPrograms.parse（拿 systemAppActions.keys 做重名基准）→ 每个程序 register 进登记表、并往同一张 systemAppActions 动作表登记一条 { program.launch(this) }。
- getCustomProgramsList()：登记表 → AppInfo 清单（图标用程序自己的 icon()，拿不到用 programs_98 兜底，再拿不到才跳过这条），和 getSystemAppsList 并行。
- findInternalApp(pkg)：先查 system 清单、再查 custom 清单的小助手；launchSystemApp 的 AppInfo 查找、getSystemAppIconDrawable、快捷启动栏的 resolveLaunchAppInfo、开始菜单固定名单的解析，四处原来只查 system 清单的地方都改成查它。
- loadAppsInBackground：system 清单之后把 custom 清单也并进开始菜单的程序列表。
- loadAppIcon：加 custom. 分支（在 system 的 when 之前），图标从登记表取（ProgramRegistry.find(pkg).icon()），上层 getAppIcon 照常给它做方形化。
- openProgramWindow(program)：WindowProgram 的统一开窗点，照 createAndShowClockDialog 的现成套路（createThemedWindowsDialog、windowIdentifier=pkg、setTitle、setContentView、setWindowSize、setOnCloseListener、setContextMenuView、floatingWindowManager.showWindow）；任务栏图标用 WindowsDialog 的默认（executable），没单独设。
- isSystemApp()（companion）扩义：现在认 system. 和 custom. 两个前缀，含义是"启动器内部程序"（都不是真实安装的包），注释已同步改。靠这一条扩义，满应用的启动分发（桌面图标点击、文件夹内点击、开始菜单列表 AppsAdapter、桌面右键菜单、Win7 固定程序、任务栏窗口按钮的固定菜单）自动把 custom. 当内部程序走 launchSystemApp；**pruneUninstalledIcons 的跳过也自动带上 custom. 前缀——计划里点名的大坑就是这样堵的**（它的过滤条件本来就是 !isSystemApp(...)）；removeDesktopIconsForPackage 对 custom. 也自动早退（包广播永远不关内部程序的事）。另外两处写死 startsWith("system.") 的解析（快捷启动、固定名单）改成了 isSystemApp + findInternalApp。
- attachDesktopDialogues / showDesktopDialogue / desktopDialogueViews 字段：见上面 dialogue 一节。

### 新增和改动文件清单

新增：

- app/src/main/java/rocks/gorjan/gokixp/apps/custom/Program.kt（Program、WindowProgram、ProgramRegistry、PoolIcons）
- app/src/main/java/rocks/gorjan/gokixp/apps/custom/DeclaredPrograms.kt（解析校验 + TextProgram、StatsProgram、DialogueProgram）
- app/src/main/java/rocks/gorjan/gokixp/apps/custom/StatsView.kt（假任务管理器内容视图）
- app/src/main/java/rocks/gorjan/gokixp/apps/custom/DesktopDialogueView.kt（桌面对话框视图）
- app/src/main/assets/custom_program_stats/（四个状态图标，从独立版假任务管理器拷入）
- ~/workspace/nso-mtz/windows-launcher-mod/PROGRAMS-SPEC.md（规范文档，不在源码树里）

修改：

- app/src/main/java/rocks/gorjan/gokixp/MainActivity.kt（imports；companion 加 CUSTOM_APP_PREFIX、isSystemApp 扩义；onCreate 加 initializeCustomPrograms 调用和 attachDesktopDialogues 调用；新增 initializeCustomPrograms、getCustomProgramsList、findInternalApp、openProgramWindow、attachDesktopDialogues、showDesktopDialogue、desktopDialogueViews；launchSystemApp、getSystemAppIconDrawable、loadAppsInBackground、loadAppIcon、resolveLaunchAppInfo、固定名单解析五处改查内部程序全集）

按要求没碰的文件：winui/StylePrefs.kt、winui/InteriorStyle.kt、winui/WinPalette.kt、FloatingWindowManager.kt、FullBackup.kt、apps/explorer/MyComputerApp.kt、apps/notepad/NotepadApp.kt——这一批一个字都没动。MainActivity.kt 是已推送文件，动手前和 wl-check 检出对过：差异只有上次那处 transparency 修复（本机这份更新），所以直接在本机这份上改。其他要读的文件（AppsAdapter、DesktopIconView、WindowsDialog、ContextMenuItem）只读没改，其中 AppsAdapter 和本机源码逐字对过一致。

### 没做的部分

- 内置程序迁移：一个都没迁，13 个 system.* 程序还是老清单老动作。登记表和迁法都留好了（PROGRAMS-SPEC.md 第五节），下一步的事。
- 代码写的自定义程序：这一批没有任何一个走粗接口的代码程序实例（三种声明程序里 text/stats 是 WindowProgram 的子类、dialogue 是 Program 的实现，算是接口的第一批使用者，但它们都是声明生成的）；以后新写代码程序时照规范登记即可。
- dialogue 的长按编辑台词、imported: 图标引用：MOD-PLAN 里留给 v2 的，这一批没做。
- stats 的窗口标题就是程序名，没有独立版那个自绘标题栏（外壳标题栏代替）。

### 自查结果

本机没有构建（按约定，构建走 GitHub Actions）。静态自查：

- 新建的 4 个 Kotlin 文件和改过的 MainActivity.kt，用和前面几步同一个检查脚本（先剥注释、字符串、字符字面量再数）做括号配平：五份文件大括号、圆括号、方括号差值全部为 0。
- 引用一致性：initializeCustomPrograms、getCustomProgramsList、findInternalApp、openProgramWindow、showDesktopDialogue、attachDesktopDialogues、desktopDialogueViews 在 MainActivity 里的定义和调用处逐个 grep 对过（定义 1 处、调用齐全）；Program.kt 里 WindowProgram.launch 调的 openProgramWindow 在 MainActivity 里有定义；DeclaredPrograms 的 KEY（custom_programs）、PREFIX（custom.）和 MainActivity companion 的 CUSTOM_APP_PREFIX 值一致；PoolIcons 的 DIR（custom_program_icons）和 MainActivity 第 2 步的 ICON_POOL_DIR 是同一个字符串。
- 内置示例声明 DEFAULT_JSON 单独拿出来用 JSON 解析器验过，是合法 JSON，结构和解析器的要求对得上（id 合规、type 是 dialogue、lines 三条字符串）。
- StatsView 对照原 Java 文件逐项核过：四条评语原文一字未改（只做了 Java 字符串拼接转 Kotlin 拼接），漂移概率数字（0.35 / 0.45 / 0.60 / 0.30 / 0.60 / 0.22 / 0.27、好感 70/30 拉回、历史长度 30、播种 ±3）全部一致；配色常量逐个对过。
- 没有改 PREFS_NAME，没有改备份结构，没有新增第三方依赖（JSON 用 org.json，图用系统 Drawable/BitmapFactory）。


---

## 第 8 步：常驻窗口系统（照原版）

### 总览

把任务管理器、JINE、webcam 三个窗口做成一个系统：中间一份共用状态（她的数值），三个窗口都围着它转，做法照原版游戏——原版里 StatusManager 管数值、WebCamManager 按数值选动画、JineManager 管聊天、她发表情时摄像头里的她会低头看手机，这一套关系原样搬过来。三个程序都是走粗接口的代码程序（第 7 步的接口第一次有代码程序实例），登记在 apps/custom/ResidentPrograms.kt，包名分别是 custom.taskmgr、custom.jine、custom.webcam。数值、动画切换规则、JINE 的机制和消息内容全部用游戏自己的：数值规则和台词来自前面几步搬过的假任务管理器和这次提取的 LineMaster 数据表，动画规则逐行对照调查时反编译出的 WebCamManager 源码移植，没有自己编台词、没有改写原文。

### 共用状态 AmeState（新增文件 apps/custom/AmeState.kt）

一个 object，就是一份状态加一套最简的通知：

- 内容：粉丝数、压力、好感、阴暗、在不在直播。存在同一个设置仓库里，新键前缀 ame_：ame_followers、ame_stress、ame_love、ame_yami、ame_streaming，外加一个 ame_seeded（播种标记，见任务管理器一节）。跟随普通导入导出和完整导出，关掉重开还在。第一次运行的初始值就是独立版假任务管理器的起始值（粉丝 3842、压力 42、好感 55、阴暗 18）。
- 通知：谁改了状态就调 notifyChanged(带一个 what 标签：WHAT_STATS 数值变了、WHAT_STREAMING 直播标记变了、WHAT_PHONE 她正在看手机——最后一个不是数值，是喊一声的瞬间事件)。监听者用 addListener 登记，自己决定要不要反应。就这些，没有事件对象、没有队列、没有优先级。
- 漂移也在它这里：tick() 是原来 StatsView 里那套每秒漂移规则（概率数字一个没改），改的就是共用状态本身。有一个收敛：tick 只在压力/好感/阴暗真的变了时才发 WHAT_STATS 通知，粉丝自己慢慢涨不逐秒喊，免得其他窗口被无意义的通知淹没（任务管理器自己的重画不靠通知，它 tick 完直接画）。
- 这套共用状态已经写进 PROGRAMS-SPEC.md 第六节，作为接口的一部分：以后新程序要用她的数值，一律读 AmeState，不要自己再存一份。

### webcam（新增文件 apps/custom/WebcamProgram.kt）

窗口 400×300dp（内容比例和游戏摄像头画面一致，348:227），里面是房间背景图 + 她的逐帧动画，两张图都铺满。

规则全部照反编译的 WebCamManager 移植，一条没改：

- 分档：先看阴暗和好感是否都 ≥80（是则 g 档）；否则好感 ≥ 阴暗时，好感 ≥80 用 f 档、≥60 用 e 档；阴暗更高时，阴暗 ≥80 用 c 档、≥60 用 b 档；都不到 60 时用原版那个 9 个动画的大池子（指尖陀螺、戴耳机、基础待机、做指甲、自拍、睡觉、练声、a 档普通脸、a 档开心脸，随机挑一个）。任何一档里压力 ≥60，就把这一档的"普通脸+开心脸"换成"不耐烦脸+不安脸"。原版的恐怖期间专用档（用的就是 c 档压力对）没有搬，桌面上没有恐怖事件这个状态。
- 活动动画：看手机（talk）、看电影（movie）、打游戏（game）、出门（out）四个入口在原版里是游戏事件喊的，桌面上没有事件，替代做法是定时轮换：待机约 35～70 秒后随机抽一次（看手机 25%、看电影 20%、打游戏 20%、出门 10%、不抽中就继续待机），抽中的活动播约 22 秒再回到待机档。四个入口内部仍走同一套分档级联（movie 在门槛以下用无后缀的基础版，和原版一致）。活动动画本身多为不循环的短片，播完停在最后一帧直到活动结束（她保持看着手机/穿好出门的样子），这一点和原版播放器停住的行为接近，但不完全一样，记在这里。
- 摸头：点她一下就是原版的 Nade——切到当前档的开心脸（happy() 的级联照搬，压力不参与，和原版一致），约 2.4 秒后回到原来的动画。出门期间和心形眼期间点不动，也和原版一致（原版还有"摇一摇"的心形眼动作，触发方式是摇手机，桌面上没有对应入口，没搬；h_heart 的帧图提取了，在素材里）。
- 背景按粉丝数换：超过 10 万换银盾版、超过 100 万换金盾版。原版还有"第 14 天/第 27 天之后"的日数条件，桌面上没有天数，只用了粉丝数这一条，记在这里。原版的屏保盖图和第 11 天前的无椅子图没有搬。
- 状态联动：AmeState 的 WHAT_STATS 通知到了之后，如果她所在的档位变了，立刻按新档位重新随机待机动画（任务管理器里数字一变，表情这边就跟着换档）；WHAT_PHONE 到了就播一遍当前档的看手机动画（见 JINE 一节的联动说明）。

素材来源（这次新提取）：

- 动画帧图：游戏 StreamingAssets 里 103 个 stream_ame_* 动画 bundle 全部解开，逐包解析动画片段的关键帧（开始时间 + 对应帧图），导出成 PNG。结果 102 个动画可用，共约 7.6MB，放在 assets/webcam_ame/ 下，每个动画一个同名文件夹，另有一份 index.json 记每个动画的循环标记、总时长和关键帧表。解析方法：片段数据是 Unity 的流式曲线格式，包里的 pptrCurveMapping 给出每一帧用的图，数据流里每 7 个浮点数是一帧的记录（第 5 个是图序号、第 6 个是这一段的结束时间），在 stream_ame_idle_happy_g 上先验证过（28 帧、眨眼节奏的时间分布对得上）才批量跑的。
- 没解析出关键帧的 16 个动画（positive_*、negative_* 各 7 个，drag_e、drag_f）：它们用的是另一种片段存法，这次按图名排序、时长均分做了兜底导出。这 16 个本来就不在 WebCamManager 的桌面逻辑里被引用（调查报告里也是"查不到引用"那批），兜底只影响以后谁要用它们时的节奏精度。stream_ame_sex 一个帧图都没有（图不在自己的包里），没有导出，桌面逻辑也不用它。
- 背景图：bg_stream.png（696×454）和银/金盾版（348×227）从之前提取好的游戏素材里复制进 assets/webcam_ame/ 根下。

### 任务管理器接共用状态（改 apps/custom/StatsView.kt）

- 数值不再是视图自己的字段：构造时先 AmeState.init，再用构造参数 seedIfNeeded 播种——只有第一次运行时（ame_seeded 没置位）声明参数才成为共用状态的初始值，之后数值只有共用状态这一份来源，谁打开面板看到的都是同一组数。声明 stats 的参数含义因此变了（从"初始值"变成"首次播种值"），PROGRAMS-SPEC.md 的 stats 一节已同步改。
- 每秒的 tick 改成调 AmeState.tick()（规则搬进了 AmeState），走势图的历史仍由视图自己记（从共用状态的当前值播种、每秒把新值推进去）。视图挂着的时候登记 AmeState 监听，别人改了数值它立刻重画。
- 常驻版任务管理器是 ResidentPrograms.kt 里的 TaskManagerProgram，和声明版共用同一个 StatsView，所以两边打开的是同一组数——这正是"数值只有一份"要的效果。

### JINE（新增文件 apps/custom/JineEngine.kt、apps/custom/JineView.kt）

数据来源：游戏的 LineMaster 数据表（resources.assets 里的 ScriptableObject，名字就叫 Line）这次完整提取出来了：1507 行，字段顺序按反编译出的 LineMaster.Param 类逐个对齐解析（Id、ParentId、Speaker、十种语言正文、ImageId、ArgumentType），字节正好消费完，没有错位。做成应用内数据文件 assets/jine/linemaster_cn.json：

- flow：1415 条消息，按数据表原顺序，只留简体中文正文和说话人（ame 她的、pi 玩家的）。去掉的：35 条 separator 行（章节分隔，中文正文本来就是 N/A）、55 条 Jine_Reply 行（单独做回复池，见下）、2 条 ArgumentType 为 UserMessage 的 ame 行（Event_Test_JINE002、Event_Pinojien_Tweet001——这两条是她对玩家自由输入的回应，正文里有 {0} 占位要填玩家打的字，桌面上没有自由输入这个环节，跳过；同组的其他消息不受影响）。
- replies：Jine_Reply_* 八组罐头回复（ok、saikouka、pien、doudemoii、gomen、sibou、love、sorena，每组 6～7 条），是她回复玩家表情包时的话，原版就是从这组里随机挑。
- 表情图：玩家的 8 种表情（原版 StampType 枚举的前 8 个：OK、Saikouka、Pien、Waritodoudemoii、Gomen、Bujisibou、Love、Sorena），从游戏的 StampTypeToData 数据里按简体中文图导出，放在 assets/jine/stamps/，文件名就是回复池的键。聊天区背景用了游戏自己的 JINEBG 图，头像用图标池里的 icon_jine_ame.png。

机制照原版 JineManager 复刻的部分：

- 她发消息前有打字延迟：正文字数 × 200 毫秒（中文系数，和原版一致），延迟期间点消息区可以跳过（原版的 DelaySkippable 就是可跳过的）。消息是先等延迟、再整条出现，和原版一样。
- 已读：玩家选的回复发出后，按那条消息自带的延迟出现"已读"字样。延迟默认 1000 毫秒，原版转换器里写死的两个例外照搬：Ending_Futaride_JINE005_Option004～006 是 3000 毫秒，007～009 是 300000 毫秒（五分钟，故意让人等的那组）。应用重启时，已过延迟的未读会直接补成已读。
- 选项：数据表里连续的、同一个基础编号的 pi 行就是一组选项（比如 Day0_JINE008_Option001/002），轮到它们时停住，把选项做成按钮等玩家点；点中哪条，哪条就作为玩家的消息发出去，然后继续往下走。和原版一样，选哪条不改变后面的消息序列（原版剧情分支不在数据表里）。
- 表情包：点底栏"表情包"按钮打开表情条，点一个就发出去。她随即从对应回复池里随机挑一条回复（带打字延迟）。
- 联动照原版：原版里她发 JINE 表情时，JineManager 会喊 Event_WebCamSumaho 让摄像头里的她低头看手机。桌面版的对应关系是：玩家发表情这个交换一开始，引擎就通过 AmeState 喊一声 WHAT_PHONE，webcam 那边立刻切到当前档的看手机动画约 3 秒，然后她的文字回复到达。触发点和原版不完全同位（原版是她的表情触发、桌面版数据表里没有她的表情消息），用整个交换对应，记在这里。
- 进度和记录：走到第几条存 ame_jine_next，聊天记录存 ame_jine_history（最多留最近 300 条），重启接着走；选项停住的状态重启后会重新把选项摆出来。

唯一的一处替代做法（原版没有、桌面上必须有）：原版靠剧情节点推进消息，桌面上没有剧情。替代规则写死在引擎里：启动约 6 秒后开始，每 30～60 秒随机间隔推进一小段（一段最多连发 5 条她的消息，碰到选项就停）；她的数值发生变化时（WHAT_STATS），下一段会被催近到约 20 秒后。表走完（1415 条）就停，不循环。推进只在启动器进程活着时跑（引擎是进程内的 Handler 循环），JINE 窗口关不关不影响消息攒在记录里。

### 常驻的接法（改 apps/custom/Program.kt、MainActivity.kt）

- 接口加了两个小东西（已写进 PROGRAMS-SPEC.md 第一节）：WindowProgram.resident（常驻标记）和 residentPositionDp()（首次位置）。声明程序不受影响（默认不是常驻）。
- MainActivity.initializeResidentPrograms() 在 initializeCustomPrograms() 之后跑：先 AmeState.init 和 JineEngine.init，再把三个常驻程序登记进登记表和动作表。注意一个边角：如果用户的 custom_programs 里也写了 id 为 webcam/jine/taskmgr 的声明程序，常驻程序后登记、同包名覆盖，桌面上以常驻版为准。
- 自动打开：onCreate 里桌面容器就绪后 post 一次 openResidentPrograms()。位置做法：打开前先看 window_states 里有没有这三个窗口的记录，没有就按各自的 residentPositionDp 现算一份写进去（webcam 右上、JINE 靠左上、任务管理器居中偏下，尺寸就是各自声明的窗口尺寸），之后窗口自己的恢复逻辑会把它们放到位；用户拖动过之后存的是用户的位置，首次位置不再干预。关掉的常驻窗口不会自己重开，下次启动才会再打开——常驻指的是随启动器出现，不是关不掉。

### 改动文件

新增：

- app/src/main/java/rocks/gorjan/gokixp/apps/custom/AmeState.kt（共用状态：值、持久化、漂移、通知）
- app/src/main/java/rocks/gorjan/gokixp/apps/custom/WebcamProgram.kt（WebcamProgram + WebcamView + WebcamAnims 素材读取）
- app/src/main/java/rocks/gorjan/gokixp/apps/custom/JineEngine.kt（JineData 数据读取 + JineEngine 推进引擎）
- app/src/main/java/rocks/gorjan/gokixp/apps/custom/JineView.kt（JineProgram + 聊天界面）
- app/src/main/java/rocks/gorjan/gokixp/apps/custom/ResidentPrograms.kt（TaskManagerProgram + 三个常驻程序的登记表）
- app/src/main/assets/webcam_ame/（102 个动画的文件夹和帧图、index.json、三张背景图，约 9.4MB）
- app/src/main/assets/jine/（linemaster_cn.json、stamps/ 八张表情图、jinebg.png，约 212KB）
- 提取脚本留档在 ~/workspace/nso-mtz/game-assets/dig/extract8/（extract_anims.py 和中间产物，不在源码树里）

修改：

- app/src/main/java/rocks/gorjan/gokixp/apps/custom/Program.kt（WindowProgram 加 resident 和 residentPositionDp）
- app/src/main/java/rocks/gorjan/gokixp/apps/custom/StatsView.kt（数值改读 AmeState，tick 改调 AmeState.tick()，构造参数改成播种）
- app/src/main/java/rocks/gorjan/gokixp/MainActivity.kt（imports 加三个；onCreate 在 initializeCustomPrograms 后加 initializeResidentPrograms 调用、在 attachDesktopDialogues 后加常驻窗口的自动打开；新增 initializeResidentPrograms、openResidentPrograms 两个函数）
- ~/workspace/nso-mtz/windows-launcher-mod/PROGRAMS-SPEC.md（第一节补常驻标记；stats 参数含义改注；新增第六节 AmeState、第七节常驻程序）

这一批改的已有文件（MainActivity.kt、Program.kt、StatsView.kt）都是第 7 步已推送清单里的文件，本机这份就是最新版，直接改的；没有碰第 7 步点名的那七个禁碰文件，也没有动 DeclaredPrograms.kt 和 FullBackup.kt。

### 没做到的部分（老实列出）

- 带图消息的图没有显示：flow 里 4 条消息带 ImageId（juuen、ink、hana、tweet_selfie_cho_happy_end），这些图在游戏里走 ResourceLocalMaster 按文件名索引，落在粉丝画作的 picturetextures 包里，这次没有逐包去翻，4 条消息只显示文字（文字本身是完整的）。
- webcam 的屏保盖图、无椅子背景、摇一摇心形眼、恐怖档没有搬（原因分别写在 webcam 一节）。
- 活动动画（看手机/看电影/打游戏/出门）播完停在最后一帧而不是像原版播放器那样由 Animator 状态机接管，细节差异记在 webcam 一节。
- JINE 的自由输入（原版少数场合能自己打字）没有做：数据表里只有 2 条消息依赖它，已跳过（见 JINE 一节）。日期分隔线也没有（原版按游戏天数加，桌面上没有天数）。
- AmeState 的 streaming（在不在直播）目前只有存和通知，没有任何程序在用它——它是共用状态的一部分先立着，等以后有直播相关的程序再接。
- 16 个动画的关键帧是兜底均分的（positive/negative/drag_e/drag_f），stream_ame_sex 没有帧图；都不在桌面 webcam 的引用范围内。

### 自查结果

本机没有构建（按约定，构建走 GitHub Actions）。静态自查：

- 括号配平：新建的 5 个 Kotlin 文件和改过的 Program.kt、StatsView.kt 用老检查脚本（先剥注释、字符串、字符字面量再数）逐个查过，三类括号差值全部为 0。MainActivity.kt 整文件差值是 13/26/0，和 wl-check 里没有这批改动的版本量出来一模一样（老代码把检查脚本骗出的假差，和前几步记录的现象一致）；这次新加的两个函数单独拿出来量，差值是 0/0/0。
- 引用一致性：initializeResidentPrograms、openResidentPrograms 在 MainActivity 里定义各 1 处、调用各 1 处；AmeState 的 init/tick/pokePhone/seedIfNeeded 和 WHAT_STATS/WHAT_PHONE 在 AmeState、StatsView、WebcamProgram、JineEngine、MainActivity 里的定义与调用逐个 grep 对过；JineEngine 的 init/sendStamp/chooseOption/skipTyping/addUiListener/removeUiListener 在 JineView 和 MainActivity 里的调用都对得上定义；ResidentPrograms.all() 的三个程序类名和各自文件里的类定义对得上。
- 键名一致性：ame_followers、ame_stress、ame_love、ame_yami、ame_streaming、ame_seeded 只在 AmeState 里定义和使用（PREFS_NAME 在 AmeState 和 JineEngine 里各写了一份字面量，和 MainActivity.PREFS_NAME 的值 "taskbar_widget_prefs" 逐字对过）；ame_jine_next、ame_jine_history 只在 JineEngine 里。
- 素材完整性：index.json 里 102 个动画引用的每一张帧图都实际存在于对应文件夹（脚本逐个验过，缺失 0）；WebcamView 里写到的全部动画名（60 个字符串，含两个前缀判断用的）都能在 index.json 里找到对应的完整动画；linemaster_cn.json 能被 JSON 解析器读出（flow 1415 条、replies 8 组），8 个回复池的键和 assets/jine/stamps/ 里的 8 张表情图一一对得上；三张背景图都在。
- 数据解析的字节核对：LineMaster 全表解析后消费的字节数和原始数据长度完全相等（1154896 字节），StampTypeToData 同样对齐（2036 字节）；动画关键帧解析在 stream_ame_idle（眨眼节奏：第一帧停 2.5 秒、眨眼帧 0.08 秒）和 idle_happy_g（28 帧）上抽查过，时间和图都对。
- 没有改 PREFS_NAME，没有改原有备份 JSON 的结构，没有新增第三方依赖（JSON 用 org.json 和已有的 Gson，图用 BitmapFactory，动画计时用系统 Handler）。

### 打包方式修正（第 8 步收尾）

webcam 的帧图原本以散文件的形式放在 assets/webcam_ame/ 下：102 个动画各一个文件夹、加上 index.json 和三张背景图，一共 783 个文件。这个数量没法通过 GitHub 网页逐个上传，所以改成单个 zip 随包：assets/webcam_ame.zip（约 7.6MB），zip 内部就是原来文件夹的相对路径——index.json 和三张背景图在根下，每个动画一个文件夹，帧图在各自文件夹里。源码树里的散文件夹已删，素材只剩这一份。

读取方式跟着改，只动了 WebcamProgram.kt 里的 WebcamAnims，对外接口（anim/frames/loadAssetBitmap 的签名和行为）和 WebcamView 一律没动：

- 新增一个 readEntry 私有函数，用系统自带的 ZipInputStream 顺序扫 assets/webcam_ame.zip，按条目名取出原始字节（没加新依赖）。
- index.json：第一次用时从 zip 根下读出、照旧解析，结果照旧只解析一次。
- 帧图：打开某个动画时才把 zip 扫一遍，只解码这一个动画引用的帧，解码结果照旧按动画名进原来的缓存（最多留最近 6 个动画）；不用的动画不解码，启动时更不会把 783 张全读进内存。任一帧缺失或解码失败，行为和以前一样返回 null。
- 背景图：WebcamView 仍然按 "webcam_ame/<文件名>" 这个老路径调用 loadAssetBitmap，该函数认出这个前缀后改去 zip 根下取同名条目；其他路径仍走原来的 assets 直读。

自查：改过的 WebcamProgram.kt 括号配平三类差值全为 0；anim/frames/loadAssetBitmap 三个函数的定义和 WebcamView 里的调用逐个对得上，旧的 DIR 常量引用清零；zip 条目核对过——885 个条目，index.json 和三张背景图都在根下，index 里 102 个动画齐全。本机没有构建，仍走 GitHub Actions 验证。

---

## 第 9 步：试用修正

第 8 步装机试用后用户报回来的八条意见，逐条改。硬约束照旧：没有改 PREFS_NAME 和备份结构，新键只加了一个（ame_jine_last_day），包名不变，没有新依赖，本机没有构建、走 GitHub Actions 验证。

### 1. 三个常驻窗口调小

改的都是各程序自己的默认尺寸（WindowProgram 的 widthDp/heightDp），首次出现位置跟着新尺寸算，不会出屏幕：

- webcam：400×300 → **320×240dp**。画面素材本身是 348:227（约 1.53），320 宽的窗口扣掉窗框后内容区约 312×203（约 1.54），比例基本贴合，不会明显拉变形。位置仍是右上角（公式里用的是新宽度，自动跟随）。
- JINE：380×560 → **320×420dp**。位置仍是左边 (12, 96)，但加了下限保护：屏幕高度不够时 y 改成"屏高 − 420 − 56"，最少 8dp，保证整窗在屏幕内。界面里气泡最大宽度 250dp、右侧 48dp 留白在 320 宽下仍放得下。
- 任务管理器：400×520 → **320×380dp**。位置仍是居中偏下（公式用新宽高，自动跟随）。声明版的 stats 程序（DeclaredPrograms 里的 StatsProgram）窗口跟着一起从 400×520 改成 320×380。StatsView 内部的参考宽度本来就是按窗口宽算的（见第 6 条），新版式按 320 个单位排，正好对应新宽度。

要注意的一点：已经装过第 8 步的机器上，三个窗口的大小和位置已经存进 window_states（第 8 步首次启动时按旧尺寸播种的），恢复逻辑优先用存下来的状态，所以**老机器上窗口还是旧大小，要等窗口状态被清掉（或导入一份带新 window_states 的备份）才按新默认值出现**；新装的机器直接是新尺寸。窗口本身可以拖动改大小，不影响使用。

### 2. 常驻程序补上开始菜单入口

先说清原来为什么找不到：第 8 步把三个程序登记进了程序登记表（ProgramRegistry）和动作表（systemAppActions），所以它们能被自动打开、也能被桌面图标指向；开始菜单的程序列表确实也把登记表里的程序并进了"全部应用"那一长列（loadAppsInBackground 里的 getCustomProgramsList），但那一列是和手机上所有应用按字母混排的几百条，三个程序淹没在里面，等于没有入口。内置程序不是这么放的：MainActivity 里有三个配件分类名单（娱乐 ACCESSORIES_ENTERTAINMENT、游戏 ACCESSORIES_GAMES、自带程序 ACCESSORIES_OWN），setupAppsAdapterFromList 按这三份名单把内置程序从大列表里摘出来，accessoriesFolder() 把它们装进开始菜单程序列表里的"Accessories（附件）"文件夹——内置程序在菜单里有固定位置靠的是这套现成做法。

补法就是照这套做法加一份名单，没有另发明列表：

- 新增名单 ACCESSORIES_CUSTOM = ["custom.jine", "custom.taskmgr", "custom.webcam"]，并入 ACCESSORIES_PROGRAMS 集合（这个集合同时决定哪些程序不出现在"全部应用"大列里，和内置程序一个待遇）。
- accessoriesFolder() 在自带程序之后把这三个也装进 Accessories 文件夹（排在娱乐、游戏子文件夹和自带程序之后）。

桌面图标不用另接：开始菜单里长按程序本来就有"Send to Desktop"（文件夹里的程序走 showStartMenuFolderAppContextMenu，平列的走 showStartMenuAppContextMenu，两条路最后都进 createDesktopShortcut），图标读取和点击启动在第 7 步已经认 custom. 前缀，所以三个程序进了菜单列表之后，用户长按就能把图标摆到桌面上，和内置程序完全一样。

### 3. 删掉示例对话框声明

DeclaredPrograms 里的 DEFAULT_JSON（设置键缺失时顶替的那条示例声明，id 是 jine_dialogue，三句占位台词）整条删掉；MainActivity.initializeCustomPrograms 改成把设置原样交给 parse，键缺失或空白时 parse 本来就返回空列表——**没有声明就什么对话框都不显示**。用户自己写进设置里的声明完全不受影响（parse 的逻辑没动）。PROGRAMS-SPEC.md 里提到这条示例的两处说法同步改掉。

### 4. 快捷启动从开始菜单挪到任务栏

先说清任务栏的结构（Classic 的 taskbar_98.xml）：最左边是 start_and_divider（开始按钮 76dp + 一条分隔图），最右边是托盘折叠按钮和系统托盘，中间的 taskbar_empty_space 是一条横向的 LinearLayout，从开始按钮右边一直铺到托盘左边；它本身可点（点空白处打开网页搜索），打开的窗口按钮由 WindowsDialog.registerWithTaskbar 在运行时一个个 append 进这条布局。98 任务栏上**没有搜索栏**可占位，所以快捷排直接插在这条布局的最前面（开始按钮右侧、窗口按钮之前）。

改动：

- taskbar_98.xml：在 taskbar_empty_space 里加一个空的子容器 taskbar_quick_launch（横向、高度撑满、默认 gone），代码往里填图标。窗口按钮仍由原来的逻辑 append 在它后面，顺序天然正确。
- MainActivity 新增 setupTaskbarQuickLaunch()：读同一个键 quick_launch_apps（格式、最多 6 个的上限 MAX_QUICK_LAUNCH_APPS 都没变），解析成图标逐个填进容器，28dp 大小、6dp 间隔（和第 3 步在菜单里用的尺寸一样）；排尾再加一张开始按钮同款的分隔图（start_button_separator_98，10dp 宽），就是真任务栏上快捷区和窗口按钮之间的那条凹槽。列表为空或一个都解析不出来时容器保持 gone，不占窗口按钮的位置。这个函数挂在 initializeTaskbarElements() 末尾——每次任务栏（重新）生成都会走一遍，切外观、重进都会重建，不会叠加（先 removeAllViews）。其他外观（XP/Vista/7/3.1）的任务栏布局里没有这个容器，函数找不到容器就直接返回，**只有 Classic 有快捷排，其余外观原样**。
- 撤掉第 3 步在开始菜单里的实现：start_menu_98.xml 底部条恢复成只有搜索框（search_box 重新默认可见，删掉 quick_launch_row、quick_launch_icons、quick_launch_search_button 三个视图）；MainActivity 删掉 setupQuickLaunchBar、expandClassicSearchBox、collapseClassicSearchBox 三个函数和它们在 setupStartMenu、showStartMenu、hideStartMenu 里的调用；"带着搜索打开菜单"那条路径原来在 Classic 下要先展开搜索框，现在搜索框本来就可见，改成和其他外观一样直接聚焦+弹键盘。
- launchQuickLaunchApp 保留（任务栏排在用它启动），只把结尾无条件 hideStartMenu() 改成菜单开着时才关——任务栏上点图标时菜单通常是关着的，原版 hideStartMenu 在菜单没开时会顺手清搜索框、收键盘，没必要。

一个限制说清楚：快捷排只在任务栏（重新）生成时重建；在设置里改了 quick_launch_apps 之后，切一次外观或重启启动器才刷新（第 3 步在菜单里的版本是每次开菜单刷新，这一点不如从前，但键本来就只能通过导入设置改，导入后通常会重启或切外观，可以接受）。

### 5. JINE 的发送节奏重做

撤掉第 8 步的顺序推进：deliverBurst（每 30–60 秒按表顺序推最多 5 条）、统计变化把下一批提前的监听、选完选项后 3 秒恢复推进，全部删除，相关的常量（BURST_MAX、FIRST_BURST_DELAY_MS、BURST_GAP_*、STATS_NUDGE_MS、OPTION_PAUSE_MS）和字段（burstCount、nextBurstAt）一并清掉。JineEngine 现在的节奏：

- **每天一条**：init()（进程里第一次初始化时）读新键 ame_jine_last_day，和今天的本机日期（java.time.LocalDate，minSdk 29 可用）比：不是今天，就先把今天写进键（先写键再发消息，保证同一天内怎么重启都不会发第二条），再从 flow 里筛出全部 speaker 是 ame 的行、随机挑一条，按原有的打字延迟（每字 200ms）进发送队列。筛法说明：flow 在提取时已经去掉了分隔行；选项组的成员在数据里全是玩家行（speaker 是 pi），所以"只挑 ame 行"天然排除了玩家的话和选项组成员，不用另外判断。
- **之后不再自动发**。玩家发表情包的回复完全照旧：进聊天记录、AmeState.pokePhone() 让 webcam 低头看手机、1.2 秒后从该表情的回复池随机抽一条按打字延迟发（sendStamp 没动）。
- **选项组**：随机到的那条消息如果在数据表里正好紧接着一组玩家行（同 base id 的连续 pi 行），消息显示完就把选项摆出来等玩家点（step() 在 flow 消息落地时检查下一行是不是 pi 行，是就置 optionsWaiting）；选完之后不恢复任何自动发送。随机到的消息后面没接着选项组，就只发这一条，不硬凑。重启后停在选项组上的恢复逻辑（init 里按 ame_jine_next 检查）保留。
- **保留不动的**：已读延迟（kidokuFor，含结局那两组 3 秒/5 分钟的特例）、聊天记录保存（ame_jine_history，上限 300 条）、ame_jine_next 的保存（含义变了：不再是"下一条要发的"，只是"上一条已发消息在表里的位置"，给找选项组和重启恢复用）。

一个边界：日期判断只在引擎初始化时做一次，启动器进程跨夜不关的话，当天那条要等下一次启动才发，不会在零点准时到——和原版"上线时发"的说法一致（原版也是打开游戏才触发）。

### 6. 任务管理器版式按游戏素材重排

先说找素材的结论：**游戏里没有现成的任务管理器窗口图**。翻遍已提取素材（exported/ 和 CATALOG.md）和调查报告，只找到三样相关的东西：任务管理器在游戏任务栏上的图标 icon_taskbar_taskmanager.png（24×24，只是个图标）、四个状态图标 icon_status_follower/stress/love/yami.png（游戏自己的像素小人图标，第 8 步已经在用）、以及游戏窗口的底图 windowbase_active.png（298×200：薄荷绿外带、紫色描边 #4D23CF、粉色标题带 #F0D1F1、正文 #FFF8FF）。游戏里最接近的"状态显示界面"是直播画面上的状态面板：图标 + 名称 + 数值横排，数值下面带条。所以新版式是按这几样拼的，不是从某一张图上描的：

- 地面：游戏窗口正文的 #FFF8FF（原来就是这个，没变）。
- 粉丝数：单独占顶部一块——游戏的 follower 图标（44 单位）+ 浅蓝标签 + 29 单位的紫色大数字，下面一条紫色横线（学游戏窗口标题带下方的紫色线条）把这一块和下面三项分开。
- 三项状态：每项一行，游戏图标（34 单位）在左、浅蓝标签、数值右对齐（20 单位紫色，超过 80 变红，和原来一样）、后面跟灰色小字 "/100"；数值下面是一条横向的状态条：轨道用游戏图表面板的浅紫 #DBBEED、填充用同面板的蓝 #6EB4E1（超过 80 时填充也变红 #E75353）、外框紫色描边。**原来那块历史直方图面板（右边一整块柱状图）撤掉了**——那是独立版/Rainmeter 皮肤的排法，正是用户说不要用的那个布局；数值漂移的行为（AmeState.tick 每秒推进）没动，只是视图不再攒历史序列。
- 点中的那一行现在垫一层浅粉 #EDD8EF 高亮（游戏窗口的面色），让下面的评语框对应的是哪一项一眼能看出来；原来没有高亮。
- 底部的评语框没动：浅粉底、紫色边、四条评语原文逐字不变，点哪行显示哪条的行为不变。
- 参考宽度从 400 单位改成 320 单位（配合第 1 条的新窗口宽），内部排版数字按上面写的重新排过。

数值来源、每秒漂移、点选行为都没动，改的只有画法和排版。StatsView 里为直方图攒的三份历史列表、seedHistory、push 一并删掉。

### 7. webcam 摸头不恢复

毛病出在 WebcamView 的 playOneShot（WebcamProgram.kt）：它**无条件**把"当前动画和当前模式"存进 preOneshotAnim/preOneshotMode 当作恢复目标，而 onTap 在 ONESHOT 模式期间没有拦截。具体触发过程：点她一下进摸头（ONESHOT，播当前档开心脸）；开心脸的片段是不循环的，播完停在最后一帧，看起来像一张静止的图，用户很自然会再点一下——第二次 playOneShot 把 preOneshotMode 存成了 ONESHOT、preOneshotAnim 存成了开心脸片段本身。等计时结束，step() 的恢复分支把 mode 设回 preOneshotMode（还是 ONESHOT）、setAnim 回开心脸片段，而 oneshotEndAt 已经过期，于是之后每一个 40ms 的 tick 都重新进恢复分支、把同一个片段从第一帧重播——永远冻住。在她看手机的那 3 秒（WHAT_PHONE 的一次性片段）里点一下，结果一样。

修法：

- playOneShot 只在"进入一次性片段之前"（mode 不是 ONESHOT 时）保存恢复目标；已经在一次性片段里时，只换片段、重设计时，不碰恢复目标。
- 保存恢复目标时连被打断动画已经播了多久（preOneshotElapsedMs）一起存；setAnim 加了一个带起始偏移的重载，恢复时从断点续播，而不是从头播。
- step() 的恢复分支加了兜底：万一恢复目标异常是 ONESHOT 本身，退回待机表情，不允许再进 ONESHOT。

修完的行为：不管在待机还是在活动（看手机/看电影/打游戏/出门）里点她，都切到当前档开心脸约 2.4 秒，然后回到点之前那个动画、那个模式、从断点继续；连点只会让开心脸重新计时，不会冻住。原来就有的限制没动（出门、心形眼、甩头发片段期间不触发摸头；WHAT_PHONE 期间不叠加新的一次性片段）。

### 8. 内部颜色补齐图片切片条带

用户截图里"我的电脑"窗口：菜单栏和文件区已经是淡粉，但工具栏/地址栏那一条、窗口最下面的状态栏还是灰的，左边信息栏还是白的。第 6 步没动这几条的原因是它们都是整张画好的图片（资源管理器布局里 explorer_98_top_left/middle/right 三张拼成工具栏+地址栏一条、explorer_98_bottom_* 三张拼状态栏、explorer_98_middle_design 是左边信息栏；记事本底部状态条是 window_bottom_left/middle/right 三张），直接换成纯色会把图上画好的按钮、图标、凹槽一起抹掉。

这次的做法是**保明暗、换色调**，加在 InteriorStyle 里（新函数 applyToSlicesInTree，FloatingWindowManager 在原来那趟平面换色之后紧接着调）：

- 按 drawable 的 constantState 认出这十张切片图（清单在 InteriorStyle.SLICE_RES_IDS：资源管理器 7 张 + window_bottom 3 张），在窗口内容区里逐个找背景是这些图的视图，换成现算出来的换色版位图。布局文件一个字没改，不需要给视图加 id。
- 换色算法（remapBitmap）：逐像素算它相对"这批图当初画在上面的经典灰 #D3CEC7"的明暗比例，再把内部颜色按同样比例缩放——底色正好落成内部颜色，亮部更亮、暗部更暗，图上画好的按钮轮廓、文字、凹槽的明暗关系原样保留。再按像素的饱和度做淡出：饱和度 ≤0.22 的（灰底、白纸面）全量换色；≥0.42 的（彩色图画）完全不动；中间线性过渡，避免在渐变边缘留硬界。信息栏那张图就是靠这条：它的白底（低饱和）换成内部色，图上的彩色窗户画、黑色说明文字、蓝色链接都保持原样。
- 换色结果按（图，目标颜色）缓存，同一颜色下每张图只算一次；切片图都很小（最大一张 553×116），开窗时算不卡。
- 和第 6 步定下的规矩一致：切片只跟内部**颜色**走，不跟纹理图（winui 调色板那条路也是只有颜色）；只设了纹理、没设颜色时，这几条保持原样灰色。没设内部颜色时整个函数直接返回，原版外观分毫不动。

补上的条带：资源管理器的工具栏+地址栏整条（Back/Search 按钮和地址输入框的白槽都在图里，按钮和文字保明暗换色，输入框的白会变成内部色的浅色版——比例 255/207，出来是比内部色更浅的同色，视觉上仍是"亮的输入框"）、资源管理器底部状态栏整条、左边信息栏的白底、记事本底部状态条整条。其他程序没有用这十张图的（grep 过全部 Classic 布局，只有资源管理器和记事本在用），没有别的同类条带遗漏。

一个实现上的不确定：认图靠的是 drawable constantState 同一性（同一资源解出来的 drawable 共享同一个 constantState，这是安卓资源系统的标准行为）；本机不能构建、不能实测，这条只能等构建装机后验证——万一某个系统版本上认不出来，表现就是这几条保持灰色，不会崩、不会画错。

### 改动文件汇总

- app/src/main/java/rocks/gorjan/gokixp/MainActivity.kt（配件名单加 ACCESSORIES_CUSTOM 并入附件文件夹；initializeCustomPrograms 去掉示例回落；快捷启动改为任务栏版 setupTaskbarQuickLaunch，删开始菜单版三个函数和四处调用，挂到 initializeTaskbarElements）
- app/src/main/java/rocks/gorjan/gokixp/apps/custom/DeclaredPrograms.kt（删 DEFAULT_JSON；声明版 stats 窗口改 320×380）
- app/src/main/java/rocks/gorjan/gokixp/apps/custom/ResidentPrograms.kt（任务管理器 320×380）
- app/src/main/java/rocks/gorjan/gokixp/apps/custom/WebcamProgram.kt（webcam 320×240；摸头恢复修复）
- app/src/main/java/rocks/gorjan/gokixp/apps/custom/JineView.kt（JINE 320×420，首次位置加下限保护）
- app/src/main/java/rocks/gorjan/gokixp/apps/custom/JineEngine.kt（发送节奏重做，新增 ame_jine_last_day）
- app/src/main/java/rocks/gorjan/gokixp/apps/custom/StatsView.kt（版式按游戏素材重排，去掉直方图）
- app/src/main/java/rocks/gorjan/gokixp/winui/InteriorStyle.kt（新增切片换色 applyToSlicesInTree / remapBitmap）
- app/src/main/java/rocks/gorjan/gokixp/FloatingWindowManager.kt（平面换色后接切片换色）
- app/src/main/res/layout/start_menu_98.xml（底部条恢复为只有搜索框）
- app/src/main/res/layout/taskbar_98.xml（taskbar_empty_space 里加 taskbar_quick_launch 容器；这个文件不在 wl-check 的对照范围里——wl-check 副本没有 res 目录——本地这份是未动过的上游原版，只加了这一个容器）
- PROGRAMS-SPEC.md（stats 窗口尺寸、示例声明已删、JINE 节奏三处说法同步）

### 自查结果

本机没有构建（按约定走 GitHub Actions）。静态自查：

- 括号配平：改过的 9 个 Kotlin 文件用检查脚本（先剥注释、字符串、字符字面量再数，这次的脚本处理了嵌套块注释和三引号字符串）逐个查过，三类括号差值全部为 0，MainActivity.kt 整文件也是 0（第 8 步记录的老脚本假差这次没有出现，量法不同、不直接可比）。
- XML：start_menu_98.xml、taskbar_98.xml 用 XML 解析器读过，结构合法。
- 引用一致性：全树 grep 确认 quick_launch_row、quick_launch_icons、quick_launch_search_button、setupQuickLaunchBar、expandClassicSearchBox、collapseClassicSearchBox、DEFAULT_JSON、deliverBurst 及已删的 burst 常量/字段、StatsView 的 stressHist/seedHistory/HISTORY_LEN 等残留引用全部为 0；R.id.taskbar_quick_launch 在布局里定义 1 处、代码里引用 1 处；applyToSlicesInTree 定义 1 处、调用 1 处；preOneshotElapsedMs 在 WebcamProgram 里声明、保存、使用各 1 处；ACCESSORIES_CUSTOM 定义 1 处、使用 2 处（并入集合、附件文件夹）。
- 键名：ame_jine_last_day 只在 JineEngine 里定义和使用；quick_launch_apps 的键名和格式没动，老导入文件里的值继续有效。
- 没有改 PREFS_NAME，没有改原有备份 JSON 的结构，没有新增第三方依赖（日期用 java.time，换色用 Bitmap/Color，都是系统自带）。

## 版本号约定（2026-12-03 Anson 定）
- 魔改版用自己的版本号，存在仓库根目录 MOD_VERSION 文件里，构建时自动写进 Release 标题。
- 编号规则：0.<步数>.0 = 第 N 步完成版；同一歩内的小修递增第三位（0.9.1、0.9.2…）。
- 当前版本：v0.9.0（第 9 步）。每次推新改动前先改 MOD_VERSION。
- 成果统一发 Release（固定 latest 链接直下 APK），不再用 Actions 产物压缩包（安卓解压软件普遍报 invalid stored block lengths）。

## 第 10 步（v0.10.0）：常驻窗口开关 + 任务管理器照原版格式重做
- 开关：三个常驻程序的入口（开始菜单附件组、全部程序列表、快捷启动）现在就是开关——窗口开着时点一下关掉，关着时点一下打开（launchSystemApp 里对 resident 程序先查窗口再决定关/开；启动时的自动打开不走这条路，不受影响）。
- 找不回的根因：三个程序此前被 partition 只放进附件文件夹，全部程序列表里根本没有它们；已改成两边都在（附件组保留，列表里也留）。
- 任务管理器照原版格式重做：原版 TaskManagerManager 是四块 GraphManager 面板——粉丝只有图标+名称+数字；压力/好感度/阴暗度各自是图标+名称+数值/100+一句随数值分档（20/40/60/80）的状态词+30 根历史柱（每 4 秒按当前值高低添一根）。数值变化时原版会弹出 +N/-N 气球几秒再换回状态词，照做。数值变红条件照原版代码：压力≥80、好感=0 或满、阴暗=0（原版还会抖动，只取变红）。
- 全部用原版简体中文（从游戏文本表提取）：标签 粉丝/压力/好感度/阴暗度；状态词 压力：办得到办得到办得到！/还撑得住！/好像有点累了/好痛苦/想死了；好感度：漠不关心/炮友/对象/小甜熏/敲喜翻；阴暗度：正常健康/略有负能/发作边缘/正在发作/彻底堕落。旧的英文说明框和横条去掉。
- 任务管理器窗口默认高度 380→430（内容变高；已有存档窗口位置的用户不受影响，内容从顶部排，多余空间留在底部）。
- 开始菜单打开卡顿优化：hideStartMenu 原来每次关菜单都把应用列表缓存清掉（所谓内存优化），导致每次打开都重新查询全部应用、加载图标、按名排序、重建列表。改为保留缓存，只在应用集合真的变化时失效（包变化、私人空间变化、手动刷新等原有路径不变）。
- 任务栏快捷启动可原地编辑（Anson 要求，不做设置面板）：长按快捷启动图标直接移除；在开始菜单里长按任何应用，菜单里多一项 Add/Remove from Quick Launch。上限仍是 6 个。
- v0.10.1 文件夹图标换成游戏原图（Anson 要求）：按文件夹名字取图——游戏/Games 是粉色手柄，影音/Entertainment 是电影胶片，社交通讯是游戏里的聊天应用图标，视觉小说是文本图标，网络与浏览器是搜索图标；其余文件夹统一用游戏自己的文件夹打开图。桌面文件夹和开始菜单文件夹都换，资源管理器里的真实文件夹不动。图在 assets/folder_icons/，从游戏 64px 原图 ×3 最近邻放大。
- v0.10.2 修两个毛病（Anson 报）：①旋转屏幕后图标重排——导入的布局只有竖屏位置，横屏没有位置的图标原来按列表顺序塞进空格，顺序全乱；改成按它们在另一个方向上的站位顺序（第几屏、第几格）依次填，相对顺序保持。②背景有时候会消失——壁纸是从相册选图时存的是图片地址，这种地址偶尔会读不出来（比如刚开机图库还没就绪），原代码一读不出就把壁纸设置删掉换成默认图；改成：读不出来只当次用默认图、设置保留；读出来时顺手在应用自己的文件夹里存一份副本，设置改指副本，之后再也不走那个地址。另外把游戏壁纸（竖屏 1080×2400）打进了安装包（assets/wallpapers/Needy Angel (m).jpg），演示配置包 v7 的壁纸直接指它，不再带那个别的手机上的相册地址。
- v0.11.0 第 11 步（Anson 定，先做这个，手势改装现成的 HyperGesture）：壁纸轮播。显示属性的背景页多了一行"壁纸轮播"：按钮点着切换模式（关闭／回到桌面时换／每 15 分钟／每 1 小时／回到桌面＋每小时）；列表里长按一张壁纸把它加入或移出轮播，名字后面会带"（轮播）"标记；自己从相册选的壁纸会以"我选的壁纸"出现在列表第一行，也能加入轮播。轮播的图就是壁纸设置本身用的那套引用（内置图或应用内副本），加载走同一个入口。顺带修了一个第 10 步埋下的回归：从相册选的壁纸转成应用内副本后，离开桌面再回来时重载壁纸的那段代码只认内置图、读不出副本文件，壁纸会空掉；改成和首次加载走同一个入口。
- v0.12.0 第 12 步（Anson 要求）：NGO 系统总开关。显示属性的设置页里（Show 'My Briefcase' 下面）多了一个勾选"开启 NGO 系统（摄像头、JINE、任务管理器）"。关掉：三个常驻窗口立刻关闭、开机不再自动打开，数值漂移和各窗口的计时都长在窗口里，关了就全停，系统整个歇着；同时桌面上会出现一个"NGO 系统"图标（超天酱头像），和自带 Briefcase 一个路子——点它就把系统重新打开、三个窗口一起出来。系统开着的时候这个图标不在桌面上。开始菜单里点任意一个常驻程序，也一样是把系统重新打开。另外系统开着时点这个图标，是把三个窗口成组地开/关。
