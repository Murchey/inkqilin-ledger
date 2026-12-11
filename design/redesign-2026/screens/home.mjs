// home.mjs - 首页（Bento 总览 + 交易流）
import { T, R, RS, C, P, LINE, glass, statusBar, homeBar, icon, iconBadge, H, W } from "../tools/kit.mjs";

function header(t) {
  return [
    T({ x: 20, y: 94, t: "12月", s: 26, w: 700, fill: t.text, ls: "-0.02em" }),
    icon("chevD", 84, 79, 16, t.text3, 2.2),
    glass(t, 320, 62, 40, 40, 20, { shadow: false }),
    icon("search", 330, 72, 20, t.text, 2),
    T({ x: 20, y: 112, t: "", s: 11, fill: t.text3 })
  ].join("");
}

function hero(t) {
  var s = [];
  s.push(glass(t, 16, 118, 358, 176, 28, { hero: true, soft: true }));
  s.push(T({ x: 38, y: 152, t: "本月结余", s: 12, w: 500, fill: t.text2, ls: "0.04em" }));
  s.push(T({ x: 36, y: 196, t: "¥8,642.50", s: 35, w: 700, fill: t.text, tn: true, ls: "-0.02em" }));
  // 环比胶囊
  s.push(R(36, 210, 96, 23, 11.5, t.incomeSoft));
  s.push(icon("arrowUp", 43, 215, 12, t.income, 2.4));
  s.push(T({ x: 60, y: 226, t: "12.4%", s: 11.5, w: 600, fill: t.income, tn: true }));
  s.push(T({ x: 142, y: 226, t: "较上月", s: 11, fill: t.text3 }));
  // 迷你趋势
  s.push('<path d="M256 172 273 160 290 166 307 146 324 150 341 132 356 138 356 214 256 214 Z" fill="' + t.brand + '" fill-opacity="0.08"/>');
  s.push(P("M256 172 273 160 290 166 307 146 324 150 341 132 356 138", t.brand, 2.2));
  s.push(C(356, 138, 3.2, t.isDark ? "#0B0D15" : "#fff") );
  s.push(C(356, 138, 2, t.brand2));
  s.push(T({ x: 256, y: 136, t: "近 30 天", s: 10, fill: t.text3 }));
  // 分隔
  s.push(LINE(36, 246, 354, 246, t.lineSoft, 1));
  // 收入 / 支出
  s.push(T({ x: 36, y: 266, t: "收入", s: 11, fill: t.text3 }));
  s.push(T({ x: 36, y: 286, t: "¥24,800.00", s: 15, w: 600, fill: t.income, tn: true }));
  s.push(T({ x: 196, y: 266, t: "支出", s: 11, fill: t.text3 }));
  s.push(T({ x: 196, y: 286, t: "¥16,157.50", s: 15, w: 600, fill: t.expense, tn: true }));
  return s.join("");
}

function row2(t) {
  var s = [];
  // 预算卡
  s.push(glass(t, 16, 306, 171, 122, 22));
  s.push(T({ x: 34, y: 332, t: "本月预算", s: 11.5, w: 500, fill: t.text2 }));
  s.push(T({ x: 168, y: 332, t: "编辑", s: 11, w: 600, fill: t.brand, anchor: "end" }));
  s.push(C(62, 382, 26, "none", 'stroke="' + t.lineSoft + '" stroke-width="6"'));
  s.push(C(62, 382, 26, "none", 'stroke="' + t.brand + '" stroke-width="6" stroke-linecap="round" stroke-dasharray="111 163.4" transform="rotate(-90 62 382)"'));
  s.push(T({ x: 62, y: 387, t: "68%", s: 12, w: 700, fill: t.text, anchor: "middle", tn: true }));
  s.push(T({ x: 104, y: 374, t: "剩余 ¥1,860", s: 12.5, w: 600, fill: t.text }));
  s.push(T({ x: 104, y: 393, t: "3,140 / 5,000", s: 10.5, fill: t.text3, tn: true }));
  // 7 日支出卡
  s.push(glass(t, 203, 306, 171, 122, 22));
  s.push(T({ x: 221, y: 332, t: "近 7 日", s: 11.5, w: 500, fill: t.text2 }));
  s.push(T({ x: 221, y: 356, t: "¥538.58", s: 17, w: 700, fill: t.text, tn: true, ls: "-0.02em" }));
  s.push(T({ x: 356, y: 356, t: "/天", s: 10.5, fill: t.text3, anchor: "end" }));
  var hs = [14, 24, 12, 32, 20, 38, 27];
  hs.forEach(function (h, i) {
    var x = 221 + i * 19.5, base = 410;
    var isLast = i === hs.length - 1;
    s.push(R(x, base - h, 12, h, 5, isLast ? t.brand : (t.isDark ? "rgba(255,255,255,0.13)" : "rgba(76,91,245,0.16)")));
  });

  return s.join("");
}

