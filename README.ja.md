<div align="center">

# Lucky Casino

Minecraft サーバー（Paper / Purpur）用のカジノ。ワールドに置いた台と、メニュー画面で遊べる

[![build](https://img.shields.io/github/actions/workflow/status/AxAce67/LuckyCasino/ci.yml?branch=main&label=build)](https://github.com/AxAce67/LuckyCasino/actions/workflows/ci.yml) [![license](https://img.shields.io/github/license/AxAce67/LuckyCasino)](LICENSE)<br>
![Minecraft](https://img.shields.io/badge/Minecraft-1.21.8%2B-62B47A) ![server](https://img.shields.io/badge/server-Paper%20%7C%20Purpur-1E88E5) ![Java](https://img.shields.io/badge/Java-21%2B-E76F00)

[English](README.md) | **日本語**

</div>

ワールドに置けるスロット台です。リールが回り、レバーが動きます。同じゲームをチェストのメニューでも遊べます。
賭け金と配当は経済プラグイン（Vault）を通るので、Ballast Economy や EssentialsX などと一緒に使えます。
ブラックジャックとルーレットも作る予定です。

- **ワールドの台**: 表示用エンティティで作るので、Mod は要りません。右クリックで回し、左クリックで賭け金を変えます
- **メニュー**: `/casino` で同じスロットをチェストのメニューで開けます
- **絵柄**: プラグインが自分でリソースパックを配ります。パックを断った人も、普通のアイテムの見た目で遊べます
- **公平で透明**: 結果は回した瞬間に決まります。`/casino odds` で正確な還元率と、配当ごとの確率がわかります
- **自由に変えられる**: リール、配当、賭け金、絵柄はすべて設定で変えられます
- **お金の扱いが安全**: 賭け金を先に引き、最後に配当を払います。回転中にログアウトしたり再起動したりしても、その場で精算します
- 英語と日本語（プレイヤーごと）

ゲーム内のお金だけで遊ぶものです。チップや回転を現実のお金で売ると、Minecraft の利用規約（EULA）に反します。

## 必要なもの

- Paper 1.21.8 以上、または Purpur などのフォーク。1.21.8 でボットを使って確かめています。Spigot と Folia には対応していません。
- Java 21 以上
- Vault か VaultUnlocked と、経済プラグイン

## はじめかた

1. `LuckyCasino.jar` を `plugins/` に入れて、サーバーを起動します。
2. プレイヤーが絵柄をダウンロードできるよう、ポート 8174（TCP）を開けます。または `pack.url` を設定します（下を参照）。
3. 床を見て `/casino place slot` を実行します。台はあなたの方を向いて置かれます。

## コマンド

| コマンド | 内容 | 権限 |
|---|---|---|
| `/casino` | スロットをメニューで開く | `luckycasino.menu` |
| `/casino odds` | 還元率、配当ごとの確率、これまでの合計 | `luckycasino.play` |
| `/casino place slot` | 見ているブロックの上に台を置く | `luckycasino.admin` |
| `/casino remove` | 見ている台を取り除く | `luckycasino.admin` |
| `/casino reload` | config.yml を読み込み直す | `luckycasino.admin` |

`luckycasino.play`（初期設定: 全員）があると台で遊べます。

## 確率

初期設定のリールでは、還元率は 95.8%、何かが当たる確率は 18.1% です。ジャックポット（7 が 3 つ、賭け金の 250 倍）は
9,680 回に 1 回です。`config.yml` の `slot.reels` と `slot.pays` を変えると、`/casino odds` に新しい数字が出ます。
リールの止まり方をすべて数え上げて計算しています。

## リソースパック

プラグインは `plugins/LuckyCasino/pack/` から `plugins/LuckyCasino/luckycasino.zip` を作り、参加したプレイヤーに配ります。

- 絵柄は custom_model_data を使って普通のアイテム（スイートベリー、金インゴットなど）に重ねて描きます。そのため、
  ほかのリソースパックはそのまま使えます。ただし、同じアイテムの見た目を変えるパックとはぶつかります。
- 絵柄を変えるには、`plugins/LuckyCasino/pack/assets/luckycasino/textures/item/` の PNG を差し替えて `/casino reload` します。
- Velocity や BungeeCord の後ろにある場合や、自分の Web サーバーから配りたい場合は、`luckycasino.zip` をアップロードして `pack.url` を設定します。

## ビルド

```sh
./gradlew build
```

jar は `paper/build/libs/LuckyCasino-<version>.jar` にできます。`e2e/` にはボットのテストがあります。

## ライセンス

MIT
