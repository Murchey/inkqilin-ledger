// assets.mjs - 资产管理（二级页，无底部 dock）
import { T, R, RS, C, P, LINE, glass, statusBar, homeBar, icon, iconBadge } from "../tools/kit.mjs";

function topBar(t) {
  var s = [];
  s.push(glass(t, 16, 54, 40, 40, 20, { shadow: false }));
  s.push(icon("back", 26, 64, 20, t.text, 2));
  s.push(T({ x: 195, y: 80, t: "资产管理", s: 15, w: 600, fill: t.text, anchor: "middle" }));
  s.push(glass(t, 334, 54, 40, 40, 20, { shadow: false }));
  s.push(icon("plus", 344, 64, 20, t.text, 2));
  return s.join("");
}

function totalCard(t) {
  var s = [];
  s.push(glass(t, 16, 108, 358, 160, 26, { hero: true, soft: true }));
  s.push(T({ x: 36, y: 138, t: "总资产 · 分币种", s: 11.5, w: 500, fill: t.text2, ls: "0.04em" }));
  s.push(R(258, 124, 96, 24, 12, t.incomeSoft));
  s.push(icon("arrowUp", 265, 130, 12, t.income, 2.4));
  s.push(T({ x: 282, y: 140, t: "3.2%", s: 11, w: 600, fill: t.income, tn: true }));
  s.push(T({ x: 34, y: 180, t: "¥1,284,600.00", s: 29, w: 700, fill: t.text, tn: true, ls: "-0.02em" }));
  s.push(LINE(36, 200, 354, 200, t.lineSoft, 1));
  s.push(T({ x: 36, y: 222, t: "CNY", s: 10.5, fill: t.text3, ls: "0.05em" }));
  s.push(T({ x: 36, y: 244, t: "¥1,268,200.00", s: 14, w: 600, fill: t.text, tn: true }));
  s.push(T({ x: 200, y: 222, t: "USD", s: 10.5, fill: t.text3, ls: "0.05em" }));
  s.push(T({ x: 200, y: 244, t: "$2,300.00", s: 14, w: 600, fill: t.text, tn: true }));
  return s.join("");
}

function distCard(t) {
  var s = [];
  s.push(glass(t, 16, 282, 358, 168, 24));
  s.push(T({ x: 36, y: 310, t: "资产分布", s: 13, w: 600, fill: t.text }));
  s.push(T({ x: 354, y: 310, t: "按当前价值", s: 10.5, fill: t.text3, anchor: "end" }));
  s.push('<defs><clipPath id="stackClip"><rect x="36" y="322" width="318" height="14" rx="7"/></clipPath></defs>');
  var segs = [[0.62, t.brand], [0.18, t.brand2], [0.14, "#8B7CF6"], [0.06, t.isDark ? "rgba(255,255,255,0.22)" : "rgba(18,20,26,0.16)"]];
  var acc = 0, out = [];
  segs.forEach(function (sg) {
    var w = sg[0] * 318;
    out.push(R(36 + acc * 318, 322, w + 1, 14, 0, sg[1]));
    acc += sg[0];
  });
  s.push('<g clip-path="url(#stackClip)">' + out.join("") + '</g>');
  var legend = [["房产", "62%", "¥796,452", t.brand], ["股票基金", "18%", "¥231,228", t.brand2], ["存款理财", "14%", "¥179,844", "#8B7CF6"], ["其他", "6%", "¥77,076", t.isDark ? "rgba(255,255,255,0.22)" : "rgba(18,20,26,0.16)"]];
  legend.forEach(function (lg, i) {
    var col = i % 2, row = i < 2 ? 0 : 1;
    var x = 36 + col * 164, y = 366 + row * 44;
    s.push(C(x + 3, y - 4, 3.5, lg[3]));
    s.push(T({ x: x + 14, y: y, t: lg[0], s: 11.5, fill: t.text2 }));
    s.push(T({ x: x + 148, y: y, t: lg[1], s: 11.5, w: 600, fill: t.text, anchor: "end", tn: true }));
    s.push(T({ x: x + 14, y: y + 17, t: lg[2], s: 11, w: 500, fill: t.text3, tn: true }));
  });
  return s.join("");
}

function holdingRow(t, y, tint, ic, name, tag, amount, pct, up) {
  var s = [];
  s.push(iconBadge(42, y + 26, 18, tint, ic, t.text, 19, 1.8));
  s.push(T({ x: 70, y: y + 22, t: name, s: 13.5, w: 500, fill: t.text }));
  s.push(T({ x: 70, y: y + 40, t: tag, s: 11, fill: t.text2 }));
  s.push(T({ x: 370, y: y + 22, t: amount, s: 14, w: 600, fill: t.text, anchor: "end", tn: true }));
  s.push(T({ x: 370, y: y + 40, t: pct, s: 11, w: 500, fill: up === null ? t.text3 : (up ? t.income : t.expense), anchor: "end", tn: true }));
  return s.join("");
}

function holdings(t) {
  var s = [];
  s.push(T({ x: 20, y: 486, t: "持仓", s: 12, w: 600, fill: t.text2 }));
  s.push(T({ x: 370, y: 486, t: "4 / 6", s: 11, fill: t.text3, anchor: "end", tn: true }));
  s.push(holdingRow(t, 502, t.brandSoft, "house", "自住住宅", "房产 · 2021 年购入", "¥920,000", "0.0%", null));
  s.push(holdingRow(t, 560, t.incomeSoft, "chart", "沪深300 ETF", "基金 · 定投中", "¥236,400", "+4.8%", true));
  s.push(holdingRow(t, 618, "rgba(139,124,246,0.16)", "coin", "招行定期", "存款 · 2027 到期", "¥120,000", "+1.2%", true));
  s.push(holdingRow(t, 676, t.expenseSoft, "spark", "比特币", "数字货币 · 0.12 BTC", "¥8,200", "-6.4%", false));
  s.push(T({ x: 195, y: 764, t: "资产数据仅保存在本机", s: 10.5, fill: t.text3, anchor: "middle" }));
  return s.join("");
}

export function assetsScreen(t) {
  return [statusBar(t), topBar(t), totalCard(t), distCard(t), holdings(t), homeBar(t)].join("");
}
