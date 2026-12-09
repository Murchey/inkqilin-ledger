// kit.mjs - SVG 绘图基元与设计 token (Liquid Ink 2.0 / 墨麒麟)
export const W = 390, H = 844;
export const FF = "-apple-system,'SF Pro Text','PingFang SC','Microsoft YaHei','Noto Sans SC',system-ui,sans-serif";

const esc = (s) => String(s).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
const dq = (v) => '"' + v + '"';

export function T(o) {
  var a = ['x=' + dq(o.x), 'y=' + dq(o.y), 'font-family=' + dq(FF),
    'font-size=' + dq(o.s || 13), 'font-weight=' + dq(o.w || 400), 'fill=' + dq(o.fill || "#fff")];
  if (o.anchor) a.push('text-anchor=' + dq(o.anchor));
  if (o.ls) a.push('letter-spacing=' + dq(o.ls));
  if (o.op != null) a.push('opacity=' + dq(o.op));
  if (o.tn) a.push('style="font-variant-numeric:tabular-nums"');
  return '<text ' + a.join(" ") + '>' + esc(o.t) + '</text>';
}

export const R = (x, y, w, h, rx, fill, extra) => '<rect x=' + dq(x) + ' y=' + dq(y) +
  ' width=' + dq(w) + ' height=' + dq(h) + ' rx=' + dq(rx || 0) +
  ' fill=' + dq(fill || "none") + ' ' + (extra || "") + '/>';

export const RS = (x, y, w, h, rx, stroke, extra) => '<rect x=' + dq(x) + ' y=' + dq(y) +
  ' width=' + dq(w) + ' height=' + dq(h) + ' rx=' + dq(rx) + ' fill="none" stroke=' + dq(stroke) +
  ' stroke-width="1" ' + (extra || "") + '/>';

export const C = (cx, cy, r, fill, extra) => '<circle cx=' + dq(cx) + ' cy=' + dq(cy) +
  ' r=' + dq(r) + ' fill=' + dq(fill) + ' ' + (extra || "") + '/>';

export const P = (d, stroke, width, extra) => '<path d=' + dq(d) + ' fill="none" stroke=' + dq(stroke) +
  ' stroke-width=' + dq(width || 1.8) + ' stroke-linecap="round" stroke-linejoin="round" ' + (extra || "") + '/>';

export const LINE = (x1, y1, x2, y2, stroke, width, extra) => '<line x1=' + dq(x1) + ' y1=' + dq(y1) +
  ' x2=' + dq(x2) + ' y2=' + dq(y2) + ' stroke=' + dq(stroke) + ' stroke-width=' + dq(width || 1) +
  ' stroke-linecap="round" ' + (extra || "") + '/>';

export const THEMES = {
  dark: {
    name: "dark", bg: "#07080B",
    glowA: "rgba(110,123,255,0.30)", glowB: "rgba(62,214,196,0.16)",
    glass: "rgba(255,255,255,0.055)", glassStrong: "rgba(255,255,255,0.085)", solid: "#101218",
    line: "rgba(255,255,255,0.10)", lineSoft: "rgba(255,255,255,0.06)",
    text: "#F4F5F9", text2: "rgba(244,245,249,0.62)", text3: "rgba(244,245,249,0.36)",
    brand: "#6E7BFF", brand2: "#3ED6C4", brandSoft: "rgba(110,123,255,0.16)",
    income: "#2FD07F", incomeSoft: "rgba(47,208,127,0.14)",
    expense: "#FF6B6B", expenseSoft: "rgba(255,107,107,0.14)",
    warn: "#FFB020", warnSoft: "rgba(255,176,32,0.14)",
    isDark: true
  },
  light: {
    name: "light", bg: "#F1F2F7",
    glowA: "rgba(76,91,245,0.13)", glowB: "rgba(23,191,168,0.10)",
    glass: "rgba(255,255,255,0.93)", glassStrong: "#FFFFFF", solid: "#FFFFFF",
    line: "rgba(20,22,27,0.07)", lineSoft: "rgba(20,22,27,0.045)",
    text: "#12141A", text2: "rgba(18,20,26,0.56)", text3: "rgba(18,20,26,0.34)",
    brand: "#4C5BF5", brand2: "#17BFA8", brandSoft: "rgba(76,91,245,0.10)",
    income: "#12A55F", incomeSoft: "rgba(18,165,95,0.10)",
    expense: "#E5484D", expenseSoft: "rgba(229,72,77,0.10)",
    warn: "#E08A00", warnSoft: "rgba(224,138,0,0.12)",
    isDark: false
  }
};

