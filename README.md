# 星河战机 (PlaneShooter)

一款使用 **Java + libGDX + Android 原生 API** 开发的竖屏弹幕射击游戏。

当前已接入 libGDX，由引擎管理战斗帧循环、OpenGL 显示、触摸输入和生命周期。原有 Java 玩法、原生菜单、存档和合成音效继续使用；Canvas 画面通过兼容层绘制到纹理，因此这仍是 Android 专用的渐进迁移版本。详见 [引擎接入说明](docs/libgdx-integration.md)。

## 基本信息

| 项目 | 信息 |
| --- | --- |
| 当前版本 | v4.3.0 |
| 包名 | `com.planeshooter.game` |
| 系统要求 | Android 5.0+ |
| 开发语言 | Java |
| 开发方式 | libGDX 1.14.0 + Android 原生 API |

## 主要内容

### 战机与机库

游戏目前有 7 架可用战机。不同战机拥有各自的生命、攻击力、僚机位、主炮弹幕和专属 S 技能。

每架战机有自己的外形。机库会先显示与当前装备的数值对比，再决定是否购买；钱不够时直接写明还差多少。

### 僚机系统

目前有 6 种僚机，包括直射、散射、导弹、光束、电弧和穿甲等类型。

僚机会跟随主机编队作战，不同僚机在攻击方式、血量和用途上有所区别。

### 双货币系统

游戏使用金币和钻石两种货币。

- 金币主要通过击杀敌机获得，用于补给站消费和部分机库内容。
- 钻石更稀有，可用于解锁高阶内容、战前强化和复活。
- 点钱包旁边的「+」可以用钻石兑换金币，确认后才会扣除。

### 战前准备

每局开始前可以选择若干强化项目，例如初始火力、生命上限、炸弹数量和金币吸附范围。

这些强化只对当前一局生效，方便玩家根据不同玩法做取舍。

### 补给站

游戏进行过程中会出现友方航母。进入补给范围后可以打开补给菜单，用局内金币进行维修、强化、购买僚机或调整战机配置。

### S 技能

不同战机拥有不同的专属技能。通过拾取 S 道具积攒次数后，可以在战斗中主动释放。

目前包括散射、火焰、雷电、幻影、星海弹幕、射线和轰炸等不同表现形式。

### Boss 系统

游戏包含普通 Boss 和大型 Boss。

大型 Boss 拥有更复杂的移动和弹幕逻辑，并会在生命值下降后进入第二阶段。部分 Boss 会在阶段切换时清除弹幕并更换攻击方式。

### 敌机与道具

目前实现了多种敌机类型，包括普通敌机、俯冲机、神风机、护盾机和布雷机等。

道具包括：

- `P`：火力升级
- `B`：炸弹
- `H`：生命恢复
- `W`：僚机
- `S`：技能
- `D`：护盾

部分道具会在屏幕边缘反弹，直到被玩家拾取。

## 多语言

支持 20 种语言：简体中文、繁体中文、英语、西班牙语、葡萄牙语、法语、德语、意大利语、俄语、土耳其语、印尼语、马来语、越南语、泰语、日语、韩语、印地语、孟加拉语、乌尔都语、阿拉伯语。默认跟随手机系统语言，也可以在“设置”里手动选择；系统语言不在支持范围内时显示英语。阿拉伯语和乌尔都语的菜单页从右往左排列。

- 文字在 `res/values*/strings.xml`：`values` 是英语（默认），`values-zh` 是简体中文，印尼语的目录名是 `values-in`。
- 新增或修改文案时，所有语言的文件都要有同名条目，占位符（如 `%1$s`）保持一致；`LangTest` 会检查。
- 新增语言：在 `Lang.java` 的 `TAGS` 和 `NAMES` 各加一项，再建对应的 `values-xx` 目录。

## 操作

