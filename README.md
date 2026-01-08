# v11y

Kotlin Multiplatform 音声録音アプリ - ノイズ除去機能付き（voithenticity の略）

## 機能

- 音声録音 (48kHz/16bit/mono PCM)
- RNNoise による AI ノイズ除去
- 録音の再生・管理
- Android / iOS 両対応

## 技術スタック

- **Kotlin Multiplatform** - クロスプラットフォーム開発
- **Compose Multiplatform** - 共有 UI
- **ONNX Runtime** - ML 推論エンジン
- **RNNoise** - ノイズ除去モデル
- **Koin** - 依存性注入
- **Voyager** - ナビゲーション

## セットアップ

### 前提条件

- JDK 17+
- Android Studio（Android 開発用）
- Xcode 15+（iOS 開発用）

### RNNoise モデルの準備

1. RNNoise ONNX モデルを取得:
   ```bash
   # オプション 1: 事前学習済みモデルをダウンロード
   # https://github.com/GregorR/rnnoise-models から取得

   # オプション 2: 自分でトレーニング・変換
   # https://github.com/xiph/rnnoise を参照
   ```

2. モデルを配置:
   - Android: `composeApp/src/androidMain/assets/models/rnnoise.onnx`
   - iOS: Xcode プロジェクトの Resources に追加

### ビルド

```bash
# Android
./gradlew :composeApp:assembleDebug

# iOS
cd iosApp
pod install
open iosApp.xcworkspace
```

## プロジェクト構造

```
voithenticity/
├── shared/                    # 共有 KMP モジュール
│   └── src/
│       ├── commonMain/        # 共通コード
│       ├── androidMain/       # Android 実装
│       └── iosMain/           # iOS 実装
├── composeApp/                # Compose Multiplatform アプリ
└── iosApp/                    # iOS ラッパー
```

## アーキテクチャ

- **Clean Architecture** + **MVVM**
- Domain Layer: ビジネスロジック
- Data Layer: リポジトリ・データソース
- Presentation Layer: UI・ScreenModel

## ライセンス

MIT License
