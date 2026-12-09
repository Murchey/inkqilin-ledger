// renqing.mjs - 人情账本（年度仪表盘 + 事件流）
import { T, R, RS, C, P, LINE, glass, statusBar, homeBar, icon, iconBadge } from "../tools/kit.mjs";
import { dock } from "./home.mjs";

function topBar(t) {
  var s = [];
  s.push(T({ x: 20, y: 92, t: "人情账本", s: 25, w: 700, fill: t.text, ls: "-0.02em" }));
  s.push(glass(t, 226, 62, 100, 34, 17, { shadow: false }));
  s.push(icon("chevL", 234, 72, 14, t.text3, 2.2));
  s.push(T({ x: 276, y: 84, t: "2026", s: 12.5, w: 600, fill: t.text, anchor: "middle", tn: true }));
  s.push(icon("chevR", 308, 72, 14, t.text3, 2.2));
  s.push(glass(t, 334, 58, 40, 40, 20, { shadow: false }));
  s.push(icon("chart", 344, 68, 20, t.text2, 1.9));
  return s.join("");
}

function yearCard(t) {
  var s = [];
  s.push(glass(t, 16, 108, 358, 166, 26, { warm: true, soft: true }));
  s.push(T({ x: 36, y: 140, t: "全年净额", s: 11.5, w: 500, fill: t.text2, ls: "0.04em" }));
  s.push(T({ x: 34, y: 182, t: "¥4,200.00", s: 31, w: 700, fill: t.text, tn: true, ls: "-0.02em" }));
  s.push(R(36, 194, 88, 23, 11.5, t.isDark ? "rgba(255,255,255,0.12)" : "rgba(255,255,255,0.62)"));
  s.push(T({ x: 80, y: 210, t: "收大于支", s: 11, w: 600, fill: t.income, anchor: "middle" }));
  s.push(T({ x: 164, y: 210, t: "共 18 笔往来", s: 10.5, fill: t.text3 }));
  s.push(LINE(36, 232, 354, 232, t.lineSoft, 1));
  s.push(icon("arrowUp", 36, 242, 13, t.income, 2.3));
  s.push(T({ x: 56, y: 253, t: "收到", s: 11, fill: t.text3 }));
  s.push(T({ x: 56, y: 271, t: "¥12,800.00", s: 14, w: 600, fill: t.income, tn: true }));
  s.push(icon("arrowDown", 200, 242, 13, t.expense, 2.3));
  s.push(T({ x: 220, y: 253, t: "送出", s: 11, fill: t.text3 }));
  s.push(T({ x: 220, y: 271, t: "¥8,600.00", s: 14, w: 600, fill: t.expense, tn: true }));
  return s.join("");
}

function chips(t) {
  var s = [];
  s.push(R(16, 290, 62, 30, 15, t.brandSoft));
  s.push(T({ x: 47, y: 309, t: "全部", s: 11.5, w: 600, fill: t.brand, anchor: "middle" }));
  s.push(R(86, 290, 72, 30, 15, t.isDark ? "rgba(255,255,255,0.06)" : "rgba(255,255,255,0.9)"));
  s.push(RS(86.5, 290.5, 71, 29, 14.5, "url(#edgeGrad)"));
  s.push(T({ x: 122, y: 309, t: "按方向", s: 11.5, fill: t.text2, anchor: "middle" }));
  s.push(R(166, 290, 72, 30, 15, t.isDark ? "rgba(255,255,255,0.06)" : "rgba(255,255,255,0.9)"));
  s.push(RS(166.5, 290.5, 71, 29, 14.5, "url(#edgeGrad)"));
  s.push(T({ x: 202, y: 309, t: "按标签", s: 11.5, fill: t.text2, anchor: "middle" }));
  s.push(icon("filter", 322, 298, 15, t.text2, 1.9));
  s.push(T({ x: 344, y: 309, t: "筛选", s: 11.5, fill: t.text2 }));
  return s.join("");
}

function monthCard(t) {
  var s = [];
  s.push(glass(t, 16, 334, 358, 152, 24));
  s.push(T({ x: 36, y: 362, t: "按月净额", s: 13, w: 600, fill: t.text }));
  s.push(T({ x: 354, y: 362, t: "2026", s: 10.5, fill: t.text3, anchor: "end", tn: true }));
  var base = 426, vals = [12, -8, 26, -4, 18, 10, -14, 22, 8, -6, 30, 42];
  s.push(LINE(36, base, 354, base, t.lineSoft, 1));
  vals.forEach(function (v, i) {
    var x = 44 + i * 26;
    var h = Math.abs(v) / 42 * 44;
    var isLast = i === vals.length - 1;
    var pos = v >= 0;
    var y = pos ? base - h : base + 2;
    var fill = isLast ? (pos ? "url(#barGrad)" : t.expense) : (pos ? "rgba(18,165,95," + (t.isDark ? "0.34" : "0.34") + ")" : "rgba(229,72,77," + (t.isDark ? "0.34" : "0.30") + ")");
    s.push(R(x, y, 14, h, h < 10 ? h / 2 : 5, fill));
    if (i % 2 === 0) s.push(T({ x: x + 7, y: base + 52, t: String(i + 1), s: 9, fill: t.text3, anchor: "middle" }));
  });
  return s.join("");
}

function eventRow(t, y, name, sub, amount, income) {
  var s = [];
  s.push(iconBadge(42, y + 26, 18, income ? t.incomeSoft : t.expenseSoft, "gift", income ? t.income : t.expense, 19, 1.8));
  s.push(T({ x: 70, y: y + 22, t: name, s: 13.5, w: 500, fill: t.text }));
  s.push(T({ x: 70, y: y + 40, t: sub, s: 11, fill: t.text2 }));
  s.push(T({ x: 370, y: y + 24, t: amount, s: 14, w: 600, fill: income ? t.income : t.expense, anchor: "end", tn: true }));
  s.push(T({ x: 370, y: y + 41, t: income ? "收到" : "送出", s: 10.5, fill: t.text3, anchor: "end" }));
  return s.join("");
}

function events(t) {
  var s = [];
  s.push(T({ x: 20, y: 516, t: "最近往来", s: 12, w: 600, fill: t.text2 }));
  s.push(T({ x: 370, y: 516, t: "18 笔", s: 11, fill: t.text3, anchor: "end", tn: true }));
  s.push(eventRow(t, 532, "婚礼 · 张伟", "12-06 · 同学", "+¥1,200.00", true));
  s.push(eventRow(t, 594, "满月 · 李娜", "11-28 · 同事", "-¥600.00", false));
  s.push(eventRow(t, 656, "乔迁 · 王强", "11-20 · 朋友", "+¥800.00", true));
  return s.join("");
}

export function renqingScreen(t) {
  return [statusBar(t), topBar(t), yearCard(t), chips(t), monthCard(t), events(t), dock(t, "renqing"), homeBar(t)].join("");
}
