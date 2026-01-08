# v11y ロードマップ

## 概要

v11y は Kotlin Multiplatform を使用した音声録音アプリで、ONNX Runtime + RNNoise によるノイズ除去機能を搭載。

---

## 完了済み

### Phase 1: プロジェクトセットアップ
- [x] KMP プロジェクト作成
- [x] Gradle 設定（version catalog）
- [x] Compose Multiplatform 設定
- [x] Koin DI 設定
- [x] iOS プロジェクト設定
- [x] ONNX Runtime 依存追加
- [x] RNNoise ONNX モデル配置

### Phase 2: コア音声録音（コード実装済み）
- [x] Android AudioRecorder 実装（AudioRecord API）
- [x] iOS AudioRecorder 実装（AVAudioEngine）
- [x] AudioRepository インターフェース作成
- [x] 録音状態管理
- [x] 振幅データフロー（波形表示用）
- [x] ファイルストレージ抽象化

### Phase 3: ノイズ除去（コード実装済み）
- [x] ONNX Runtime Android 統合
- [x] Android NoiseReducer 実装
- [x] iOS NoiseReducer 実装（スタブ）

### Phase 4: 音声再生（コード実装済み）
- [x] Android AudioPlayer 実装（MediaPlayer）
- [x] iOS AudioPlayer 実装（AVAudioPlayer）
- [x] 再生コントロール（play, pause, seek）

### Phase 5: UI 実装
- [x] テーマ・デザインシステム（V11yTheme）
- [x] Voyager ナビゲーション
- [x] HomeScreen（録音一覧）
- [x] RecordingScreen（波形表示付き）
- [x] PlaybackScreen（再生コントロール）

### ビルド
- [x] Android APK ビルド成功

---

## 未完了・今後の作業

### Phase 2: コア音声録音（実機テスト必要）
- [ ] パーミッション処理の実装・テスト
- [ ] 実機での録音動作確認
- [ ] バックグラウンド録音対応（ForegroundService）

### Phase 3: ノイズ除去（追加作業）
- [ ] ONNX Runtime iOS 統合（CocoaPods）
- [ ] iOS Objective-C ブリッジ作成
- [ ] iOS NoiseReducer 完全実装
- [ ] バッチ処理の進捗表示
- [ ] リアルタイム処理の最適化

### Phase 6: データ永続化・エクスポート
- [ ] 録音メタデータの永続保存（SQLite/Room または DataStore）
- [ ] ファイルエクスポート機能
- [ ] 共有機能（Share Intent）
- [ ] WAV ファイル形式サポート

### Phase 7: テスト・仕上げ
- [ ] 実機テスト（Android/iOS）
- [ ] パフォーマンス最適化
- [ ] メモリリークテスト
- [ ] エラーハンドリング改善
- [ ] アプリアイコン作成

### その他の改善
- [ ] 設定画面（SettingsScreen）の実装
- [ ] 録音品質設定（サンプルレート、ビット深度）
- [ ] ダークモード対応確認
- [ ] 多言語対応（i18n）
- [ ] アクセシビリティ対応
- [ ] ProGuard/R8 設定（リリースビルド最適化）

---

## 技術スタック

| 項目 | 選択 |
|------|------|
| 言語 | Kotlin 2.1.0 |
| UI | Compose Multiplatform 1.7.1 |
| Min Android SDK | API 31 (Android 12) |
| iOS Target | iOS 15+ |
| ノイズ除去 | ONNX Runtime 1.19.2 + RNNoise |
| DI | Koin 4.0.0 |
| ナビゲーション | Voyager 1.1.0-beta02 |
| アーキテクチャ | Clean Architecture + MVVM |

---

## プロジェクト構造

```
v11y/
├── shared/                    # 共有 KMP モジュール
│   └── src/
│       ├── commonMain/        # 共通コード
│       │   └── kotlin/com/voithenticity/shared/
│       │       ├── domain/    # ビジネスロジック
│       │       ├── data/      # リポジトリ・データソース
│       │       └── presentation/  # UI・ScreenModel
│       ├── androidMain/       # Android 実装
│       └── iosMain/           # iOS 実装
├── composeApp/                # Compose Multiplatform アプリ
└── iosApp/                    # iOS ラッパー
```

---

## ビルド方法

```bash
# Android
./gradlew :composeApp:assembleDebug

# iOS（要 Xcode）
cd iosApp && pod install && open iosApp.xcworkspace
```

---

## 参考リンク

- [RNNoise](https://github.com/xiph/rnnoise) - ノイズ除去ライブラリ
- [ONNX Runtime](https://onnxruntime.ai/) - ML 推論エンジン
- [Compose Multiplatform](https://www.jetbrains.com/lp/compose-multiplatform/) - クロスプラットフォーム UI
- [Voyager](https://voyager.adriel.cafe/) - ナビゲーション
