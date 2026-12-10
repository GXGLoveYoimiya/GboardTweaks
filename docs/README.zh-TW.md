<img src="icon.png" width="96" alt="">

# Gboard Tweaks

[简体中文](README.md) · **繁體中文** · [日本語](README.ja.md) · [English](README.en.md)

一個 LSPosed 模組，為 Gboard（Google 鍵盤）加上一些小改進：拼音輸入、日文輸入、剪貼簿與主題。

每個功能都有獨立的開關，預設全部關閉，在模組裡依需求開啟。

## 截圖

畫面為簡體中文介面。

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

### 拼音（簡體、繁體皆支援）

- **大寫時只出原文**：輸入的內容裡有大寫字母時，候選字列只顯示你打的原文，不出英文聯想。
- **按符號、Enter 直接送出原文**：有大寫字母時，按符號或 Enter 會先把原文送出，不帶空格。
- **數字接著打**：有大寫字母時，數字也留在輸入框裡一起打（例如 ABC123），不會直接送出。
- **輸入框內去掉空格**：輸入框裡的拼音不帶空格。
- **時間和日期**：打 shijian / riqi，候選字列會出現現在的時間或今天的日期，展開後還有其他格式。
- **數字後「。」鍵變「.」**：剛打完數字時，「。」鍵會變成「.」，打小數更順手。
- **算式直接出結果**：打 `12*3.5+8=` 後，候選字列會出現計算結果。

### 日語

- **字母、數字預設半形**。
- **12 鍵顯示滑動字**：假名鍵、英文與數字鍵上顯示各個方向滑出來的字。

### 剪貼簿

- **保留更久、儲存更多**：Gboard 原先只留 1 小時、只顯示最近 5 筆。開啟後可設定保留時間和最多儲存筆數，釘選的項目最多 500 筆。
- **貼上後置頂**：在剪貼簿裡點哪筆貼上，下次開啟時它就排到最上面。

### 主題

- **主題強調色**：只對自訂圖片主題有效，會改變 Enter 鍵、選取的按鍵、指示條等處的顏色。顏色可以跟隨 Gboard 預設、跟隨系統、從主題圖片取色或自訂，也能選擇淺色、中間色、深色三種色調。
- 可以在 Gboard 設定首頁「主題」下方加入一個入口，直接開啟這項設定。

### 其他

- **功能自檢**：查看每個功能在目前 Gboard 版本上能不能用。Gboard 更新後，可以先在這裡確認。
- **介面語言**：支援简体中文、繁體中文、日本語、English，預設跟隨系統，也可以在主頁底部手動選擇。

## 需求

- Android 12 及以上，已 Root，裝有 LSPosed（或相容的 Xposed 框架）
- Gboard（於 18.6.8 上測試）
- 目前只在 Xiaomi 15 Pro 上實測過。其他機型理論上也能用，遇到問題歡迎在 [Issues](https://github.com/GXGLoveYoimiya/GboardTweaks/issues) 回報。

## 安裝

1. 從 [Releases](https://github.com/GXGLoveYoimiya/GboardTweaks/releases) 下載 APK 並安裝。
2. 在 LSPosed 中啟用模組。作用域為 Gboard（`com.google.android.inputmethod.latin`），會自動勾選。
3. 開啟 Gboard Tweaks，打開需要的功能，再點主頁上的「重新啟動 Gboard」。

## 限制

- 模組依賴 Gboard 的內部程式碼，Gboard 更新後部分功能可能失效。可以用「功能自檢」查看哪些功能還能用。
- 不連網，不收集任何資料。

## 編譯

需要 JDK 17+ 和 Android SDK，執行 `gradle assembleRelease` 即可。找不到簽署設定時會使用 debug 金鑰簽署。

## 授權條款

本專案以 [GPL-3.0](https://github.com/GXGLoveYoimiya/GboardTweaks/blob/main/LICENSE) 授權釋出，與 Google 及 Gboard 無關。
