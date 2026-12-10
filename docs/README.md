<img src="icon.png" width="96" alt="">

# Gboard Tweaks

**简体中文** · [繁體中文](README.zh-TW.md) · [日本語](README.ja.md) · [English](README.en.md)

一个 LSPosed 模块，给 Gboard（Google 键盘）加上一些小改进：拼音输入、日文输入、剪贴板和主题。

每个功能都有单独的开关，默认全部关闭，在模块里按需打开。

## 截图

<p>
<img src="screenshots/main.jpg" width="250" alt="main">
<img src="screenshots/simplified.jpg" width="250" alt="simplified">
<img src="screenshots/traditional.jpg" width="250" alt="traditional">
</p>
<p>
<img src="screenshots/japanese.jpg" width="250" alt="japanese">
<img src="screenshots/clipboard.jpg" width="250" alt="clipboard">
<img src="screenshots/accent.jpg" width="250" alt="accent">
</p>

## 功能

### 拼音（简体、繁体都支持）

- **大写时只出原文**：打的字里有大写字母时，候选栏只显示你打的原文，不出英文联想。
- **按符号、回车直接上屏原文**：有大写字母时，按符号或回车先把原文打出来，不带空格。
- **数字接着打**：有大写字母时，数字也留在输入框里一起打（比如 ABC123），不会直接上屏。
- **输入框里去掉空格**：输入框里的拼音不带空格。
- **时间和日期**：打 shijian / riqi，候选栏里出现现在的时间或今天的日期，展开后还有别的格式。
- **数字后「。」键变「.」**：刚打完数字时，「。」键会变成「.」，打小数更顺手。
- **算式直接出结果**：打 `12*3.5+8=` 后，候选栏会出现计算结果。

### 日文

- **字母、数字默认半角**。
- **12 键显示划向**：假名键、英文和数字键上显示各个方向划出来的字。

### 剪贴板

- **保留更久、保存更多**：Gboard 自己只留 1 小时、只显示最近 5 条。打开后可以设保留时长和最多保存条数，固定的条目最多 500 条。
- **粘贴后置顶**：在剪贴板里点哪条粘贴，下次打开时它就排到最上面。

### 主题

- **主题强调色**：只对自定义图片主题有效，改变回车键、选中的按键、指示条等处的颜色。颜色可以跟随 Gboard 默认、跟随系统、从主题图片取色或自定义，还能选浅、中、深三档色调。
- 可以在 Gboard 设置首页的「主题」下面加一个入口，直接打开这个设置。

### 其他

- **功能自检**：查看每个功能在当前 Gboard 版本上能不能用。Gboard 更新后，可以先在这里确认。
- **界面语言**：支持简体中文、繁體中文、日本語、English，默认跟随系统，也可以在主页底部手动选择。

## 要求

- Android 12 及以上，已 Root，装有 LSPosed（或兼容的 Xposed 框架）
- Gboard（在 18.6.8 上测试）
- 目前只在 Xiaomi 15 Pro 上实测过。其他机型理论上也能用，遇到问题欢迎在 [Issues](https://github.com/GXGLoveYoimiya/GboardTweaks/issues) 反馈。

## 安装

1. 从 [Releases](https://github.com/GXGLoveYoimiya/GboardTweaks/releases) 下载 APK 并安装。
2. 在 LSPosed 中启用模块。作用域是 Gboard（`com.google.android.inputmethod.latin`），会自动勾选。
3. 打开 Gboard Tweaks，打开需要的功能，再点主页上的「重启 Gboard」。

## 局限

- 模块依赖 Gboard 的内部代码，Gboard 更新后部分功能可能失效。可以用「功能自检」查看哪些功能还能用。
- 不联网，不收集任何数据。

## 编译

需要 JDK 17+ 和 Android SDK，运行 `gradle assembleRelease` 即可。找不到签名配置时用 debug 密钥签名。

## 许可

本项目以 [GPL-3.0](https://github.com/GXGLoveYoimiya/GboardTweaks/blob/main/LICENSE) 发布，与 Google 及 Gboard 无关。