export function defs(t) {
  var D = t.isDark;
  var L = [];
  L.push('<defs>');

  /* 页面底：线性 + 四团色雾。毛玻璃必须有"可被模糊的东西"，否则只是半透明色块 */
  L.push('<linearGradient id="bgLin" x1="0" y1="0" x2="0.45" y2="1"><stop offset="0" stop-color="' + (D ? "#0A0C14" : "#F7F8FD") + '"/><stop offset="1" stop-color="' + (D ? "#040509" : "#E6EAF2") + '"/></linearGradient>');
  L.push('<radialGradient id="blobA" cx="-0.04" cy="-0.06" r="0.52">' +
    '<stop offset="0" stop-color="#6E7BFF" stop-opacity="' + (D ? 0.32 : 0.32 * 0.6) + '"/>' +
    '<stop offset="0.28" stop-color="#6E7BFF" stop-opacity="' + (D ? 0.32 * 0.62 : 0.32 * 0.37) + '"/>' +
    '<stop offset="0.55" stop-color="#6E7BFF" stop-opacity="' + (D ? 0.32 * 0.28 : 0.32 * 0.17) + '"/>' +
    '<stop offset="0.78" stop-color="#6E7BFF" stop-opacity="' + (D ? 0.32 * 0.08 : 0.32 * 0.05) + '"/>' +
    '<stop offset="1" stop-color="#6E7BFF" stop-opacity="0"/></radialGradient>');
  L.push('<radialGradient id="blobB" cx="1.06" cy="0.30" r="0.44">' +
    '<stop offset="0" stop-color="#3ED6C4" stop-opacity="' + (D ? 0.15 : 0.15 * 0.6) + '"/>' +
    '<stop offset="0.28" stop-color="#3ED6C4" stop-opacity="' + (D ? 0.2 * 0.62 : 0.2 * 0.37) + '"/>' +
    '<stop offset="0.55" stop-color="#3ED6C4" stop-opacity="' + (D ? 0.2 * 0.28 : 0.2 * 0.17) + '"/>' +
    '<stop offset="0.78" stop-color="#3ED6C4" stop-opacity="' + (D ? 0.2 * 0.08 : 0.2 * 0.05) + '"/>' +
    '<stop offset="1" stop-color="#3ED6C4" stop-opacity="0"/></radialGradient>');
  L.push('<radialGradient id="blobC" cx="0.0" cy="0.98" r="0.46">' +
    '<stop offset="0" stop-color="#8B5CF6" stop-opacity="' + (D ? 0.2 : 0.2 * 0.6) + '"/>' +
    '<stop offset="0.28" stop-color="#8B5CF6" stop-opacity="' + (D ? 0.2 * 0.62 : 0.2 * 0.37) + '"/>' +
    '<stop offset="0.55" stop-color="#8B5CF6" stop-opacity="' + (D ? 0.2 * 0.28 : 0.2 * 0.17) + '"/>' +
    '<stop offset="0.78" stop-color="#8B5CF6" stop-opacity="' + (D ? 0.2 * 0.08 : 0.2 * 0.05) + '"/>' +
    '<stop offset="1" stop-color="#8B5CF6" stop-opacity="0"/></radialGradient>');
  L.push('<radialGradient id="blobD" cx="0.94" cy="1.06" r="0.34">' +
    '<stop offset="0" stop-color="#FF9A62" stop-opacity="' + (D ? 0.1 : 0.1 * 0.6) + '"/>' +
    '<stop offset="0.28" stop-color="#FF9A62" stop-opacity="' + (D ? 0.1 * 0.62 : 0.1 * 0.37) + '"/>' +
    '<stop offset="0.55" stop-color="#FF9A62" stop-opacity="' + (D ? 0.1 * 0.28 : 0.1 * 0.17) + '"/>' +
    '<stop offset="0.78" stop-color="#FF9A62" stop-opacity="' + (D ? 0.1 * 0.08 : 0.1 * 0.05) + '"/>' +
    '<stop offset="1" stop-color="#FF9A62" stop-opacity="0"/></radialGradient>');
  L.push('<g id="bd"><rect width="100%" height="100%" fill="url(#bgLin)"/><rect width="100%" height="100%" fill="url(#blobA)"/><rect width="100%" height="100%" fill="url(#blobB)"/><rect width="100%" height="100%" fill="url(#blobC)"/><rect width="100%" height="100%" fill="url(#blobD)"/></g>');

  /* 毛玻璃核心：模糊 + 轻微提饱和（玻璃会"聚色"） */
  L.push('<filter id="frost" x="-30%" y="-30%" width="160%" height="160%"><feGaussianBlur stdDeviation="18" result="b"/><feColorMatrix in="b" type="saturate" values="1.08"/></filter>'
    + '<filter id="frostDark" x="-30%" y="-30%" width="160%" height="160%"><feGaussianBlur stdDeviation="30" result="b"/><feColorMatrix in="b" type="saturate" values="0.72"/></filter>');
  L.push('<filter id="frostSoft" x="-35%" y="-35%" width="170%" height="170%"><feGaussianBlur stdDeviation="26" result="b"/><feColorMatrix in="b" type="saturate" values="1.08"/></filter>'
    + '<filter id="frostSoftDark" x="-35%" y="-35%" width="170%" height="170%"><feGaussianBlur stdDeviation="34" result="b"/><feColorMatrix in="b" type="saturate" values="0.72"/></filter>');

  /* 玻璃表面的细微颗粒：没有它一定像塑料 */
  L.push('<filter id="grain" x="0" y="0" width="100%" height="100%"><feTurbulence type="fractalNoise" baseFrequency="0.9" numOctaves="2" stitchTiles="stitch" result="n"/><feColorMatrix in="n" type="saturate" values="0"/></filter>');

  /* 顶部高光（specular sheen）：真实玻璃的高光只在上缘 */
  L.push('<linearGradient id="sheenTop" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFFFF" stop-opacity="' + (D ? 0.17 : 0.92) + '"/><stop offset="0.42" stop-color="#FFFFFF" stop-opacity="' + (D ? 0.035 : 0.22) + '"/><stop offset="1" stop-color="#FFFFFF" stop-opacity="0"/></linearGradient>');

  /* 色偏：玻璃会把背后颜色带上来 */
  L.push('<linearGradient id="heroTint" x1="0" y1="0" x2="0.85" y2="1"><stop offset="0" stop-color="#6E7BFF" stop-opacity="' + (D ? 0.22 : 0.13) + '"/><stop offset="0.55" stop-color="#8B5CF6" stop-opacity="' + (D ? 0.09 : 0.05) + '"/><stop offset="1" stop-color="#3ED6C4" stop-opacity="' + (D ? 0.12 : 0.09) + '"/></linearGradient>');
  L.push('<linearGradient id="heroFill" x1="0" y1="0" x2="0.85" y2="1"><stop offset="0" stop-color="#6E7BFF" stop-opacity="' + (D ? 0.30 : 0.17) + '"/><stop offset="0.55" stop-color="#8B5CF6" stop-opacity="' + (D ? 0.12 : 0.07) + '"/><stop offset="1" stop-color="#3ED6C4" stop-opacity="' + (D ? 0.16 : 0.11) + '"/></linearGradient>');
  L.push('<radialGradient id="accentBrand" cx="0.04" cy="-0.12" r="0.62"><stop offset="0" stop-color="#6E7BFF" stop-opacity="' + (D ? 0.16 : 0.09) + '"/><stop offset="0.6" stop-color="#6E7BFF" stop-opacity="' + (D ? 0.04 : 0.02) + '"/><stop offset="1" stop-color="#6E7BFF" stop-opacity="0"/></radialGradient>');
  L.push('<radialGradient id="accentWarm" cx="0.04" cy="-0.12" r="0.66"><stop offset="0" stop-color="#FF9A62" stop-opacity="' + (D ? 0.22 : 0.16) + '"/><stop offset="0.55" stop-color="#F25C7A" stop-opacity="' + (D ? 0.08 : 0.05) + '"/><stop offset="1" stop-color="#F25C7A" stop-opacity="0"/></radialGradient>');
  L.push('<linearGradient id="warmTint" x1="0" y1="0" x2="0.85" y2="1"><stop offset="0" stop-color="#FF9A62" stop-opacity="' + (D ? 0.40 : 0.42) + '"/><stop offset="0.5" stop-color="#FFB27A" stop-opacity="' + (D ? 0.14 : 0.16) + '"/><stop offset="1" stop-color="#F25C7A" stop-opacity="' + (D ? 0.34 : 0.32) + '"/></linearGradient>');

  /* 描边：左上亮、右下隐，只画一圈但要有方向 */
  L.push('<linearGradient id="edgeGrad" x1="0" y1="0" x2="0.35" y2="1"><stop offset="0" stop-color="#FFFFFF" stop-opacity="' + (D ? 0.42 : 1) + '"/><stop offset="0.42" stop-color="#FFFFFF" stop-opacity="' + (D ? 0.14 : 0.75) + '"/><stop offset="1" stop-color="#FFFFFF" stop-opacity="' + (D ? 0.05 : 0.35) + '"/></linearGradient>');
  L.push('<linearGradient id="edgeDark" x1="0" y1="0" x2="0.35" y2="1"><stop offset="0" stop-color="#12141A" stop-opacity="' + (D ? 0 : 0.02) + '"/><stop offset="0.5" stop-color="#12141A" stop-opacity="' + (D ? 0 : 0.025) + '"/><stop offset="1" stop-color="#12141A" stop-opacity="' + (D ? 0 : 0.04) + '"/></linearGradient>');

  L.push('<linearGradient id="brandGrad" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="' + t.brand + '"/><stop offset="1" stop-color="' + t.brand2 + '"/></linearGradient>');
  L.push('<linearGradient id="fabGrad" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="' + t.brand + '"/><stop offset="1" stop-color="' + t.brand2 + '"/></linearGradient>');
  L.push('<linearGradient id="warmGrad" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FF9A62"/><stop offset="1" stop-color="#F25C7A"/></linearGradient>');
  L.push('<linearGradient id="areaFill" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="' + t.brand + '" stop-opacity="0.34"/><stop offset="0.42" stop-color="' + t.brand + '" stop-opacity="0.02"/><stop offset="1" stop-color="' + t.brand + '" stop-opacity="0"/></linearGradient>');
  L.push('<linearGradient id="barGrad" x1="0" y1="1" x2="0" y2="0"><stop offset="0" stop-color="' + t.brand + '" stop-opacity="0.30"/><stop offset="1" stop-color="' + t.brand + '" stop-opacity="1"/></linearGradient>');

  /* 投影：玻璃靠"离地感"而不是靠颜色 */
  L.push('<filter id="cardShadow" x="-35%" y="-35%" width="170%" height="180%"><feDropShadow dx="0" dy="10" stdDeviation="14" flood-color="' + (D ? "#000000" : "#1A1B22") + '" flood-opacity="' + (D ? 0.55 : 0.10) + '"/></filter>');
  L.push('<filter id="softShadow" x="-40%" y="-40%" width="180%" height="200%"><feDropShadow dx="0" dy="16" stdDeviation="20" flood-color="' + (D ? "#000000" : "#1A1B22") + '" flood-opacity="' + (D ? 0.68 : 0.14) + '"/></filter>');
  L.push('</defs>');
  return L.join("");
}

