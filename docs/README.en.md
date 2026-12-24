<img src="icon.png" width="96" alt="">

# Gboard Tweaks

[简体中文](README.md) · [繁體中文](README.zh-TW.md) · [日本語](README.ja.md) · **English**

An LSPosed module that adds small improvements to Gboard (Google Keyboard) for Pinyin input, Japanese input, clipboard, and themes.

Every feature has its own toggle and is off by default; enable what you need in the module.

## Features

### Chinese (Simplified & Traditional)

- **Only show what you typed when uppercase**: When your input contains uppercase letters, the candidate bar only shows what you typed without English suggestions.
- **Commit raw text on punctuation or Enter**: When uppercase letters are present, pressing punctuation or Enter commits the raw text first without spaces.
- **Keep digits in composing**: When uppercase letters are present, digits stay in the composing text (e.g., ABC123) instead of committing immediately.
- **Remove spaces in composing preview**: Removes spaces from Pinyin in the composing input box.
- **Time and date**: Type shijian / riqi to show the current time or today's date in the candidate bar, with more formats when expanded.
- **Turn 「。」 into 「.」 after digits**: Right after typing a digit, the 「。」 key changes to 「.」 for easier decimal input.
- **Calculate expressions**: Type `12*3.5+8=` to show the calculated result in the candidate bar.
- **Move 9-key digits below letters** (Simplified only): On the 9-key Pinyin and Stroke keyboards, small digits appear centered below the letters instead of in the top-right corner. On the space bar, 0 appears to the right of the text.

### Japanese

- **Half-width letters & digits by default**.
- **12-key flick hints**: Shows flick characters for each direction on kana, letter, and digit keys.

### Clipboard

- **Keep longer & save more**: Gboard normally keeps items for 1 hour and shows only the 5 most recent items. When enabled, you can configure the retention time and max saved items, and pin up to 500 items.
- **Move to top on paste**: Tapping an item in the clipboard to paste moves it to the top the next time you open the clipboard.
- **Separate limits for images**: Copied images and screenshots are counted separately from text, with their own retention time and item limit.
- **Save new photos to the clipboard**: Photos you take with the camera also appear in the clipboard. They can share the limits with screenshots or have their own.
- **Recognize more screenshot folders**: Screenshots in folders with other names, such as Chinese ones, are saved to the clipboard too.

### Theme

- **Theme accent color**: Only applies to custom image themes, changing the color of the Enter key, active keys, indicators, and similar elements. The color can follow Gboard default, follow system color, be extracted from the theme image, or use a custom color, with Light, Medium, and Dark tones.

### Other

- **Blind typing**: Hide labels and icons on the keys you choose, with separate switches for letter and kana keys, number keys, symbol keys, and other keys. Works on Simplified Chinese, Traditional Chinese, Japanese, and English keyboards. The toolbar, and the numbers and symbols on the number and symbol pages, always stay visible. Handwriting is not affected.
- **Match keyboard heights**: All keyboards in every language are raised to the height of the tallest one you use, so the height no longer changes when you switch.
- **Show entry in Gboard settings**: Optional. Adds an item above "About" in Gboard settings that opens this module.
- **Self-check**: Check whether each feature works on your current Gboard version. Useful to verify after a Gboard update.
- **Interface language**: Supports 简体中文, 繁體中文, 日本語, and English. Follows system by default, or can be selected manually on the Settings page.

## Requirements

- Android 12 or higher, Root access, and LSPosed (or a compatible Xposed framework)
- Gboard (tested on 18.6.8 – 18.8.4)
- Only tested on Xiaomi 15 Pro so far. It should work on other devices in theory; feel free to report issues in [Issues](https://github.com/GXGLoveYoimiya/GboardTweaks/issues).

## Installation

1. Download and install the APK from [Releases](https://github.com/GXGLoveYoimiya/GboardTweaks/releases).
2. Enable the module in LSPosed. The scope is Gboard (`com.google.android.inputmethod.latin`), which is selected automatically.
3. Open Gboard Tweaks, enable the features you want, and tap the restart button (Restart Gboard) at the top right of the Home page.

## Limitations

- Because the module relies on Gboard's internal code, some features may break after a Gboard update. Use "Self-check" to see which features still work.
- No data is collected. The app only goes online when you tap "Check for updates" in Settings, to look up the latest version on GitHub.

## Building

Requires JDK 17+ and the Android SDK. Run `gradle assembleRelease`. If no signing config is found, it falls back to signing with the debug key.

## License

Licensed under [GPL-3.0](https://github.com/GXGLoveYoimiya/GboardTweaks/blob/main/LICENSE). Not affiliated with Google or Gboard.
