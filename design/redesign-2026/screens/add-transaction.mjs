// add-transaction.mjs - 记一笔（全屏表单 + 金额键盘）
import { T, R, RS, C, P, LINE, glass, statusBar, homeBar, icon } from "../tools/kit.mjs";

function topBar(t) {
  var s = [];
  s.push(glass(t, 16, 54, 40, 40, 20, { shadow: false }));
  s.push(icon("close", 26, 64, 20, t.text, 2));
  s.push(T({ x: 195, y: 80, t: "记一笔", s: 15, w: 600, fill: t.text, anchor: "middle" }));
  s.push('<g filter="url(#softShadow)">' + R(310, 56, 64, 36, 18, "url(#fabGrad)") + '</g>');
  s.push(T({ x: 342, y: 79, t: "保存", s: 13, w: 600, fill: "#fff", anchor: "middle" }));
  return s.join("");
}

function segmented(t) {
  var s = [];
  s.push(glass(t, 16, 110, 358, 42, 21, { shadow: false }));
  s.push(R(20, 114, 175, 34, 17, t.brandSoft));
  s.push(T({ x: 107, y: 136, t: "支出", s: 13, w: 600, fill: t.brand, anchor: "middle" }));
  s.push(T({ x: 283, y: 136, t: "收入", s: 13, w: 500, fill: t.text2, anchor: "middle" }));
  return s.join("");
}

function amount(t) {
  var s = [];
  s.push(T({ x: 195, y: 180, t: "支出金额", s: 11, fill: t.text3, anchor: "middle", ls: "0.04em" }));
  s.push(T({ x: 195, y: 229, t: "¥126.00", s: 41, w: 700, fill: t.text, anchor: "middle", tn: true, ls: "-0.03em" }));
  s.push(T({ x: 195, y: 256, t: "86 + 40", s: 12, fill: t.text3, anchor: "middle", tn: true }));
  return s.join("");
}

function categories(t) {
  var s = [];
  var items = [
    ["bowl", "餐饮", true], ["car", "交通", false], ["bag", "购物", false], ["play", "娱乐", false],
    ["house", "居家", false], ["medical", "医疗", false], ["book", "学习", false], ["dots", "更多", false]
  ];
  items.forEach(function (it, i) {
    var row = i < 4 ? 0 : 1;
    var col = i % 4;
    var cx = 60.75 + col * 89.5;
    var cy = 292 + row * 86;
    if (it[2]) {
      s.push(C(cx, cy, 27, t.brandSoft));
      s.push(C(cx, cy, 27, "none", 'stroke="' + t.brand + '" stroke-width="1.6" stroke-opacity="0.9"'));
      s.push(icon(it[0], cx - 11, cy - 11, 22, t.brand, 1.9));
      s.push(T({ x: cx, y: cy + 44, t: it[1], s: 11, w: 600, fill: t.brand, anchor: "middle" }));
    } else {
      s.push(C(cx, cy, 27, t.isDark ? "rgba(255,255,255,0.06)" : "rgba(18,20,26,0.04)"));
      s.push(C(cx, cy, 27, "none", 'stroke="url(#edgeGrad)" stroke-width="1"'));
      s.push(icon(it[0], cx - 11, cy - 11, 22, t.text2, 1.9));
      s.push(T({ x: cx, y: cy + 44, t: it[1], s: 11, fill: t.text2, anchor: "middle" }));
    }
  });
  return s.join("");
}

function noteAndMeta(t) {
  var s = [];
  // 备注
  s.push(glass(t, 16, 436, 358, 56, 18, { shadow: false }));
  s.push(icon("edit", 36, 456, 17, t.text3, 1.8));
  s.push(T({ x: 62, y: 469, t: "午餐", s: 14, w: 500, fill: t.text }));
  s.push(R(104, 454, 1.6, 20, 0.8, t.brand));
  // 常用备注
  s.push(T({ x: 20, y: 518, t: "常用", s: 10.5, fill: t.text3, ls: "0.06em" }));
  ["咖啡", "地铁", "外卖"].forEach(function (k, i) {
    var x = 56 + i * 62;
    s.push(R(x, 500, 54, 26, 13, t.isDark ? "rgba(255,255,255,0.06)" : "rgba(18,20,26,0.04)"));
    s.push(RS(x + 0.5, 500.5, 53, 25, 12.5, "url(#edgeGrad)"));
    s.push(T({ x: x + 27, y: 517, t: k, s: 11, fill: t.text2, anchor: "middle" }));
  });
  // 币种 / 日期
  s.push(glass(t, 16, 546, 358, 54, 18, { shadow: false }));
  s.push(icon("coin", 34, 565, 17, t.text2, 1.7));
  s.push(T({ x: 58, y: 577, t: "CNY ¥", s: 12.5, w: 500, fill: t.text }));
  s.push(icon("chevR", 150, 566, 14, t.text3, 2));
  s.push(LINE(196, 558, 196, 588, t.lineSoft, 1));
  s.push(icon("calendar", 216, 565, 17, t.text2, 1.7));
  s.push(T({ x: 240, y: 577, t: "今天 · 12月8日", s: 12.5, w: 500, fill: t.text }));
  s.push(icon("chevR", 348, 566, 14, t.text3, 2));
  return s.join("");
}

function keypad(t) {
  var s = [];
  var sheetFill = t.isDark ? "rgba(14,16,22,0.96)" : "#FFFFFF";
  s.push('<path d="M0 636a28 28 0 0 1 28-28h334a28 28 0 0 1 28 28v208H0z" fill="' + sheetFill + '" filter="url(#softShadow)"/>');
  s.push(P("M28 608h334", t.line, 1));
  var rows = [[648, ["7", "8", "9", "bs"]], [696, ["4", "5", "6", "÷"]], [744, ["1", "2", "3", "×"]], [792, ["0", ".", "−", "+"]]];
  rows.forEach(function (r) {
    var y = r[0];
    r[1].forEach(function (k, i) {
      var cx = 56.5 + i * 92;
      if (k === "bs") {
        s.push(icon("backspace", cx - 11, y + 3, 22, t.text2, 1.7));
      } else {
        var isOp = i === 3;
        s.push(T({ x: cx, y: y + 22, t: k, s: 22, w: isOp ? 600 : 400, fill: isOp ? t.brand : t.text, anchor: "middle", tn: true }));
      }
    });
  });
  return s.join("");
}

export function addScreen(t) {
  return [statusBar(t), topBar(t), segmented(t), amount(t), categories(t), noteAndMeta(t), keypad(t), homeBar(t)].join("");
}
