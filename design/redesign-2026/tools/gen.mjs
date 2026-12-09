import { frame, THEMES } from "../tools/kit.mjs";
import { homeScreen } from "../screens/home.mjs";
import { addScreen } from "../screens/add-transaction.mjs";
import { statsScreen } from "../screens/statistics.mjs";
import { assetsScreen } from "../screens/assets.mjs";
import { renqingScreen } from "../screens/renqing.mjs";
import { settingsScreen } from "../screens/settings.mjs";
import { designSheet } from "../screens/design-system.mjs";
import { writeFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const __d = dirname(fileURLToPath(import.meta.url));
const out = resolve(__d, "..", "svg");

const jobs = [
  ["01-home-dark", THEMES.dark, homeScreen],
  ["02-home-light", THEMES.light, homeScreen],
  ["03-add-transaction", THEMES.dark, addScreen],
  ["04-statistics", THEMES.light, statsScreen],
  ["05-assets", THEMES.light, assetsScreen],
  ["06-renqing", THEMES.light, renqingScreen],
  ["07-settings", THEMES.light, settingsScreen],
  ["09-statistics-dark", THEMES.dark, statsScreen],
  ["10-assets-dark", THEMES.dark, assetsScreen],
  ["11-renqing-dark", THEMES.dark, renqingScreen],
  ["12-settings-dark", THEMES.dark, settingsScreen]
];
for (const [name, theme, fn] of jobs) {
  writeFileSync(out + "/" + name + ".svg", frame(theme, fn(theme)));
  console.log("wrote " + name + ".svg");
}
writeFileSync(out + "/08-design-system.svg", designSheet());
console.log("wrote 08-design-system.svg");
