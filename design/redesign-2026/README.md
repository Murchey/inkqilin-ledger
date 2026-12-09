# Liquid Ink 2.0 · 墨麒麟记账界面改造提案

本目录是「界面现代化改造」的完整提案，不改动任何业务代码，可用于评审、对齐与后续实施。

## 目录

| 路径 | 内容 |
|------|------|
| `index.html` | 预览页，浏览器直接打开即可看到全部效果图（推荐入口） |
| `PLAN.md` | **改造计划大纲**：现状评估、方向选型、设计 token、毛玻璃材质规范与 Compose 分级实现、组件清单、分模块清单、4 阶段路线、验收与风险 |
| `svg/` | 12 张效果图 SVG（亮暗成对，暗色为主场景）（可直接嵌入文档、Issue、评审稿） |
| `preview/` | 由 Chrome 渲染的 PNG（@2x），用于快速查看 |
| `screens/` | 效果图源码：每个模块一个 `.mjs`，示例数据可改 |
| `tools/kit.mjs` | 设计 token 与绘图基元（色板、字阶、圆角、图标、状态栏等），**效果图的数值即规范值** |
| `tools/gen.mjs` | 生成全部 SVG |

## 效果图清单

| 文件 | 主题 | 内容 |
|------|------|------|
| 01-home-dark.svg | 暗 · Deep Ink | 首页（主姿态） |
| 02-home-light.svg | 亮 · Paper | 首页（亮暗同源验证） |
| 03-add-transaction.svg | 暗 | 记一笔 |
| 04-statistics.svg | 亮 | 统计 |
| 05-assets.svg | 亮 | 资产管理 |
| 06-renqing.svg | 亮 | 人情账本 |
| 07-settings.svg | 亮 | 设置 |
| 08-design-system.svg | 暗 | 设计系统基线板 |
| 09-statistics-dark.svg | 暗 | 统计 |
| 10-assets-dark.svg | 暗 | 资产管理 |
| 11-renqing-dark.svg | 暗 | 人情账本 |
| 12-settings-dark.svg | 暗 | 设置（质感基准） |

## 重新生成

需要 Node 18+：

    cd design/redesign-2026
    node tools/gen.mjs

生成的 SVG 输出到 `svg/`。修改 `screens/*.mjs` 里的示例数据（如金额、分类、事件）即可换一份演示内容，版式与 token 保持不变。

## 与现有代码的关系

- 现有实现是 Compose + Material 3、Apple HIG 基线，规范文档在 `developDocs/UI_STANDARD.md`。
- 本提案在其之上重构 token 与组件层，落地后应把 `PLAN.md` 的第 4、5 章回写进 `UI_STANDARD.md`。
- 数据库、备份、导入导出、通知监听、桌面小组件的逻辑不在改造范围内。
