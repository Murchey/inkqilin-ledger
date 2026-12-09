// settings.mjs - 设置（分组卡片）
import { T, R, RS, C, LINE, glass, statusBar, homeBar, icon, iconBadge } from "../tools/kit.mjs";
import { dock } from "./home.mjs";

function topBar(t) {
  var s = [];
  s.push(T({ x: 20, y: 92, t: "设置", s: 26, w: 700, fill: t.text, ls: "-0.02em" }));
  s.push(glass(t, 334, 58, 40, 40, 20, { shadow: false }));
  s.push(icon("search", 344, 68, 20, t.text2, 1.9));
  return s.join("");
}

function modeCard(t) {
  var s = [];
  s.push(glass(t, 16, 108, 358, 88, 22));
  s.push(R(32, 130, 44, 44, 14, "url(#fabGrad)"));
  s.push(T({ x: 54, y: 159, t: "墨", s: 19, w: 700, fill: "#fff", anchor: "middle" }));
  s.push(T({ x: 88, y: 150, t: "墨麒麟记账", s: 14, w: 600, fill: t.text }));
  s.push(T({ x: 88, y: 169, t: "基础版 · 数据仅存本机", s: 11, fill: t.text2 }));
  s.push(T({ x: 330, y: 152, t: "v2.4.0", s: 10.5, fill: t.text3, anchor: "end", tn: true }));
  s.push(icon("chevR", 342, 144, 14, t.text3, 2));
  return s.join("");
}

function groupLabel(t, y, label) {
  return T({ x: 20, y: y, t: label, s: 10.5, w: 500, fill: t.text3, ls: "0.08em" });
}

function rowBase(t, y, ic, name, sub) {
  var s = [];
  s.push(iconBadge(44, y + 28, 15, t.brandSoft, ic, t.brand, 17, 1.9));
  s.push(T({ x: 68, y: y + 24, t: name, s: 13.5, w: 500, fill: t.text }));
  if (sub) s.push(T({ x: 68, y: y + 42, t: sub, s: 10.5, fill: t.text2 }));
  return s.join("");
}

function group1(t) {
  var s = [];
  s.push(groupLabel(t, 228, "个性化"));
  s.push(glass(t, 16, 238, 358, 168, 22));
  // 主题色
  s.push(rowBase(t, 238, "spark", "主题色", "跟随系统 · Liquid Ink"));
  [250, 270, 290, 310].forEach(function (x, i) {
    var cols = [t.brand, t.brand2, "#8B7CF6", "#FF9A62"];
    s.push(C(x, 266, 7, cols[i]));
    if (i === 0) s.push(C(x, 266, 7, "none", 'stroke="' + t.text + '" stroke-width="1.4" stroke-opacity="0.55"'));
  });
  s.push(icon("chevR", 342, 258, 14, t.text3, 2));
  // 显示动画
  s.push(rowBase(t, 294, "play", "显示动画", "页面切换与过渡效果"));
  s.push(R(292, 311, 46, 27, 13.5, t.brand));
  s.push(C(324, 324.5, 11, "#FFFFFF"));
  // 桌面小组件
  s.push(rowBase(t, 350, "card", "桌面小组件", "余额与今日收支"));
  s.push(T({ x: 322, y: 384, t: "1 个", s: 11, fill: t.text3, anchor: "end" }));
  s.push(icon("chevR", 342, 370, 14, t.text3, 2));
  return s.join("");
}

function group2(t) {
  var s = [];
  s.push(groupLabel(t, 434, "数据"));
  s.push(glass(t, 16, 444, 358, 168, 22));
  s.push(rowBase(t, 444, "tag", "分类管理", "收支分类与关键词自动分类"));
  s.push(icon("chevR", 342, 464, 14, t.text3, 2));
  s.push(rowBase(t, 500, "cloud", "数据备份", "本地加密包与云端 COS"));
  s.push(icon("chevR", 342, 520, 14, t.text3, 2));
  s.push(rowBase(t, 556, "export", "导入导出", "Excel 导入、导出与模板"));
  s.push(icon("chevR", 342, 576, 14, t.text3, 2));
  return s.join("");
}

function group3(t) {
  var s = [];
  s.push(groupLabel(t, 640, "关于"));
  s.push(glass(t, 16, 650, 358, 56, 22));
  s.push(rowBase(t, 650, "lock", "关于墨麒麟", "隐私优先 · 账目只留在本机"));
  s.push(icon("chevR", 342, 670, 14, t.text3, 2));
  return s.join("");
}

export function settingsScreen(t) {
  return [statusBar(t), topBar(t), modeCard(t), group1(t), group2(t), group3(t),
    T({ x: 195, y: 736, t: "墨麒麟记账 · Liquid Ink 2.0 设计提案", s: 10, fill: t.text3, anchor: "middle" }),
    dock(t, "settings"), homeBar(t)].join("");
}
