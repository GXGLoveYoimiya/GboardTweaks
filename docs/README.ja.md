<img src="icon.png" width="96" alt="">

# Gboard Tweaks

[简体中文](README.md) · [繁體中文](README.zh-TW.md) · **日本語** · [English](README.en.md)

Gboard（Google キーボード）にピンイン入力、日本語入力、クリップボード、テーマなどの小さな改善を加える LSPosed モジュールです。

各機能には個別のスイッチがあり、初期状態ではすべてオフになっています。モジュール内で必要に応じて有効にしてください。

## スクリーンショット

画面は簡体字中国語表示です。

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

## 機能

### ピンイン（簡体字・繁体字に対応）

- **大文字を含むときは入力どおりだけ表示**：入力中に大文字が含まれる場合、英語の予測候補を出さず、入力した文字列だけを表示します。
- **記号・Enter でそのまま確定**：大文字を含む場合、記号や Enter を押すと入力した文字列をスペースなしで先に確定します。
- **数字を続けて入力**：大文字を含む場合、数字もすぐには確定せず入力欄に続けて入力できます（例：ABC123）。
- **入力欄のスペースを削除**：入力欄内のピンインからスペースを取り除きます。
- **時刻と日付**：shijian / riqi と打つと、候補欄に現在時刻や今日の日付が表示され、展開すると他の形式も選べます。
- **数字の後ろで「。」を「.」に変更**：数字を入力した直後、「。」キーが「.」に変わり、小数が打ちやすくなります。
- **数式の計算結果を候補に表示**：`12*3.5+8=` と入力すると、候補欄に計算結果が表示されます。

### 日本語

- **英数字をデフォルトで半角**にします。
- **12キーのフリック表示**：かなキーや英字・数字キーに、各方向へフリックしたときに打てる文字を表示します。

### クリップボード

- **保持期間と保存件数を延長**：Gboard 標準では 1 時間・最新 5 件のみ表示されます。有効にすると保持期間と最大保存件数を設定でき、ピン留めした項目は最大 500 件まで保存できます。
- **貼り付けた項目を先頭に**：クリップボードから貼り付けた項目が、次回開いたときに一番上へ移動します。

### テーマ

- **テーマのアクセントカラー**：カスタム画像テーマのみ有効で、Enter キーや選択中のキー、インジケーターなどの色を変更します。色は Gboard 標準、システムカラー、テーマ画像から抽出、カスタムから選べ、トーンも明るい・標準・濃いの 3 段階から選択できます。
- Gboard 設定の「テーマ」の下に項目を追加し、この設定を直接開けるようにすることもできます。

### その他

- **動作チェック**：現在の Gboard バージョンで各機能が使えるか確認できます。Gboard のアップデート後は、まずここで確認できます。
- **表示言語**：简体中文・繁體中文・日本語・English に対応しています。初期設定はシステムに従いますが、メイン画面下部から手動で選択することもできます。

## 動作環境

- Android 12 以上、Root 化済み、LSPosed（または互換性のある Xposed フレームワーク）導入済み
- Gboard（18.6.8 で動作確認済み）
- 現在は Xiaomi 15 Pro でのみ実機テストを行っています。他の機種でも理論上は動作しますが、問題が発生した場合は [Issues](https://github.com/GXGLoveYoimiya/GboardTweaks/issues) までご報告ください。

## インストール

1. [Releases](https://github.com/GXGLoveYoimiya/GboardTweaks/releases) から APK をダウンロードしてインストールします。
2. LSPosed でモジュールを有効にします。スコープは Gboard（`com.google.android.inputmethod.latin`）で、自動的に選択されます。
3. Gboard Tweaks を開いて必要な機能を有効にし、メイン画面の「Gboard を再起動」をタップします。

## 制限事項

- 本モジュールは Gboard の内部実装に依存しているため、Gboard のアップデートによって一部機能が動作しなくなる場合があります。どの機能が使えるかは「動作チェック」で確認できます。
- ネットワーク通信は行わず、データは一切収集しません。

## ビルド

JDK 17+ と Android SDK が必要です。`gradle assembleRelease` を実行してください。署名設定が見つからない場合は debug キーで署名されます。

## ライセンス

本プロジェクトは [GPL-3.0](https://github.com/GXGLoveYoimiya/GboardTweaks/blob/main/LICENSE) のもとで公開されています。Google および Gboard とは一切関係ありません。
