// design-system.mjs - 设计系统基线板（760x900）
import { T, R, RS, C, P, LINE, defs, glass, THEMES, icon, iconBadge } from "../tools/kit.mjs";

const W2 = 760, H2 = 900;

function section(title, x, y, width) {
  return T({ x: x, y: y, t: title, s: 10.5, w: 600, fill: "rgba(244,245,249,0.42)", ls: "0.12em" }) +
    LINE(x, y + 10, x + width, y + 10, "rgba(255,255,255,0.07)", 1);
}

function swatch(x, y, fill, name, hex) {
  return R(x, y, 76, 52, 14, fill) +
    RS(x + 0.5, y + 0.5, 75, 51, 13.5, "rgba(255,255,255,0.14)") +
    T({ x: x + 1, y: y + 68, t: name, s: 9.5, w: 500, fill: "rgba(244,245,249,0.66)" }) +
    T({ x: x + 1, y: y + 81, t: hex, s: 8.5, fill: "rgba(244,245,249,0.34)", tn: true });
}

export function designSheet() {
  var t = THEMES.dark;
  var s = [];
  s.push('<svg xmlns="http://www.w3.org/2000/svg" width="' + W2 + '" height="' + H2 + '" viewBox="0 0 ' + W2 + ' ' + H2 + '" fill="none">');
  s.push(defs(t));
  s.push('<use href="#bd"/>');

  // 头部
  s.push(T({ x: 40, y: 60, t: "Liquid Ink 2.0", s: 27, w: 700, fill: "rgba(244,245,249,0.97)", ls: "-0.02em" }));
  s.push(T({ x: 40, y: 86, t: "墨麒麟记账 · 设计令牌与组件基线", s: 12, fill: "rgba(244,245,249,0.52)" }));
  s.push(T({ x: 720, y: 60, t: "提案 v1", s: 10.5, fill: "rgba(244,245,249,0.34)", anchor: "end" }));
  s.push(LINE(40, 108, 720, 108, "rgba(255,255,255,0.1)", 1));

  // 01 色彩
  s.push(section("01 · 色彩", 40, 138, 340));
  var sw = [
    ["url(#brandGrad)", "品牌主色", "#6E7BFF"],
    ["#2FD07F", "收入 / 成功", "#2FD07F"],
    ["#FF6B6B", "支出 / 危险", "#FF6B6B"],
    ["#FFB020", "警告", "#FFB020"],
    ["#8B7CF6", "图表紫", "#8B7CF6"],
    ["#12141A", "实心面", "#12141A"],
    ["rgba(255,255,255,0.055)", "玻璃面", "white 5.5%"],
    ["rgba(255,255,255,0.10)", "描边", "white 10%"]
  ];
  sw.forEach(function (it, i) {
    var x = 40 + (i % 4) * 88;
    var y = 152 + Math.floor(i / 4) * 112;
    s.push(swatch(x, y, it[0], it[1], it[2]));
  });

  // 02 字阶
  s.push(section("02 · 字阶", 40, 392, 340));
  var type = [
    ["display", "¥8,642.50", 30, 700],
    ["title", "本月结余与预算", 20, 600],
    ["card", "餐饮支出较上月高 38%", 14.5, 600],
    ["body", "记录每一笔，清楚每一天", 12.5, 400],
    ["label", "标签 · Medium · +0.04em", 10.5, 500]
  ];
  type.forEach(function (it, i) {
    var y = 424 + i * (i < 2 ? 42 : 34);
    s.push(T({ x: 40, y: y, t: it[0], s: 9.5, w: 500, fill: "rgba(244,245,249,0.34)", ls: "0.06em" }));
    s.push(T({ x: 118, y: y, t: it[1], s: it[2], w: it[3], fill: "rgba(244,245,249,0.94)", tn: i === 0, ls: i === 0 ? "-0.02em" : null }));
  });

  // 03 形状 / 间距
  s.push(section("03 · 形状与间距", 40, 604, 340));
  [8, 14, 20, 28].forEach(function (r, i) {
    var x = 40 + i * 64;
    s.push(R(x, 622, 52, 52, r, "rgba(255,255,255,0.06)"));
    s.push(RS(x + 0.5, 622.5, 51, 51, r - 0.5, "url(#edgeGrad)"));
    s.push(T({ x: x + 26, y: 690, t: r + "dp", s: 9.5, fill: "rgba(244,245,249,0.42)", anchor: "middle", tn: true }));
  });
  s.push(T({ x: 300, y: 648, t: "4dp 网格", s: 9.5, fill: "rgba(244,245,249,0.42)" }));
  s.push(T({ x: 300, y: 666, t: "2 / 4 / 8 / 12", s: 9.5, fill: "rgba(244,245,249,0.3)", tn: true }));
  s.push(T({ x: 300, y: 682, t: "16 / 24 / 32", s: 9.5, fill: "rgba(244,245,249,0.3)", tn: true }));
  // 间距标尺
  var steps = [2, 4, 8, 12, 16, 24, 32];
  var acc = 40;
  steps.forEach(function (v, i) {
    var w = Math.max(v * 1.4, 3);
    s.push(R(acc, 714, w, 7, 3.5, "rgba(110,123,255," + (0.85 - i * 0.09).toFixed(2) + ")"));
    s.push(T({ x: acc + w / 2, y: 736, t: String(v), s: 8.5, fill: "rgba(244,245,249,0.38)", anchor: "middle", tn: true }));
    acc += w + 12;
  });

  // 04 组件
  s.push(section("04 · 组件", 400, 138, 320));
  s.push(R(400, 152, 132, 44, 22, "url(#fabGrad)"));
  s.push(icon("plus", 418, 165, 18, "#fff", 2.4));
  s.push(T({ x: 442, y: 180, t: "记一笔", s: 13.5, w: 600, fill: "#fff" }));
  s.push(R(544, 152, 132, 44, 22, "rgba(255,255,255,0.06)"));
  s.push(RS(544.5, 152.5, 131, 43, 21.5, "url(#edgeGrad)"));
  s.push(T({ x: 610, y: 180, t: "取消", s: 13.5, w: 500, fill: "rgba(244,245,249,0.8)", anchor: "middle" }));
  s.push(T({ x: 400, y: 226, t: "查看全部明细", s: 12.5, w: 500, fill: "#6E7BFF" }));
  s.push(P("M486 222h9m-4 -3.6 3.6 3.6-3.6 3.6", "#6E7BFF", 1.6));

  // 输入框
  s.push(R(400, 248, 280, 44, 14, "rgba(255,255,255,0.05)"));
  s.push(RS(400.5, 248.5, 279, 43, 13.5, "url(#edgeGrad)"));
  s.push(icon("edit", 416, 262, 15, "rgba(244,245,249,0.36)", 1.7));
  s.push(T({ x: 440, y: 275, t: "备注（可选）", s: 12, fill: "rgba(244,245,249,0.36)" }));

  // chips
  s.push(R(400, 306, 58, 28, 14, "rgba(110,123,255,0.16)"));
  s.push(T({ x: 429, y: 324, t: "全部", s: 11, w: 600, fill: "#6E7BFF", anchor: "middle" }));
  s.push(R(466, 306, 66, 28, 14, "rgba(255,255,255,0.06)"));
  s.push(RS(466.5, 306.5, 65, 27, 13.5, "url(#edgeGrad)"));
  s.push(T({ x: 499, y: 324, t: "按方向", s: 11, fill: "rgba(244,245,249,0.6)", anchor: "middle" }));
  s.push(R(540, 306, 66, 28, 14, "rgba(255,255,255,0.06)"));
  s.push(RS(540.5, 306.5, 65, 27, 13.5, "url(#edgeGrad)"));
  s.push(T({ x: 573, y: 324, t: "按标签", s: 11, fill: "rgba(244,245,249,0.6)", anchor: "middle" }));

  // 列表项
  s.push(R(400, 348, 280, 60, 18, "rgba(255,255,255,0.05)"));
  s.push(RS(400.5, 348.5, 279, 59, 17.5, "url(#edgeGrad)"));
  s.push(iconBadge(426, 378, 17, "rgba(110,123,255,0.16)", "bowl", "#F4F5F9", 18, 1.8));
  s.push(T({ x: 452, y: 373, t: "午餐 · 公司楼下", s: 12.5, w: 500, fill: "rgba(244,245,249,0.94)" }));
  s.push(T({ x: 452, y: 391, t: "12:30 · 餐饮", s: 10.5, fill: "rgba(244,245,249,0.52)" }));
  s.push(T({ x: 666, y: 382, t: "-¥38.00", s: 13, w: 600, fill: "rgba(244,245,249,0.94)", anchor: "end", tn: true }));

  // 迷你总览卡
  s.push(glass(t, 400, 422, 280, 84, 20, { hero: true, shadow: false }));
  s.push(T({ x: 418, y: 448, t: "本月结余", s: 10, fill: "rgba(244,245,249,0.52)" }));
  s.push(T({ x: 418, y: 478, t: "¥8,642.50", s: 21, w: 700, fill: "rgba(244,245,249,0.97)", tn: true, ls: "-0.02em" }));
  s.push(R(418, 484, 62, 17, 8.5, "rgba(47,208,127,0.14)"));
  s.push(T({ x: 430, y: 496, t: "12.4%", s: 9.5, w: 600, fill: "#2FD07F", tn: true }));

  // 迷你 dock
  s.push(R(400, 520, 280, 52, 26, "rgba(255,255,255,0.06)"));
  s.push(RS(400.5, 520.5, 279, 51, 25.5, "url(#edgeGrad)"));
  s.push(R(406, 526, 86, 40, 20, "rgba(110,123,255,0.16)"));
  s.push(icon("home", 419, 538, 17, "#6E7BFF", 2.1));
  s.push(T({ x: 442, y: 550, t: "首页", s: 11, w: 600, fill: "#6E7BFF" }));
  s.push(icon("chart", 512, 538, 18, "rgba(244,245,249,0.6)", 1.9));
  s.push(icon("heart", 556, 538, 18, "rgba(244,245,249,0.6)", 1.9));
  s.push(icon("gear", 600, 538, 18, "rgba(244,245,249,0.6)", 1.9));

  // 迷你图表
  s.push(R(400, 586, 280, 92, 18, "rgba(255,255,255,0.05)"));
  s.push(RS(400.5, 586.5, 279, 91, 17.5, "url(#edgeGrad)"));
  var hs = [22, 34, 18, 40, 28, 46, 36, 52];
  hs.forEach(function (h, i) {
    s.push(R(414 + i * 32, 658 - h, 14, h, 7, i === 7 ? "url(#barGrad)" : "rgba(255,255,255,0.13)"));
  });
  s.push(LINE(414, 660, 666, 660, "rgba(255,255,255,0.09)", 1));

  // 05 明暗对照
  s.push(section("05 · 明暗同源", 40, 782, 680));
  s.push(R(32, 796, 300, 84, 22, "#F1F2F7"));
  s.push(R(40, 804, 284, 68, 18, "#FFFFFF"));
  s.push(T({ x: 58, y: 828, t: "本月结余", s: 9.5, fill: "rgba(18,20,26,0.56)" }));
  s.push(T({ x: 58, y: 854, t: "¥8,642.50", s: 18, w: 700, fill: "#12141A", tn: true, ls: "-0.02em" }));
  s.push(R(348, 796, 300, 84, 22, "rgba(255,255,255,0.05)"));
  s.push(RS(348.5, 796.5, 299, 83, 21.5, "url(#edgeGrad)"));
  s.push(T({ x: 366, y: 828, t: "本月结余", s: 9.5, fill: "rgba(244,245,249,0.52)" }));
  s.push(T({ x: 366, y: 854, t: "¥8,642.50", s: 18, w: 700, fill: "rgba(244,245,249,0.97)", tn: true, ls: "-0.02em" }));
  s.push(T({ x: 720, y: 866, t: "同一套 token 驱动亮 / 暗两态", s: 10, fill: "rgba(244,245,249,0.34)", anchor: "end" }));

  s.push('</svg>');
  return s.join("");
}
