# 堆叠信号 / SignalStyle

把双卡的两组信号图标合并成一个 iOS 风格的堆叠图标：**上排 4 根竖条 = 卡 1**，**下排 4 个圆点 = 卡 2**。

5G 文字、上下行箭头仍然用系统原生的绘制，模块只替换信号图标本身，所以字体、主题、动画都跟原生一致。

![preview](docs/pic.jpg)

## 特性

- 双卡堆叠：竖条（卡 1）+ 圆点（卡 2），单卡时只显示竖条
- 5G / 4G / 5G-A 文字保留系统原生，可开关
- 上下行箭头保留系统原生，可开关，并自动对齐信号图标底边
- 信号左边距可调（-10 ~ 10 dp）
- 一键重启系统界面（root）
- 设置实时生效，不需要重启手机

## 适配环境

开发和测试环境：

- iQOO Neo8（V2301A），OriginOS 6 / Android 16
- LSPosed（Zygisk / KernelSU 均可）

模块 hook 的是 vivo 的 `com.vivo.systemui.statusbar.network.VivoMobileSignal` 和
`StatusIconContainer` 的图标排布逻辑，所以：

- 理论上适用于其他 OriginOS 6 的 vivo / iQOO 机型
- 非 vivo 机型没有这些类，模块不会生效（也不会崩溃）

## 安装

1. 安装 APK
2. 在 LSPosed 里启用模块，作用域勾选 **系统界面（com.android.systemui）**
3. 重启系统界面（模块设置页里有按钮）或重启手机
4. 打开「堆叠信号」设置页调整选项

## 构建

不依赖 Gradle，只用 Android SDK 的 build-tools：

```powershell
# 需要 JDK 17+、Android SDK（platforms/android-36 + build-tools）、Python 3
powershell -ExecutionPolicy Bypass -File scripts\build.ps1 -Sdk "C:\Android\Sdk" -Jdk "C:\Program Files\Java\jdk-17"
```

产物在 `build\SignalStyle.apk`。

首次构建会自动生成 `debug.keystore`（仅用于本地调试签名），不会提交到仓库。

## 原理

- Hook `VivoMobileSignal#setLevel(int, boolean)`，拿到每张卡的信号格数，替换 `ImageView` 的 drawable
- 自绘 `BarsDotsDrawable`：竖条 + 圆点，尺寸沿用原生 drawable，颜色跟随系统 tint
- Hook `StatusIconContainer#calculateIconTranslations`，在系统算完位置后修正信号组的水平偏移
- 5G 文字的缩放、箭头对齐通过 `translation` / `scale` 微调，带限幅保护，避免被父容器裁切
- 设置通过模块自带的 ContentProvider 传递（`content://com.sdmnx.signalstyle.config/config`），
  SystemUI 侧用 `ContentObserver` 监听，改完约 1 秒生效

## 已知限制

- 只处理状态栏，不处理下拉控制中心的运营商行
- 5G 文字的宽度是图片（`ImageView`），无法读取文字内容，所以 4G / 5G / 5G-A 切换时
  位置可能有 1~3px 浮动
- 不同主题下信号图标的原生尺寸可能不同，极端情况下需要微调 `BarsDotsDrawable` 里的比例常量

## 隐私

- 不联网、不收集任何数据、不读取通讯录/位置/存储
- root 只用于「一键重启系统界面」（`kill` SystemUI 进程），没有其他用途

## License

MIT