var _cid = 0;

/** 毛玻璃卡片：裁剪背景 → 模糊 → 提亮着色 → 顶部高光 → 单圈方向描边 */
export function glass(t, x, y, w, h, rx, opts) {
  opts = opts || {};
  var D = t.isDark;
  var radius = rx == null ? 24 : rx;
  var id = "fx" + (_cid++);
  // 亮色：奶白厚 tint（把背景压成乳白）；暗色：深色 scrim 压暗 + 少量白提亮（烟熏玻璃）
  var tint = opts.hero || opts.warm
    ? (D ? "rgba(255,255,255,0.085)" : "rgba(255,255,255,0.905)")
    : opts.strong ? (D ? "rgba(255,255,255,0.10)" : "rgba(255,255,255,0.92)")
    : (D ? "rgba(255,255,255,0.07)" : "rgba(255,255,255,0.84)");
  var scrim = D ? (opts.hero || opts.warm || opts.strong ? "rgba(9,11,16,0.70)" : "rgba(9,11,16,0.72)") : "";
  var accent = opts.warm ? "url(#accentWarm)" : (opts.hero && !D) ? "url(#accentBrand)" : "";
  var fr = D ? (opts.soft ? "frostSoftDark" : "frostDark") : (opts.soft ? "frostSoft" : "frost");
  var sh = opts.shadow === false ? "" : 'filter="url(#cardShadow)"';
  var clip = '<defs><clipPath id="' + id + '"><rect x="' + x + '" y="' + y + '" width="' + w + '" height="' + h + '" rx="' + radius + '"/></clipPath></defs>';
  var inner = '<g clip-path="url(#' + id + ')">'
    + (D ? '' : '<use href="#bd" filter="url(#' + fr + ')"/>')
    + '<rect x="' + x + '" y="' + y + '" width="' + w + '" height="' + h + '" filter="url(#grain)" opacity="' + (D ? 0 : 0.028) + '"/>'
    + (scrim ? '<rect x="' + x + '" y="' + y + '" width="' + w + '" height="' + h + '" fill="' + scrim + '"/>' : '')
    + '<rect x="' + x + '" y="' + y + '" width="' + w + '" height="' + h + '" fill="' + tint + '"/>'
    + (accent ? '<rect x="' + x + '" y="' + y + '" width="' + w + '" height="' + h + '" fill="' + accent + '"/>' : '')
    + (D ? '' : '<rect x="' + x + '" y="' + y + '" width="' + w + '" height="' + Math.round(h * 0.52) + '" fill="url(#sheenTop)"/>')
    + '<rect x="' + x + '" y="' + y + '" width="' + w + '" height="' + h + '" fill="url(#edgeDark)"/>'
    + '</g>';
  return clip + '<g ' + sh + '>' + inner
    + RS(x + 0.5, y + 0.5, w - 1, h - 1, radius, D ? "rgba(255,255,255,0.07)" : "url(#edgeGrad)")
    + '</g>';
}

