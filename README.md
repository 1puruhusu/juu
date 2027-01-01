# Juu Weapons（兵器MOD）

Minecraft 1.20.1 / Forge 47.4.28。地形MODとは独立して動き、後で統合します。

## 操作
| 操作 | 内容 |
|---|---|
| 左クリック | 自動で構えて射撃（走行は止まる） |
| 右クリック長押し | 照準 |
| R | 装填（弾切れで撃っても装填） |
| B | 連射 / 単発 |

クリエイティブの「兵器」タブに小銃と弾があります。サバイバルでは作業台で作れます。

## 撃ったときの反応
銃声・閃光・反動は引き金と同時に出ます。命中は白、頭部命中は黄、撃破は赤の印で知らせます（撃破は無音）。
銃声は [The Free Firearm Sound Library](https://opengameart.org/content/the-free-firearm-sound-library)（CC0）の録音、ほかの効果音は `tools/gen_assets.py` の合成音です（要 numpy と ffmpeg）。

## カメラの演出
横移動や振り向きで画面が傾き、前進・落下で少し前後に傾き、着地で沈みます。覗いている間は傾き（ロール）だけにするので、狙いはずれません。
`config/juu-client.toml` の `cameraMotion`（オン/オフ）と `cameraStrength`（強さ 0〜2）で変えられます。

## 小銃モデル
`tools/build_rifle.py` が Blender(`pip install bpy`)でメッシュを作り、角の擦れと影をテクスチャに焼き込みます。

## 銃の一覧

小銃・短機関銃（連射が速い）・狙撃銃（右クリックでスコープ）・散弾銃（8粒、一発ずつ装填、撃つと途中で中断）。
性能は `GunType.java`。銃声のうち短機関銃と狙撃銃は、手持ちの録音を加工した仮の音です。

## 映像効果\n\n薬莢、銃口と銃身の煙、火の粉、材質ごとの着弾（土煙・破片・火花・水しぶき）、弾痕、閃光の照り返し。\n`config/juu-client.toml` の `effects = false` で切れます。\n\n## パルクール

| 動作 | 操作 |
|---|---|
| 緊急回避 | 方向キー（前後左右）を素早く2回押す |
| 乗り越え・よじ登り | 段差へ走る／空中でジャンプと前を押し続ける |
| 壁蹴り | 空中で壁に触れてジャンプ |

`config/juu-client.toml` の `parkour = false` で切れます。

## ビルド
GitHub に push すると Actions がビルドし、Artifacts の `mod-jar` に jar が出ます。
手元では JDK 17 と Gradle 8.1.1 で `gradle build`。

## 数値
装弾30発 / 600発毎分 / 装填2秒 / 威力6（頭部1.8倍） / 弾速600ブロック毎秒 / 重力と空気抵抗あり

## 統合するとき
コードは `com.puruhusu.juu`、リソースは `assets/juu` と `data/juu` にまとまっています。
