<div align="center">

# Lucky Casino

Minecraft サーバー（Paper / Purpur）用のカジノ。スロット、ブラックジャック、ルーレットを、ワールドに置いた台と卓、メニュー画面で遊べる

[![build](https://img.shields.io/github/actions/workflow/status/AxAce67/LuckyCasino/ci.yml?branch=main&label=build)](https://github.com/AxAce67/LuckyCasino/actions/workflows/ci.yml) [![license](https://img.shields.io/github/license/AxAce67/LuckyCasino)](LICENSE)<br>
![Minecraft](https://img.shields.io/badge/Minecraft-1.21.8%2B-62B47A) ![server](https://img.shields.io/badge/server-Paper%20%7C%20Purpur-1E88E5) ![Java](https://img.shields.io/badge/Java-21%2B-E76F00)

[English](README.md) | **日本語**

</div>

ワールドに置けるスロット台とブラックジャックの卓です。リールが回ってレバーが動き、カードは山札から配られます。
同じゲームをチェストのメニューでも遊べます。賭け金と配当は経済プラグイン（Vault）を通るので、Ballast Economy や
EssentialsX などと一緒に使えます。次はルーレットを作る予定です。

- **スロット**: 台を右クリックで回し、左クリックで賭け金を変えます
- **ブラックジャック**: 1 卓に 3 席。ヒット、スタンド、ダブル、スプリットができます。ディーラーはソフト 17 で止まり、ブラックジャックは 3:2 で払います（どれも設定で変えられます）
- **ルーレット**: ヨーロッパ式（0 が 1 つ）。数字 1 つへの賭けと外側の賭けができ、卓の全員が同じ回転に賭けます
- **メニュー**: `/casino slot`、`/casino blackjack`、`/casino roulette` で、同じゲームをチェストのメニューで開けます
- **Mod は不要**: 台や卓は表示用エンティティで作っています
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
3. 床を見て `/casino place slot`、`/casino place blackjack`、`/casino place roulette` のどれか を実行します。あなたの方を向いて置かれます。

## コマンド

| コマンド | 内容 | 権限 |
|---|---|---|
| `/casino slot` | スロットをメニューで開く | `luckycasino.menu` |
| `/casino blackjack` | ブラックジャックをメニューで開く | `luckycasino.menu` |
| `/casino roulette` | ルーレットをメニューで 1 人で遊ぶ | `luckycasino.menu` |
| `/casino odds` | 還元率、配当ごとの確率、これまでの合計 | `luckycasino.play` |
| `/casino place <slot\|blackjack\|roulette>` | 見ているブロックの上に台か卓を置く | `luckycasino.admin` |
| `/casino remove` | 見ている台か卓を取り除く | `luckycasino.admin` |
| `/casino reload` | config.yml を読み込み直す | `luckycasino.admin` |

`luckycasino.play`（初期設定: 全員）があると台や卓で遊べます。

## 確率

初期設定のリールでは、還元率は 95.8%、何かが当たる確率は 18.1% です。ジャックポット（7 が 3 つ、賭け金の 250 倍）は
9,680 回に 1 回です。`config.yml` の `slot.reels` と `slot.pays` を変えると、`/casino odds` に新しい数字が出ます。
リールの止まり方をすべて数え上げて計算しています。

ブラックジャックは初期設定のルール（6 デッキ、ディーラーはソフト 17 で止まる、ブラックジャックは 3:2、スプリット後の
ダブルあり）で、最善の戦略で遊ぶ人に対するハウスエッジが約 0.4% です。`/casino odds` で、設定したルールの値を測って出します。

ルーレットは、どこに賭けても 37 賭けるごとに 36 戻ります。ハウスエッジは 2.7% です。

## リソースパック

プラグインは `plugins/LuckyCasino/pack/` から `plugins/LuckyCasino/luckycasino.zip` を作り、参加したプレイヤーに配ります。

- 絵柄は custom_model_data を使って普通のアイテム（スイートベリー、金インゴットなど）に重ねて描きます。そのため、
  ほかのリソースパックはそのまま使えます。ただし、同じアイテムの見た目を変えるパックとはぶつかります。
- 絵柄を変えるには、`plugins/LuckyCasino/pack/assets/luckycasino/textures/item/` の PNG を差し替えて `/casino reload` します。
- Velocity や BungeeCord の後ろにある場合や、自分の Web サーバーから配りたい場合は、`luckycasino.zip` をアップロードして `pack.url` を設定します。

## 卓でのブラックジャック

席ごとに、フェルトの上に賭けの円があります。操作はこの円をクリックします。

1. 円を右クリックすると、今の賭け金で座ります（座る前に円を左クリックすると賭け金を変えられます）。
2. 賭けの受付時間が終わるか、座った全員が自分の円をもう一度右クリックすると、カードが配られます。
3. 自分の番では、円を右クリックでヒット、左クリックでスタンドです。チャットのボタン（ヒット、スタンド、ダブル、スプリット）も使えます。
4. 席を離れたり、時間内に動かなかったりするとスタンドになります。配られる前なら、円を左クリックすると賭け金が戻って席を離れます。

## 卓でのルーレット

1. 盤のマスを右クリックするとチップを置きます。左クリックでそのマスの自分のチップを戻します。
2. ホイールを左クリックするとチップの額を変えます。右クリックすると盤全体をメニューで開きます（メニューで置いた分も卓の賭けになります）。
3. 最初のチップが置かれてから 20 秒でホイールが回ります。玉が落ちたら当たった人に払います。

## ビルド

```sh
./gradlew build
```

jar は `paper/build/libs/LuckyCasino-<version>.jar` にできます。`e2e/` にはボットのテストがあります。

## ライセンス

MIT
