# libGDX 接入说明

## 当前实现

本次接入采用 libGDX 1.14.0 的 Android 后端。该版本使用 AndroidX Core 1.15.0，保留项目原有的 Android 5.0（API 21）最低支持；1.14.2 使用的 AndroidX Core 1.17.0 要求更高的最低系统版本，因此没有直接升级到它。

```text
Android 原生菜单 / 机库 / 设置 / 帮助
                 ↓
GameActivity（AndroidApplication）
                 ↓
PlaneShooterGame（libGDX 生命周期 / InputProcessor）
         ├─ FixedStepClock → GameWorld.advance()
         └─ CanvasFrameRenderer → GameWorld.draw(Canvas)
                       ↓
              Bitmap → 纹理 → SpriteBatch → OpenGL
```

- 游戏循环已经由 libGDX 的 GL 线程驱动，移除了原来的 SurfaceView 和手写 GameThread。
- GameWorld 保留全部战机、僚机、技能、敌机、Boss、道具、商店和结算逻辑。
- 游戏规则以固定 60 Hz 更新，避免高刷新率手机改变逐帧运动效果。长时间卡顿的追赶步数有上限，切后台时重置时钟。
- 游戏使用 720 宽的逻辑坐标，按屏幕宽高比计算高度。显示、触摸、刘海安全区共用比例，移动与炸弹/技能按钮支持多指输入。
- Android 页面切换通过主线程执行。引擎暂停回调负责暂停、清理触摸状态和保存；恢复后保留暂停菜单，补给站返回会刷新配置。
- 保留原包名、SharedPreferences 文件及字段，已有金币、钻石、解锁和存档继续由 Prefs 读取。继续游戏仍从保存波次开头恢复，不保存每颗子弹的位置。
- 使用原 SoundManager 合成音效/BGM；关闭 libGDX 的音频后端以避免两套音频争用。
- 帧纹理采用 libGDX managed texture，支持 Android GL 上下文丢失后的重建；尺寸变化或退出时释放 Bitmap、Pixmap、纹理和 SpriteBatch。

## 迁移边界

这是能运行现有游戏的引擎接入版本，尚未把所有绘制改成 libGDX 原生精灵/网格。每帧仍在 CPU 上用 Canvas 光栅化，再上传整张纹理；这种兼容方式能保留现有渐变、中文字体、路径和特效，但有性能成本，不能据此宣称帧率提高。渐变和星云原本占一帧的绝大部分时间，现在由 `Backdrop.java` 缓存成底图，每帧只拷贝，新的一张分 12 帧在后台画完再换上；行星、星星、飞机和子弹仍逐帧现画。画面按 720 宽绘制，大屏清晰度也可能低于原先直接按物理像素绘制的版本。

项目仍依赖 Android 的 Canvas、Context、SoundPool 和原生 Activity，当前没有桌面/iOS 启动器。若进一步迁移，可以先将子弹、飞机等高频内容改成 SpriteBatch / 缓存纹理，再逐步分离 HUD、音频和存档的平台接口。

## 构建与版本

- JDK 17；Gradle Wrapper 8.13；Android Gradle Plugin 8.13.1。
- compileSdk 35；targetSdk 34；minSdk 21；Build Tools 36.1.0。
- 版本号统一在 `android/build.gradle`：4.3.0 / 38。
- 引擎原生库打包四种 ABI：armeabi-v7a、arm64-v8a、x86、x86_64。
- 使用 Gradle 处理 AAR 的资源/Manifest 和 Java API desugaring，代替旧手工 javac/d8 打包流程。
- `build.ps1` 读取显式 SDK 路径、local.properties 或 Android SDK 环境变量，自动沿用无认证的 Windows 系统 HTTP 代理（若配置），仅对本次构建设置短路径 Java 套接字目录。
- Windows 构建默认使用项目内 `.gradle-user` 缓存，可只读复用用户目录下已经下载的依赖；设置 `GRADLE_USER_HOME` 可覆盖默认位置。
- 若本地已有 `debug.keystore`，继续使用同一个 debug 签名。release 默认未签名，不读取旧的发布密钥或密码文件；已有正式版安装需用同一发布证书签名后才能覆盖安装。

## 验证

```powershell
# 构建并执行坐标/计时单元测试
.\build.ps1 -Test

# 使用 SDK 内已经安装的 x86_64 系统镜像创建独立、无窗口模拟器
.\tools\test-engine.ps1 -SdkPath "D:\Android SDK"
```

`tools/test-engine.ps1` 把测试虚拟机、日志和画面截图放在被 Git 忽略的 `.engine-test` 中，默认使用端口 5584，结束后关闭本次创建的模拟器。测试会改变测试安装中的存档，因此仅在该独立模拟器执行；不会选择连接的真实手机。

单元测试覆盖不同宽高比的触摸/安全区映射，以及 30/60/90/120/144 Hz 下的一致更新节奏。设备测试覆盖真实 libGDX/OpenGL 帧、自动射击、多指炸弹、触摸取消、暂停/存档/恢复、补给强化、七架战机/六种僚机及技能绘制、原生帮助页往返与 Activity 重建。测试结果以实际执行日志为准，不代表所有设备性能和全部高波次玩法均已验证。

### 本次验证结果（2026-09-12）

- Debug APK 和设备测试 APK 编译通过；6 项 JUnit 测试全部通过。
- 独立 x86_64、16 KB 页大小的 Android API 37 模拟器中，设备冒烟测试通过；内存配置为 4 GB，使用 SwiftShader。
- 已查看 `engine-play.png` 和 `engine-skill.png`，确认战斗画面方向、中文、HUD 和技能画面正常显示。
- 首轮模拟器测试因 2 GB 内存不足被系统终止；提高模拟器内存后通过。截图中发现的纹理上下翻转已修复。
- 尚未在真实手机上做帧率、耗电和长时间高波次测试，也没有完成 Android 5.0 设备实测。

## 官方参考

- [libGDX Android 启动与配置](https://libgdx.com/wiki/app/starter-classes-and-configuration)
- [libGDX 生命周期](https://libgdx.com/wiki/app/the-life-cycle)
- [libGDX 1.14.0 发布说明](https://libgdx.com/news/2025/10/gdx-1-14-0)
- [Android Gradle Plugin 8.13 文档](https://developer.android.com/build/releases/agp-8-13-0-release-notes)
