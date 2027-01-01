<div align="center">

<img src=".github/icon.png" width="96" height="96" alt="">

# Lucky Casino

スロットやルーレットなど、カジノのゲーム 10 種を追加する（Minecraft プラグイン、Paper / Purpur）

[![build](https://img.shields.io/github/actions/workflow/status/AxAce67/LuckyCasino/ci.yml?branch=main&label=build)](https://github.com/AxAce67/LuckyCasino/actions/workflows/ci.yml) [![release](https://img.shields.io/github/v/release/AxAce67/LuckyCasino?include_prereleases&label=release)](https://github.com/AxAce67/LuckyCasino/releases) [![license](https://img.shields.io/github/license/AxAce67/LuckyCasino)](LICENSE)<br>
![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1%E2%80%9326.3-62B47A) ![server](https://img.shields.io/badge/server-Paper%20%7C%20Purpur-1E88E5) ![Java](https://img.shields.io/badge/Java-21%2B-E76F00)

[English](README.md) | **日本語**

</div>

ダウンロード: [CraftShelf](https://shelf.aki.sh/p/lucky-casino) · [GitHub Releases](https://github.com/AxAce67/LuckyCasino/releases)

サーバーにスロット台やルーレット卓を置いて、ゲーム内のお金で遊べます。台がなくても、`/casino` から全 10 種類のゲームを選べます。プレイヤー側に Mod は要りません。

<img src="docs/images/roulette-ja.webp" width="100%" alt="ルーレットのホイールを回る玉">

## できること

- 競馬では、卓の前にいる人もメニューを開いた人も同じレースに参加できます
- 台の 3D モデルと絵は、プラグインがリソースパックで配ります。断った人は、ブロックで作った台で遊べます
- 結果は「勝ち +¥3,000 | あなた 20・ディーラー 18」のように、所持金がいくら増減したかを表示します
- スロットを回すたびにジャックポットが積み上がり、7 が 3 つそろうと当たります
- 今週勝った人のランキングを、ワールドのボードに出せます。大勝ちしたときは、チャットと Discord で知らせます
- たくさん遊ぶと VIP ランクが上がり、1 週間に負けた分の一部が戻ります
- 1 日の賭け金と負けの上限を決められます。プレイヤーが自分で上限を決めたり、しばらく休んだりもできます
- 還元率と当たる確率は `/casino odds` で見られます。確率も配当も設定で変えられます

## はじめ方

1. Vault または VaultUnlocked と、Ballast Economy などの経済プラグインを入れます。
2. `LuckyCasino.jar` を `plugins/` に入れてサーバーを起動します。
3. 台の絵を配るために、ポート 8174（TCP）を開けます。開けられないときは、`luckycasino.zip` を自分の Web サーバーに置き、設定の `pack.url` にその URL を書きます。
4. 床を見て `/casino place slot` のように打つと、台がこちらを向いて置かれます。

## ゲームを選ぶ

ゲーム名から該当する台に移動し、見出しを開くと操作手順と実演 GIF が見られます。

| ゲーム | 設置コマンド | 遊び方 |
|---|---|---|
| [スロット](#play-slot) | `/casino place slot` | 右クリックで回し、左クリックで賭け金を変える |
| [ブラックジャック](#play-blackjack) | `/casino place blackjack` | 3 席。右クリックでヒット、左クリックでスタンド。ダブルとスプリットも可能 |
| [ルーレット](#play-roulette) | `/casino place roulette` | 0 が 1 つのヨーロッパ式。同じ卓の全員で玉の行方を見守る |
| [バカラ](#play-baccarat) | `/casino place baccarat` | プレイヤー、バンカー、引き分け、どちらかのペアに賭ける |
| [シックボー](#play-sicbo) | `/casino place sicbo` | サイコロ 3 つ。大小や合計など 52 種類の賭け |
| [ビッグシックス](#play-bigsix) | `/casino place bigsix` | 54 マスのホイール。1〜20 倍と、40 倍のマスが 2 つ |
| [カジノホールデム](#play-holdem) | `/casino place holdem` | ディーラーと 1 対 1。場の 3 枚を見てから、続けるか降りるかを決める |
| [クラップス](#play-craps) | `/casino place craps` | サイコロ 2 つ。両端に同じ盤がある長い卓 |
| [競馬](#play-race) | `/casino place race` | 5 頭のうち 1 着になる馬を選ぶ。配当は 2〜7 倍 |
| [キノ](#play-keno) | `/casino place keno` | 80 個の数字から 1〜10 個を選び、20 個が抽選される |

## 卓での遊び方

### 賭け金の選び方

賭け金は、すべてのゲームで共通です。決め方は 3 つあります。

- 卓でしゃがんで右クリックするか `/casino bet` と打つと、メニューが開きます。チップ（初期設定では ¥100〜¥100,000）を選ぶか、
  ＋と－のボタンで ¥100、¥1,000、¥10,000 ずつ変えます。
- `/casino bet 1200` のように、額を直接打ちます。
- 卓で左クリックすると、チップが 1 段ずつ切り替わります。

1 回に賭けられる額に上限はありません。上限を付けるには、設定で各ゲームの `max-bet` を決めます。チップの額とボタンで変わる額は、
`chips` と `bet-step` で変えられます。

ルーレットなど全員で遊ぶ卓では、チップのメニューから賭け表も開けます。

### 勝ち負けの表示

賭け金は、チップを置いたときに所持金から引かれます。結果に出るのは、賭ける前と比べて所持金がいくら変わったかです。

- ¥3,000 を賭けて 2 倍で勝つと、¥6,000 が戻るので「勝ち +¥3,000」と出ます。
- 負けると「負け -¥3,000」と出ます。このとき、もう一度引かれることはありません。
- 引き分けなら、賭け金がそのまま戻ります。

<a id="play-slot"></a>

<details>
<summary><strong>スロット</strong> · <code>/casino place slot</code></summary>

![リールが順番に止まるスロット台](docs/images/slot-ja.gif)

左クリックで賭け金を選び、右クリックでリールを回します。画面下で結果と残高を確認できます。

</details>

<a id="play-blackjack"></a>

<details>
<summary><strong>ブラックジャック</strong> · <code>/casino place blackjack</code></summary>

![ディーラーがカードを配る様子](docs/images/blackjack-ja.gif)

席ごとに、フェルトの上にチップを置くマスがあります。ディーラー横のカードの箱（シュー）で配ります。

1. 空いている席のマスを右クリックすると、チップを置いて座ります。自分のチップをもう一度右クリックすると 1 枚足せます。
2. 準備ができたらカードの箱を右クリックします（上に「右クリックで配る」と出ます）。座った全員が準備完了になるか、受付時間が終わるとカードが配られます。
3. 自分の番では、自分のマスを右クリックでヒット、左クリックでスタンドです。チャットのボタン（ヒット、スタンド、ダブル、スプリット）も使えます。
4. 席を離れたり、時間内に動かなかったりするとスタンドになります。配られる前なら、自分のチップを左クリックすると賭け金が戻って席を立ちます。

</details>

<a id="play-roulette"></a>

<details>
<summary><strong>ルーレット</strong> · <code>/casino place roulette</code></summary>

![ルーレットのホイールを回る玉](docs/images/roulette-ja.gif)

1. 盤のマスを右クリックするとチップを置きます。左クリックでそのマスの自分のチップを戻します。
2. ホイールを左クリックするとチップの額を変えます。右クリックすると盤全体をメニューで開きます（メニューで置いた分も卓の賭けになります）。
3. 最初のチップが置かれてから 20 秒か、賭けた全員がホイールを右クリックすると回ります。玉が落ちたら当たった人に払います。

</details>

<a id="play-baccarat"></a>

<details>
<summary><strong>バカラ</strong> · <code>/casino place baccarat</code></summary>

![プレイヤーとバンカーに配られるカード](docs/images/baccarat-ja.gif)

盤のマスを右クリックしてチップを置き、取り消すときは同じマスを左クリックします。カードの箱を左クリックするとチップの額を変えられます。

賭けた全員がカードの箱を右クリックするか、受付時間が終わると勝負が始まります。賭ける前に右クリックすると盤全体をメニューで開けます。開始前に卓から 5 ブロックを超えて離れると、チップが戻ります。

</details>

<a id="play-sicbo"></a>

<details>
<summary><strong>シックボー</strong> · <code>/casino place sicbo</code></summary>

![シェイカーと 3 個のサイコロ](docs/images/sicbo-ja.gif)

盤のマスを右クリックしてチップを置き、取り消すときは同じマスを左クリックします。シェイカーを左クリックするとチップの額を変えられます。

賭けた全員がシェイカーを右クリックするか、受付時間が終わると勝負が始まります。賭ける前に右クリックすると盤全体をメニューで開けます。開始前に卓から 5 ブロックを超えて離れると、チップが戻ります。

</details>

<a id="play-bigsix"></a>

<details>
<summary><strong>ビッグシックス</strong> · <code>/casino place bigsix</code></summary>

![回転する 54 マスのホイール](docs/images/bigsix-ja.gif)

盤のマスを右クリックしてチップを置き、取り消すときは同じマスを左クリックします。ホイールを左クリックするとチップの額を変えられます。

賭けた全員がホイールを右クリックするか、受付時間が終わると勝負が始まります。賭ける前に右クリックすると盤全体をメニューで開けます。開始前に卓から 5 ブロックを超えて離れると、チップが戻ります。

</details>

<a id="play-holdem"></a>

<details>
<summary><strong>カジノホールデム</strong> · <code>/casino place holdem</code></summary>

![ディーラーと対戦するホールデム](docs/images/holdem-ja.gif)

1 人ずつディーラーと勝負します。

1. ANTE を右クリックでチップを置き、もう一度右クリックで足します。左クリックでアンティを戻します。
2. 「配る」ボタンを右クリックするか、時間を待つとカードが配られます。
3. フロップのあと、CALL を右クリックするとアンティの 2 倍を賭けて残りの 2 枚を見ます。ANTE を右クリックすると降ります（フォールド）。
4. 時間切れや卓を離れるとフォールドになります。サーバーが勝負を止めた場合は、アンティが戻ります。

</details>

<a id="play-craps"></a>

<details>
<summary><strong>クラップス</strong> · <code>/casino place craps</code></summary>

![卓の上を転がるサイコロ](docs/images/craps-ja.gif)

盤を右クリックして賭け、ダイスボウルを右クリックして振ります。卓の両端に同じ盤があり、チップは賭けた側に置かれます。

- **パス、ドントパス**: 最初の 1 投（カムアウトロール）の前に賭けます。このとき、盤のパックは OFF です。
- **カム、ドントカム**: ポイントが決まってから賭けます。カムの賭けは、次に出た数字の枠へ移ります。
- **オッズ**: ポイントが決まったあと、自分のパスかドントパスをもう一度右クリックすると置けます。本来の確率どおりに払われます。
  賭けられるのは元の賭けの 3 倍（4 と 10）、4 倍（5 と 9）、5 倍（6 と 8）まで、ドントパスは 6 倍までです。
- **プレイス**: カムアウトロールの間は、勝ち負けの対象になりません。

ポイントが決まったパスとカムは、取り消せません。他の賭けは取り消せます。盤に残した賭けは次の 1 投に持ち越し、卓を離れても
そのまま続きます。

</details>

<a id="play-race"></a>

<details>
<summary><strong>競馬</strong> · <code>/casino place race</code></summary>

![卓の上のコースを走る 5 頭の馬](docs/images/race-ja.gif)

全員が同じレースに賭けます。馬にチップを置き、ベルを鳴らすか、時間を待つと走り出します。メニューでも同じレースを見られます。

</details>

<a id="play-keno"></a>

<details>
<summary><strong>キノ</strong> · <code>/casino place keno</code></summary>

![抽選した番号が点灯するキノの盤](docs/images/keno-ja.gif)

キノの台（`/casino place keno`）か、`/casino keno` のメニューで遊びます。台では次のように進めます。

1. ボードの数字をクリックして選びます。選んだ数字は自分にだけ見えます。
2. BET で賭け金を変えます。右クリックで増え、左クリックで減ります。
3. DRAW を押すと 20 個の数字が抽選され、ボードで光ります。当たった数字は金色になります。

自分で選ばないときは、QUICK PICK を右クリックすると自動で選びます。左クリックすると、選ぶ個数が 1〜10 で変わります。CLEAR で選び直せます。

</details>

## コマンドと権限

| コマンド | 内容 | 権限 |
|---|---|---|
| `/casino` | メインメニュー | `luckycasino.menu` |
| `/casino slot` | スロットをメニューで開く | `luckycasino.menu` |
| `/casino blackjack` | ブラックジャックをメニューで開く | `luckycasino.menu` |
| `/casino roulette` | ルーレットをメニューで 1 人で遊ぶ | `luckycasino.menu` |
| `/casino baccarat`、`sicbo`、`bigsix`、`holdem`、`craps`、`race`、`keno` | 他のゲームをメニューで開く | `luckycasino.menu` |
| `/casino bet [金額]` | 賭け金を選ぶ。全ゲーム共通（金額なしでチップのメニュー） | `luckycasino.play` |
| `/casino odds` | 還元率、配当ごとの確率、これまでの合計 | `luckycasino.play` |
| `/casino top [week\|all\|best]` | ランキング | `luckycasino.play` |
| `/casino stats [プレイヤー]` | 自分の戦績（今週、全期間、VIP ランク、ゲーム別）。他の人を見るには `luckycasino.stats.others` が必要 | `luckycasino.play` |
| `/casino vip [claim]` | VIP ランク、次のランクまでの額、受け取れる還元。`claim` で受け取る | `luckycasino.play` |
| `/casino limit <額\|off>` | 自分の 1 日の負けの上限。下げるとすぐに、上げると翌日から効く | `luckycasino.play` |
| `/casino pause <時間>` | しばらく賭けられなくする。取り消せない | `luckycasino.play` |
| `/casino place <ゲーム>` | 見ているブロックの上に台か卓を置く | `luckycasino.admin` |
| `/casino remove` | 見ている台か卓を取り除く | `luckycasino.admin` |
| `/casino log <プレイヤー> [件数]` | プレイの記録から、その人の最近の勝負を見る（直近 14 日） | `luckycasino.admin` |
| `/casino reload` | config.yml を再読み込みする | `luckycasino.admin` |

`luckycasino.play`（初期設定: 全員）があると台や卓で遊べます。

## 設定

`plugins/LuckyCasino/config.yml` で、リール、配当、ルール、賭け金などを変え、`/casino reload` で反映します。よく変えるものは次のとおりです。

| 項目 | 内容 |
|---|---|
| `language` | 卓の案内、ボード、Discord など、全員が同じものを見る表示の言語。`auto`（サーバーの言語）、`en`、`ja` |
| `slot.progressive` | ジャックポットに積み立てる割合と、最初の額 |
| `limits.daily-bet`、`limits.daily-loss` | 1 人が 1 日に賭けられる額と、負けられる額。`0` で上限なし |
| `limits.self` | `false` にすると、`/casino limit` と `/casino pause` を使えなくする |
| `vip.ranks` | VIP ランク。必要な額の少ない順に並べる |
| `announce.min-win`、`announce.multiplier` | 全員に知らせる勝ちの大きさ |
| `announce.discord-webhook` | 大勝ち、ジャックポット、VIP ランクアップを送る Discord の Webhook の URL |
| `log.enabled`、`log.keep-days` | 勝負の記録を残すかと、残す日数。場所は `plugins/LuckyCasino/logs/<日付>.csv` |

- ジャックポットは、一番大きいチップ以上の賭け金で当てると全額を受け取れます。それより少ないときは、賭け金に応じた額になります。
- VIP ランクの `rebate` は、1 週間に負け越した額のうち、翌週に戻す割合です。一度上がったランクは下がりません。
- 還元が保留されたら、`stats.yml` の該当プレイヤーの `vip-pending` に残った週と金額を経済プラグインの台帳と照合してください。自動再送はありません。手動で修正する場合は、先にサーバーを停止し、ファイルをバックアップしてください。
- 1 日の上限に数えるのは、終わった勝負だけです。返金は数えません。

### ボード

どちらも横 4 ブロックです。

- `/casino place top`: ランキング。右クリックで今週の順位、左クリックで最大の勝ちをチャットに出します。
- `/casino place vip`: VIP。賭けた合計の多い人と、ランクごとに必要な額、戻る割合、人数を出します。

## 確率

初期設定のリールでは、還元率は 95.8%、何かが当たる確率は 18.1% です。ジャックポット（7 が 3 つ、賭け金の 250 倍）は
9,680 回に 1 回です。`config.yml` の `slot.reels` と `slot.pays` を変えると、`/casino odds` に新しい数字が出ます。
数字は、リールの止まり方をすべて数えて計算しています。

ブラックジャックは初期設定のルール（6 デッキ、ディーラーはソフト 17 で止まる、ブラックジャックは 3:2、スプリット後の
ダブルあり）なら、最善の手を打ち続けたときのハウスエッジ（店の取り分）は約 0.4% です。ルールを変えたときの値は `/casino odds` に出ます。

ルーレットのハウスエッジは、どこに賭けても 2.7% です。

| ゲーム | ハウスエッジ |
|---|---|
| バカラ（8 デッキ） | バンカー 1.06%、プレイヤー 1.24%、タイ 14.4%、ペア 10.4% |
| シックボー | 大・小 2.78%、他の賭け 7.9% から 19% |
| ビッグシックス | 1: 11.1%、2: 16.7%、5: 22.2%、10: 18.5%、20: 22.2%、ジョーカーとロゴ 24.1% |
| カジノホールデム | アンティの約 2.2% |
| クラップス | パスとカム 1.41%、ドントパスとドントカム 1.36%、オッズ 0%、フィールド 2.78%、プレイス 6・8 が 1.52%、5・9 が 4.00%、4・10 が 6.67%、ビッグ 6・8 が 9.09%、ハードウェイ 9.09% から 11.1%、1 回勝負の賭け 11.1% から 16.7% |
| 競馬 | どの馬も 7.0% |
| キノ | 選ぶ数によって約 10% から 12% |

プログレッシブジャックポットの分はスロットの還元率に上乗せされます。積み立てたお金は、すべて当てた人に払われます。

## リソースパック

プラグインは `plugins/LuckyCasino/pack/` から `plugins/LuckyCasino/luckycasino.zip` を作り、参加したプレイヤーに配ります。

- 絵柄は custom_model_data を使って普通のアイテム（スイートベリー、金インゴットなど）に重ねて描きます。そのため、
  他のリソースパックはそのまま使えます。ただし、同じアイテムの見た目を変えるパックとはぶつかります。
- 絵柄を変えるには、`plugins/LuckyCasino/pack/assets/luckycasino/textures/item/` の PNG を差し替えて `/casino reload` します。
- Velocity や BungeeCord の後ろにある場合や、自分の Web サーバーから配りたい場合は、`luckycasino.zip` をアップロードして `pack.url` を設定します。

## PlaceholderAPI

PlaceholderAPI を入れると、次のプレースホルダーが使えます。末尾に `_raw` を付けると数字だけになります。

| プレースホルダー | 値 |
|---|---|
| `%luckycasino_jackpot%` | ジャックポットのプール |
| `%luckycasino_week_net%`、`%luckycasino_all_net%` | 今週または累計の、勝ち額から賭け金を引いた額 |
| `%luckycasino_best%` | 1 回の最大の勝ち |
| `%luckycasino_plays%`、`%luckycasino_week_plays%` | 遊んだ回数 |
| `%luckycasino_today_bet%`、`%luckycasino_today_lost%`、`%luckycasino_limit%` | 今日の賭け金と負け、自分の上限 |
| `%luckycasino_top_<week\|all\|best>_<1-10>_<name\|amount>%` | ランキング |
| `%luckycasino_vip%`、`%luckycasino_vip_plain%`、`%luckycasino_vip_id%` | VIP ランク（色付き、色なし、ID） |
| `%luckycasino_vip_next%`、`%luckycasino_rebate%` | 次のランクまでに賭ける額、受け取れる還元 |

## 動作環境

- Paper 1.21.1〜26.3、または Purpur などの派生版。Spigot と Folia では動きません
- Java 21 以降
- Vault か VaultUnlocked と、経済プラグイン
- メッセージは日本語と英語。プレイヤーごとに切り替わります
- サーバーのバージョンや人数などの統計を、匿名で [bStats](https://bstats.org) に送ります。止めるには `plugins/bStats/config.yml` で `enabled: false` にします
- 新しい版があるかを、1 日 2 回 [CraftShelf](https://shelf.aki.sh) に問い合わせます。送るのは、このプラグインと Minecraft のバージョンだけです。止めるには `config.yml` で `update-check: false` にします

ゲーム内専用です。現金や換金できる通貨でのプレイ、景品や獲得分の換金には使わないでください。

## ビルド

```sh
./gradlew build
```

jar は `paper/build/libs/LuckyCasino-<version>.jar` にできます。`e2e/` にはボットのテストがあり、CI が新しい Paper
サーバーで全部を回します（`e2e/ci.sh`）。

## ライセンス

[MIT](LICENSE)