export function statusBar(t) {
  var col = t.text, out = [];
  out.push(T({ x: 30, y: 38, t: "9:41", s: 15, w: 600, fill: col }));
  [3, 5.5, 8, 10.5].forEach(function (h, i) {
    out.push(R(292 + i * 4.5, 34 - h, 3, h, 1, col, 'opacity="0.9"'));
  });
  out.push(P("M322 27.6a9 9 0 0 1 11 0", col, 1.6));
  out.push(P("M324 31a5.6 5.6 0 0 1 7 0", col, 1.6));
  out.push(C(327.5, 34.4, 1.3, col));
  out.push(RS(340, 27, 22, 11, 3.4, t.isDark ? "rgba(255,255,255,0.45)" : "rgba(18,20,26,0.38)"));
  out.push(R(342, 29, 15, 7, 2, col, 'opacity="0.9"'));
  out.push(P("M363.5 30.4v4.2", col, 1.6, 'opacity="0.45"'));
  return out.join("");
}

export function homeBar(t) {
  return R(W / 2 - 67, H - 13, 134, 5, 2.5, t.isDark ? "rgba(255,255,255,0.5)" : "rgba(18,20,26,0.45)");
}

export const ICONS = {
  home: "M4 11.2 12 4.2l8 7M6.6 9.9V19.4h10.8V9.9",
  chart: "M6 19.2V11M12 19.2V4.8M18 19.2v-5.4",
  album: "M4 6.4h16v11.2H4zM4 15.2l4.2-3.6 3 2.6 3.2-3 5.6 5.2",
  heart: "M12 19.6c-1.6-1-6.6-4.4-6.6-8.6A3.7 3.7 0 0 1 12 8.3a3.7 3.7 0 0 1 6.6 2.7c0 4.2-5 7.6-6.6 8.6z",
  gear: "M4 9.2h4M13.6 9.2H20M4 14.8h6M15.6 14.8H20M11 6.6a2.6 2.6 0 1 1 0 5.2 2.6 2.6 0 0 1 0-5.2M13 12.2a2.6 2.6 0 1 1 0 5.2 2.6 2.6 0 0 1 0-5.2",
  plus: "M12 5.2v13.6M5.2 12h13.6",
  search: "M11 4.6a6.4 6.4 0 1 0 0 12.8 6.4 6.4 0 0 0 0-12.8zM15.8 15.8 20 20",
  chevR: "M9.6 5.6 15.4 12l-5.8 6.4",
  chevD: "M5.8 9.4 12 15.6l6.2-6.2",
  chevL: "M14.4 5.6 8.6 12l5.8 6.4",
  close: "M6.4 6.4 17.6 17.6M17.6 6.4 6.4 17.6",
  back: "M14.4 5.2 7.6 12l6.8 6.8",
  bell: "M6.6 17.4h10.8l-1.2-2.2V10a4.2 4.2 0 1 0-8.4 0v5.2zM10.4 19.6a1.7 1.7 0 0 0 3.2 0",
  wallet: "M4 8.2h16v10.2H4zM4 8.2 6.4 5h11.2l2.4 3.2M15.6 13.3h2.6",
  bowl: "M4 12.2h16a8 8 0 0 1-16 0zM7 7.6 8.6 4M11 7.6 12.6 4",
  car: "M5 16.4v1.6M19 16.4v1.6M4.4 16.4h15.2v-3.2l-1.8-4.6H6.2L4.4 13.2zM7.4 13.2h9.2",
  bag: "M6.2 8.4h11.6l-.9 10.4H7.1L6.2 8.4zM9.4 8.4V6.8a2.6 2.6 0 0 1 5.2 0v1.6",
  play: "M4.4 6.2h15.2v11.6H4.4zM10.4 9.6l4.6 2.6-4.6 2.6z",
  house: "M4.4 11.4 12 5.2l7.6 6.2M6.6 10.4v8.4h10.8v-8.4",
  medical: "M12 5.4v13.2M5.4 12h13.2",
  book: "M6 5.4h9.6a2.4 2.4 0 0 1 2.4 2.4v10.8H8.4A2.4 2.4 0 0 1 6 16.2zM9 9.2h6M9 12.6h6",
  dots: "M6.4 12h.02M12 12h.02M17.6 12h.02",
  backspace: "M8.4 5.6h9.8v12.8H8.4L3.4 12zM12 9.4 16 14M16 9.4 12 14",
  filter: "M4 6.4h16M7 12h10M10 17.6h4",
  edit: "M4.4 19.6l.8-4L15.6 5.2l3.2 3.2L8.4 18.8z",
  arrowUp: "M12 19V6M6.4 11.6 12 6l5.6 5.6",
  arrowDown: "M12 5v13M6.4 12.4 12 18l5.6-5.6",
  check: "M5.2 12.4 9.8 17l9-9.6",
  card: "M3.6 6.6h16.8v10.8H3.6zM3.6 10.4h16.8",
  gift: "M4.6 9.4h14.8v9.8H4.6zM4.6 9.4 6.8 5.4h10.4l2.2 4M12 9.4v9.8M9 5.4c-1.6 0-2.2-1.6-1-2.4 1.4-.9 3.2.6 4 2.4M15 5.4c1.6 0 2.2-1.6 1-2.4-1.4-.9-3.2.6-4 2.4",
  coin: "M12 3.8c4 0 7.2 1.6 7.2 3.6S16 11 12 11 4.8 9.4 4.8 7.4 8 3.8 12 3.8zM4.8 7.4v9.2c0 2 3.2 3.6 7.2 3.6s7.2-1.6 7.2-3.6V7.4",
  lock: "M6.4 11.2h11.2v8.4H6.4zM8.6 11.2V8.4a3.4 3.4 0 0 1 6.8 0v2.8",
  cloud: "M7.6 17.4h9.2a3.6 3.6 0 0 0 .4-7.2 5 5 0 0 0-9.6-1.2 3.4 3.4 0 0 0 0 8.4z",
  tag: "M4.4 6.6h8.2l7 5.4-7 5.4H4.4z",
  spark: "M12 4.2l1.9 4.7 4.7 1.9-4.7 1.9L12 17.4l-1.9-4.7L5.4 10.8l4.7-1.9z",
  calendar: "M4.6 6.6h14.8v12.2H4.6zM4.6 10.4h14.8M8.6 4.4v3.4M15.4 4.4v3.4",
  export: "M12 4.2v9.6M8.4 7.8 12 4.2l3.6 3.6M5.4 13.6v5.4h13.2v-5.4"
};

