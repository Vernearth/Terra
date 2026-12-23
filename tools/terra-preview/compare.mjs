#!/usr/bin/env node
// Compares the terrain of two versions of the plugin, or of a pack. Run the preview with '#' (or '#PREFIX') for each, then:
//   node tools/terra-preview/compare.mjs <folder of the first> <folder of the second>
// Differences under a billionth are rounding. It ends with code 1 when a biome changed.
import fs from "node:fs";
import path from "node:path";

const [, , first, second] = process.argv;
if (!first || !second) { console.error("use: compare.mjs <first folder> <second folder>"); process.exit(1); }

function read(folder) {
  const data = fs.readFileSync(path.join(folder, "fingerprint.bin")), biomes = new Map();
  for (let at = 0; at < data.length;) {
    const letters = data.readUInt16BE(at), id = data.toString("utf8", at + 2, at + 2 + letters);
    at += 2 + letters;
    const count = data.readInt32BE(at), values = new Float64Array(count);
    at += 4;
    for (let i = 0; i < count; i++, at += 8) values[i] = data.readDoubleBE(at);
    biomes.set(id, values);
  }
  const report = JSON.parse(fs.readFileSync(path.join(folder, "report.json"), "utf8"));
  return { biomes, ms: Object.values(report.biomes).find((b) => b.ms)?.ms ?? {} };
}

const a = read(first), b = read(second);
let changed = 0, rounding = 0;
for (const [id, was] of a.biomes) {
  const is = b.biomes.get(id);
  if (!is) { console.log(`- ${id} is gone`); changed++; continue; }
  let most = 0, count = 0, flips = 0;
  for (let i = 0; i < Math.max(was.length, is.length); i++) {
    if (was[i] === is[i] || (Number.isNaN(was[i]) && Number.isNaN(is[i]))) continue;
    const difference = Math.abs(was[i] - is[i]) / Math.max(1, Math.abs(was[i]));
    if (!(difference <= 1e-9)) count++;
    if (!(was[i] > 0) !== !(is[i] > 0)) flips++;
    most = Number.isNaN(difference) ? Infinity : Math.max(most, difference);
  }
  if (count) { changed++; console.log(`✗ ${id}: ${count} of ${was.length} values differ, by up to ${most.toPrecision(3)}; ${flips} go from ground to air or back`); }
  else if (most) rounding++;
}
for (const id of b.biomes.keys()) if (!a.biomes.has(id)) console.log(`+ ${id} is new`);

const both = Object.keys(a.ms).filter((id) => b.ms[id] && !id.startsWith("("));
const total = (ms) => both.reduce((sum, id) => sum + ms[id], 0);
console.log(`${changed ? "✗" : "✓"} ${a.biomes.size - changed} of ${a.biomes.size} the same (${rounding} but for rounding)`);
if (both.length) {
  console.log(`  noise of a chunk: ${(total(a.ms) / both.length).toFixed(3)} ms before, ${(total(b.ms) / both.length).toFixed(3)} ms now: ${(total(a.ms) / total(b.ms)).toFixed(2)}x`);
  const [was, is] = [a.ms["(whole chunk)"], b.ms["(whole chunk)"]];
  if (was && is) console.log(`  a whole chunk, with borders and blocks: ${was.toFixed(2)} ms before, ${is.toFixed(2)} ms now: ${(was / is).toFixed(2)}x`);
  const ratio = both.map((id) => [id, a.ms[id] / b.ms[id]]).sort((x, y) => x[1] - y[1]);
  const show = (list) => list.map(([id, r]) => `${id} ${r.toFixed(2)}x (${b.ms[id].toFixed(2)} ms)`).join(", ");
  console.log(`  least: ${show(ratio.slice(0, 4))}\n  most: ${show(ratio.slice(-4).reverse())}`);
}
process.exit(changed ? 1 : 0);