function alertCard(t) {
  var s = [];
  s.push(glass(t, 16, 440, 358, 62, 20));
  s.push(iconBadge(48, 471, 17, t.warnSoft, "bell", t.warn, 18, 1.9));
  s.push(T({ x: 76, y: 467, t: "餐饮支出较上月高 38%", s: 13, w: 600, fill: t.text }));
  s.push(T({ x: 76, y: 485, t: "本月餐饮 ¥2,140 · 查看明细", s: 11, fill: t.text2 }));
  s.push(icon("chevR", 346, 463, 16, t.text3, 2));
  return s.join("");
}

function txRow(t, y, badge, badgeName, title, sub, amount, color) {
  var s = [];
  s.push(iconBadge(40, y + 28, 19, badge, badgeName, t.text, 20, 1.8));
  s.push(T({ x: 70, y: y + 24, t: title, s: 14, w: 500, fill: t.text }));
  s.push(T({ x: 70, y: y + 42, t: sub, s: 11, fill: t.text2 }));
  s.push(T({ x: 370, y: y + 32, t: amount, s: 15, w: 600, fill: color, anchor: "end", tn: true }));
  return s.join("");
}

function list(t) {
  var s = [];
  s.push(T({ x: 20, y: 530, t: "今天 · 12月8日", s: 12, w: 600, fill: t.text2 }));
  s.push(T({ x: 370, y: 530, t: "支出 ¥126.00", s: 11, fill: t.text3, anchor: "end", tn: true }));
  s.push(txRow(t, 540, t.brandSoft, "bowl", "午餐 · 公司楼下", "12:30 · 餐饮", "-¥38.00", t.text));
  s.push(txRow(t, 598, "rgba(90,200,250,0.16)", "car", "地铁通勤", "08:15 · 交通", "-¥6.00", t.text));
  s.push(txRow(t, 656, t.incomeSoft, "coin", "12月薪资", "09:00 · 工资", "+¥12,000.00", t.income));
  return s.join("");
}

function fab(t) {
  var s = [];
  s.push('<g>' + R(246, 700, 128, 52, 26, t.brand) + '</g>');
  s.push(RS(246.5, 700.5, 127, 51, 25.5, "rgba(255,255,255,0.28)"));
  s.push(icon("plus", 266, 716, 19, "#fff", 2.4));
  s.push(T({ x: 292, y: 732, t: "记一笔", s: 14, w: 600, fill: "#fff" }));
  return s.join("");
}

export function dock(t, active) {
  active = active || "home";
  var items = [["home", "home", "首页"], ["statistics", "chart", "统计"], ["album", "album", "相册"], ["renqing", "heart", "人情"], ["settings", "gear", "设置"]];
  var s = [];
  s.push(glass(t, 16, 764, 358, 64, 32, { soft: true }));
  items.forEach(function (it, i) {
    const on = it[0] === active;
    const cx = 16 + (i + 0.5) * (358 / items.length);
    if (on) s.push(R(cx - 29, 770, 58, 52, 20, t.brandSoft));
    s.push(icon(it[1], cx - 10, 778, 20, on ? t.brand : t.text2, on ? 2.1 : 1.8));
    s.push(T({ x: cx, y: 814, t: it[2], s: 11, w: on ? 600 : 500, fill: on ? t.brand : t.text2, anchor: 'middle' }));
  });
  return s.join("");
}

export function homeScreen(t) {
  return [
    statusBar(t),
    header(t),
    hero(t),
    row2(t),
    alertCard(t),
    list(t),
    fab(t),
    dock(t),
    homeBar(t)
  ].join("");
}