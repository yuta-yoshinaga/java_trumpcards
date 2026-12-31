# Java_TrumpCards

[![CI](https://github.com/yuta-yoshinaga/java_trumpcards/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/yuta-yoshinaga/java_trumpcards/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/yuta-yoshinaga/java_trumpcards)](https://github.com/yuta-yoshinaga/java_trumpcards/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

ブラウザとコマンドラインで遊べるブラックジャックです。ルールの判定とディーラーの動きは Java で書いています。

**[遊んでみる](https://java-trumpcards.onrender.com/)**（しばらくアクセスがないとサーバーが止まるため、最初の表示に時間がかかることがあります。止まると途中の対局は消え、新しく配り直します）

<img src="docs/images/board.png" alt="対局が終わった画面" width="360">

## 遊び方

- **ヒット**: カードを 1 枚引きます。22 以上になると負けです。
- **スタンド**: 引くのをやめて勝負します。ディーラーは 17 以上になるまで引きます。
- **リセット**: 新しく配ります。
- 21 どうしなら、最初の 2 枚で 21 になったほうが勝ちます。

ブラウザ版では、17 種類のテーマを選べます。

## 動かし方

Docker が必要です。Java や Maven を入れる必要はありません。

```sh
git clone https://github.com/yuta-yoshinaga/java_trumpcards.git
cd java_trumpcards
```

ブラウザ版は、次のコマンドで動かして <http://localhost:8080/> を開きます。

```sh
docker build -t java_trumpcards .
docker run --rm -p 8080:8080 java_trumpcards
```

コマンドライン版は、次のコマンドで動かします。

```sh
scripts/mvn.sh compile
docker run --rm -it -v "$PWD/target/classes:/app:ro" eclipse-temurin:25-jdk java -cp /app jp.gr.java_conf.yuta_yoshinaga.java_trumpcards.BlackJackMain
```

## 仕組み

ブラウザは、押したボタンを `POST /FrontController` でサーバーに送り、サーバーは対局の状態を JSON で返します。勝負がつくまで、ディーラーの伏せ札はブラウザに送りません。Java 25 で書いたサーブレットを、Tomcat 10.1 で動かしています。

クラスの説明は [API ドキュメント](https://yuta-yoshinaga.github.io/java_trumpcards/)にあります。

## 開発

試験は `scripts/test.sh`、まとめての確認は `scripts/check.sh` で実行します。詳しくは [CLAUDE.md](CLAUDE.md) を参照してください。

## ライセンス

[MIT](LICENSE)。カード画像の出どころとライセンスは [WebContent/images/README.md](WebContent/images/README.md) にあります。