export function icon(name, x, y, size, color, sw, opts) {
  opts = opts || {};
  var s = size / 24;
  var d = ICONS[name] || ICONS.dots;
  var st = name === "dots" ? 'stroke-width="4.4"' : 'stroke-width=' + dq(sw || 1.8);
  var op = opts.opacity ? 'opacity=' + dq(opts.opacity) : "";
  return '<g transform="translate(' + x + ',' + y + ') scale(' + s + ')"><path d=' + dq(d) +
    ' fill="none" stroke=' + dq(color) + ' ' + st + ' stroke-linecap="round" stroke-linejoin="round" ' + op + '/></g>';
}

export function iconBadge(cx, cy, r, bg, name, fg, isz, sw) {
  isz = isz || 20;
  return C(cx, cy, r, bg) + icon(name, cx - isz / 2, cy - isz / 2, isz, fg, sw || 1.8);
}

export function frame(t, body, extraDefs) {
  var grainOpacity = t.isDark ? 0.028 : 0.022;
  return '<svg xmlns="http://www.w3.org/2000/svg" width="' + W + '" height="' + H +
    '" viewBox="0 0 ' + W + ' ' + H + '" fill="none">' + defs(t) + (extraDefs || "") +
    '<use href="#bd"/>' + body +
    '<rect width="100%" height="100%" filter="url(#grain)" opacity="' + grainOpacity + '"/>' +
    '</svg>';
}
