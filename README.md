# Java_TrumpCards

[![CI](https://github.com/yuta-yoshinaga/java_trumpcards/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/yuta-yoshinaga/java_trumpcards/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/yuta-yoshinaga/java_trumpcards)](https://github.com/yuta-yoshinaga/java_trumpcards/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

ブラウザとコマンドラインで遊べるブラックジャックです。ルールの判定とディーラーの動きは Java で書いています。

**[遊んでみる](https://java-trumpcards.onrender.com/)**（しばらくアクセスがないとサーバーが止まるため、最初の表示に時間がかかることがあります。止まると途中の対局とチップが消え、新しく始まります）

<img src="docs/images/board.png" alt="対局が終わった画面" width="360">

## 遊び方

- **ベット**: 10 から 10000 まで、10 単位で賭けます。最初のチップは 1000 です。10 を下回ると、次のラウンドで 1000 に戻ります。
- **ヒット**: カードを 1 枚引きます。22 以上で負けです。
- **スタンド**: 引くのをやめて勝負します。ディーラーは 17 以上になるまで引きます。
- **ダブルダウン**: 賭け金を 2 倍にして、あと 1 枚だけ引きます。
- **スプリット**: 同じ点数の 2 枚を 2 つの手に分け、同じ額をもう一度賭けます。
- **インシュランス**: ディーラーの表のカードが A のとき、賭け金の半分で備えます。ディーラーがブラックジャックなら 2 倍の配当です。
- **サレンダー**: 最初の 2 枚で降り、賭け金の半分が戻ります。
- 21 どうしなら、最初の 2 枚で 21 になったほうが勝ちます。
- ブラックジャックの配当は 3:2 です。

コマンドライン版で使えるのは、ヒット、スタンド、リセットだけです。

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

ブラウザは、押したボタンを `POST /FrontController` でサーバーに送り、サーバーは対局の状態を JSON で返します。勝負がつくまで、ディーラーの伏せ札は JSON に含めません。Java 25 で書いたサーブレットを、Tomcat 11 で動かしています。

クラスの説明は [API ドキュメント](https://yuta-yoshinaga.github.io/java_trumpcards/)にあります。

## 開発

試験は `scripts/test.sh`、まとめての確認は `scripts/check.sh` で実行します。詳しくは [CLAUDE.md](CLAUDE.md) を参照してください。

## ライセンス

[MIT](LICENSE)。カード画像の出どころとライセンスは [WebContent/images/README.md](WebContent/images/README.md) にあります。
