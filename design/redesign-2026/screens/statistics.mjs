// statistics.mjs - 统计（区间切换 + 趋势 + 分类占比）
import { T, R, RS, C, P, LINE, glass, statusBar, homeBar, icon } from "../tools/kit.mjs";
import { dock } from "./home.mjs";

function header(t) {
  var s = [];
  s.push(T({ x: 20, y: 94, t: "统计", s: 26, w: 700, fill: t.text, ls: "-0.02em" }));
  s.push(glass(t, 254, 62, 70, 34, 17, { shadow: false }));
  s.push(T({ x: 268, y: 84, t: "2026", s: 12.5, w: 600, fill: t.text, tn: true }));
  s.push(icon("chevD", 304, 76, 13, t.text3, 2.2));
  s.push(glass(t, 334, 62, 40, 40, 20, { shadow: false }));
  s.push(icon("export", 344, 72, 20, t.text2, 1.9));
  return s.join("");
}

function segmented(t) {
  var s = [];
  s.push(glass(t, 16, 110, 358, 38, 19, { shadow: false }));
  var labels = ["周", "月", "年", "自定义"];
  s.push(R(109.5, 114, 81.5, 30, 15, t.brandSoft));
  labels.forEach(function (l, i) {
    var active = i === 1;
    s.push(T({ x: 60.75 + i * 89.5, y: 133, t: l, s: 12, w: active ? 600 : 500, fill: active ? t.brand : t.text2, anchor: "middle" }));
  });
  return s.join("");
}

function hero(t) {
  var s = [];
  s.push(glass(t, 16, 160, 358, 132, 26, { hero: true, soft: true }));
  s.push(T({ x: 36, y: 190, t: "12月支出", s: 11.5, w: 500, fill: t.text2, ls: "0.04em" }));
  s.push(T({ x: 34, y: 230, t: "¥16,157.50", s: 32, w: 700, fill: t.text, tn: true, ls: "-0.02em" }));
  s.push(R(36, 242, 104, 22, 11, t.expenseSoft));
  s.push(icon("arrowUp", 43, 247, 12, t.expense, 2.4));
  s.push(T({ x: 59, y: 257, t: "8.2%", s: 11, w: 600, fill: t.expense, tn: true }));
  s.push(T({ x: 146, y: 257, t: "环比上期", s: 10.5, fill: t.text3 }));
  s.push(T({ x: 354, y: 250, t: "日均支出", s: 10.5, fill: t.text3, anchor: "end" }));
  s.push(T({ x: 354, y: 272, t: "¥538.58", s: 14, w: 600, fill: t.text, anchor: "end", tn: true }));
  return s.join("");
}

function trendCard(t) {
  var s = [];
  s.push(glass(t, 16, 304, 358, 190, 24));
  s.push(T({ x: 36, y: 332, t: "收支趋势", s: 13, w: 600, fill: t.text }));
  s.push(T({ x: 354, y: 332, t: "近 12 个月", s: 10.5, fill: t.text3, anchor: "end" }));
  [376, 412, 448].forEach(function (y) {
    s.push(LINE(36, y, 354, y, t.lineSoft, 1, 'stroke-dasharray="3 5"'));
  });
  var hs = [48, 64, 42, 73, 56, 81, 62, 87, 70, 93, 76, 108];
  var base = 470;
  hs.forEach(function (h, i) {
    var x = 50 + i * 24.5;
    var isLast = i === hs.length - 1;
    s.push(R(x, base - h, 12, h, 6, isLast ? "url(#barGrad)" : (t.isDark ? "rgba(255,255,255,0.12)" : "rgba(76,91,245,0.16)")));
    s.push(T({ x: x + 6, y: base + 16, t: String(i + 1), s: 9, fill: isLast ? t.brand : t.text3, anchor: "middle" }));
  });
  return s.join("");
}

function categoryCard(t) {
  var s = [];
  s.push(glass(t, 16, 506, 358, 200, 24));
  s.push(T({ x: 36, y: 534, t: "分类占比", s: 13, w: 600, fill: t.text }));
  s.push(T({ x: 354, y: 534, t: "共 128 笔", s: 10.5, fill: t.text3, anchor: "end" }));
  // 环形图
  var cx = 100, cy = 612, r = 44, C0 = 2 * Math.PI * r;
  var segs = [[0.38, t.brand], [0.22, t.brand2], [0.16, "#8B7CF6"], [0.24, t.isDark ? "rgba(255,255,255,0.16)" : "rgba(18,20,26,0.14)"]];
  var acc = 0;
  C(cx, cy, r, "none", 'stroke="' + (t.isDark ? "rgba(255,255,255,0.07)" : "rgba(18,20,26,0.06)") + '" stroke-width="14"');
  s.push(C(cx, cy, r, "none", 'stroke="' + (t.isDark ? "rgba(255,255,255,0.07)" : "rgba(18,20,26,0.06)") + '" stroke-width="14"'));
  segs.forEach(function (sg) {
    var len = sg[0] * C0 - 1.5;
    var off = acc * C0;
    s.push(C(cx, cy, r, "none", 'stroke="' + sg[1] + '" stroke-width="14" stroke-linecap="round" stroke-dasharray="' + len + ' ' + C0 + '" stroke-dashoffset="' + (-off) + '" transform="rotate(-90 ' + cx + ' ' + cy + ')"'));
    acc += sg[0];
  });
  s.push(T({ x: cx, y: cy - 2, t: "月支出", s: 9.5, fill: t.text3, anchor: "middle" }));
  s.push(T({ x: cx, y: cy + 14, t: "¥16,157", s: 12.5, w: 700, fill: t.text, anchor: "middle", tn: true }));
  // 排行
  var rows = [["餐饮", 0.38, t.brand, "¥6,140"], ["交通", 0.22, t.brand2, "¥3,554"], ["购物", 0.16, "#8B7CF6", "¥2,585"], ["其他", 0.24, t.isDark ? "rgba(255,255,255,0.2)" : "rgba(18,20,26,0.18)", "¥3,878"]];
  rows.forEach(function (row, i) {
    var y = 572 + i * 32;
    s.push(C(172, y - 4, 4, row[2]));
    s.push(T({ x: 184, y: y, t: row[0], s: 12, fill: t.text }));
    s.push(T({ x: 354, y: y, t: Math.round(row[1] * 100) + "%", s: 11.5, w: 600, fill: t.text2, anchor: "end", tn: true }));
    s.push(R(184, y + 6, 170, 4, 2, t.isDark ? "rgba(255,255,255,0.07)" : "rgba(18,20,26,0.05)"));
    s.push(R(184, y + 6, 170 * row[1] * 1.8, 4, 2, row[2]));
  });
  return s.join("");
}

export function statsScreen(t) {
  return [statusBar(t), header(t), segmented(t), hero(t), trendCard(t), categoryCard(t), dock(t, "statistics"), homeBar(t)].join("");
}