- 拖动屏幕控制战机移动，战机会自动开火。
- 左下角按钮使用炸弹，可清除弹幕并对敌人造成伤害。
- 右下角按钮释放当前战机的 S 技能。
- 战机下方的弧线是当前生命；右侧连击数字下的细条是连击剩余时间。
- 游戏提供多档难度设置，并支持不同拖动方式和操作灵敏度调整。

## 存档与恢复

游戏支持局内存档。

- 暂停菜单可以继续、重新开始或保存退出；重新开始会回到战前准备，本局强化归零。
- 复活次数和保底掉落进度随存档保存，在复活界面退出后继续游戏仍会回到复活界面。
- 切换后台或熄屏时会自动暂停并保存。
- Activity 重建后可以恢复之前的游戏状态。
- 游戏结束后会记录分数、波数、击杀、连击和游戏时长等数据。
- 主菜单会根据是否存在存档决定是否显示“继续游戏”。

## 技术实现

战斗由 libGDX 的 Android 后端承载；游戏规则保留为 Java，画面使用 Canvas 兼容层，菜单继续采用 Android 原生控件。

开发过程中重点练习和实现了：

- 游戏主循环与画面刷新
- 自定义绘制
- 玩家、敌机、Boss、僚机和子弹的状态管理
- 弹幕生成与移动
- 碰撞检测
- 游戏 UI 与战斗逻辑协作
- 存档与本地数据持久化
- 音效和背景音乐管理
- 多个 Activity 之间的页面与状态切换
- Bug 排查和持续迭代

项目使用 Gradle Wrapper 管理引擎依赖和 Android 打包，`build.ps1` 提供 Windows 构建入口。本地 SDK 配置与签名文件不纳入版本控制。

## 构建

需要 JDK 17、Android SDK Platform 35、Build Tools 36.1.0，首次构建需要联网下载依赖。

```powershell
# 首次配置：替换为本机 Android SDK 目录
.\build.ps1 -SdkPath "D:\Android SDK" -Test

# 后续构建
.\build.ps1 -Test
```

输出：`out/PlaneShooter-libgdx-debug.apk`。Android Studio 可以直接打开项目根目录。
也可配置 `local.properties` / `ANDROID_HOME` 后使用 `gradlew.bat :android:assembleDebug`。
`build.ps1 -Release` 生成未签名的 release APK；发布签名由开发者自行配置。

## 代码结构

```text
src/com/planeshooter/game/
├── SplashActivity.java     启动页
├── MainMenuActivity.java   主菜单
├── HangarActivity.java     机库与战机购买
├── PrebattleActivity.java  战前准备与补给站
├── UpgradeActivity.java    战机强化（目前没有入口）
├── HelpActivity.java       帮助与图鉴
├── GameActivity.java       libGDX Android 宿主、系统返回与安全区
├── GameWorld.java          原 GameView 的玩法、敌机、Boss、碰撞、HUD
├── engine/
│   ├── PlaneShooterGame.java     引擎生命周期、输入和帧入口
│   ├── CanvasFrameRenderer.java  Canvas → OpenGL 纹理兼容层
│   ├── GameViewport.java         屏幕与战斗坐标换算
│   └── FixedStepClock.java       固定 60 Hz 玩法更新
├── Art.java                统一的颜色、字体、面板、图标和战机外形
├── Ships.java              战机、僚机和技能相关定义
├── SettingsActivity.java   设置
├── HighScoreActivity.java  最高分记录
├── SoundManager.java       音效与 BGM
├── Prefs.java              设置、存档、货币和记录持久化
├── Lang.java               语言选择、取词与数字格式
├── LocalizedActivity.java  原生页面的公共基类（全屏、语言）
└── UiUtil.java             原生页面的按钮、面板、钱包、对话框等控件
```

## 当前状态

项目仍在持续调整中，后续会继续优化：

- 敌机和弹幕种类
- 关卡节奏
- 战机平衡
- UI 表现
- 音效与反馈
- 代码结构

## 说明

这是一个个人学习和游戏开发实践项目，主要目的是把课堂中学到的 Java、Android 和软件开发知识应用到一个完整可运行的游戏里，并在不断修改中积累实际开发经验。
