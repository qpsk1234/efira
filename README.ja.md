<div align="center">

<a href="https://efira.app/#gh-light-mode-only"><img src=".github/assets/banner-light.svg" alt="Efira — Your network, in plain sight." width="305"></a><a href="https://efira.app/#gh-dark-mode-only"><img src=".github/assets/banner-dark.svg" alt="Efira — Your network, in plain sight." width="305"></a>

モデムから直接読み取る、Android向けモバイルネットワークモニター。

[efira.app](https://efira.app) &nbsp;·&nbsp; [ダウンロード](https://github.com/reyzzxx/efira/releases/latest) &nbsp;·&nbsp; [ログビューア](viewer) &nbsp;·&nbsp; [更新履歴](CHANGELOG.md) &nbsp;·&nbsp; [English README](README.md)

</div>

> [!NOTE]
> Efiraはベータ版です。一部未完成の部分があり、バグに遭遇することがあります。報告は
> [Issues](https://github.com/reyzzxx/efira/issues) へどうぞ。

## このForkについて

これは [reyzzxx/efira](https://github.com/reyzzxx/efira) の個人Forkで、独自のカスタマイズを
`fix/shannon-nr-dc-scg` ブランチにまとめています。公式ビルドではありません。debug APKはこのForkの
[Releases](https://github.com/qpsk1234/efira/releases) に添付しています（パッケージ `com.efira.app.debug`、
公式アプリと並行インストール可能）。

カスタマイズ内容:

- **Shannon NR-DC**: セカンダリセルグループ（Pixelのn257ミリ波など）を表示。metric 55/42のSCGキャリアを
  MACセットアップフラグでゲートし、PSCell/SCellのBeamとレベルをmetric 49/53から取得。PHYキャリア別
  サマリを4キャリアから8キャリアに拡張。
- **検知フィルター**: SIM/PLMN単位で、バンド・ARFCN範囲・PCIに一致するキャリアを検知。PCell/SCell/
  Neighbour、SIB5、SIB24/SIB4、測定オブジェクトのどれで拾うか選択可能。検知するとログのタイムラインに
  `Detect` フラグが残り（ログ再生時にも再計算されるのでRaw DIAG保存は不要）、ライブログにジャーナル行が
  保存され、任意で通知も出す。滞在中とクールダウン中は再通知を抑制。通知や検知履歴のタップで、
  そのログの検知時刻へ直接飛べる。
- **日本語化**（`values-ja`）と言語設定（システム / English / 日本語）。

## 読み取れるもの

| 条件 | 読み取れる内容 |
|---|---|
| **Root** | Qualcomm、Samsung Exynos、Google Tensor、MediaTekのモデム診断情報 |
| **Shizuku** | Rootなしで、より多くのモデムデータとバンドロック |
| **どちらもなし** | Androidが報告する情報（[NetMonster Core](https://github.com/mroczis/netmonster-core) 経由） |

機能の詳細は [English README](README.md) を参照してください。
