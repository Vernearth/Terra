#!/usr/bin/env node
// Shows biomes of a Terra pack without a server: a sheet of pictures, measures and what to fix.
//   node tools/terra-preview/preview.mjs <pack> BIOME [BIOME...] [--out folder] [--seed n] [--build]
//   node tools/terra-preview/preview.mjs <pack>                      only loads the pack and lists its problems
//   An id that starts with @ shows structures up close instead: @CLAW_TREE for CLAW_TREE_1, CLAW_TREE_2...
//   ^x,z,chunks,direction,up,down,fov shows the landscape as it is in the world, from there (,bare: without plants).
//   *x,z,chunks,photos inspects a landscape: finds loose water, thin walls, too high walls, rivers without an end, blocks and borders that
//     taste.json does not want, and photographs the worst of each from all sides, from above, as a player and cut with a ruler.
//   =x,z,chunks,direction,up,down,fov|NAME:stone*5,andesite*2|NAME:... shows the same view with other rock, to choose before building.
//   The first use starts the game (half a minute) and leaves it open for the next ones; it closes alone after 20 minutes without use, and
//     starts again when Terra was built or Nexo changed. A changed pack is loaded again. --stop closes it, --once closes it after this use.
//   %BIOME draws every variable of its terrain expression; # writes the terrain of the pack in numbers for compare.mjs.
// <pack> is a folder, or the name of one in packs/.
import { spawn, spawnSync } from "node:child_process";
import crypto from "node:crypto";
import fs from "node:fs";
import net from "node:net";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";

const HERE = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(HERE, "../..");
const stop = (text) => { console.error(`✗ ${text}`); process.exit(1); };

const names = [], options = {};
for (let i = 2; i < process.argv.length; i++) {
  const arg = process.argv[i];
  if (["--build", "--stop", "--once"].includes(arg)) options[arg.slice(2)] = true;
  else if (arg.startsWith("--")) options[arg.slice(2)] = process.argv[++i];
  else names.push(arg);
}
if (!names.length && !options.stop) stop("use: preview.mjs <pack> BIOME [BIOME...] [--out folder] [--seed n] [--build]");

const pack = options.stop && !names.length ? "-" : [names[0], path.join(ROOT, "packs", names[0])].map((p) => path.resolve(p)).find((p) => fs.existsSync(path.join(p, "pack.yml")));
if (!pack) stop(`there is no pack.yml in ${names[0]} nor in packs/${names[0]}`);

// This repository. Another one: TERRA_REPO.
const repo = process.env.TERRA_REPO || ROOT;
const jdk = [process.env.JAVA_HOME_25, process.env.JAVA_HOME]
  .find((p) => p && fs.existsSync(path.join(p, "release")) && /JAVA_VERSION="2[5-9]/.test(fs.readFileSync(path.join(p, "release"), "utf8")));
if (!jdk) stop("JDK 25 was not found: set JAVA_HOME_25");

const setup = path.join(repo, "platforms/bukkit/build/preview");
if (options.build || !fs.existsSync(path.join(setup, "jar.txt"))) {
  console.log("Building Terra and the preview (about a minute)...");
  const env = { ...process.env, JAVA_HOME: jdk, PLUGIN_DESTINATION: process.env.PLUGIN_DESTINATION || path.join(setup, "jar") };
  const build = spawnSync(path.join(repo, process.platform === "win32" ? "gradlew.bat" : "gradlew"), ["shadowJar", ":platforms:bukkit:previewSetup", "--no-configuration-cache", "--console=plain", "-q"],
    { cwd: repo, env, shell: process.platform === "win32", encoding: "utf8", maxBuffer: 1 << 28 });
  if (build.status !== 0) stop(`the build failed:\n${(build.stdout + build.stderr).split("\n").filter((l) => /error:|wrong|FAILED/.test(l)).slice(0, 12).join("\n")}`);
}

/** The newest client of the game on this computer, for the models and textures. */
function client() {
  if (options.client) return options.client;
  const folder = path.join(process.env.APPDATA || path.join(os.homedir(), ".."), ".minecraft/versions");
  if (!fs.existsSync(folder)) return "-";
  const found = fs.readdirSync(folder).filter((v) => /^\d+\.\d+/.test(v)).map((v) => path.join(folder, v, `${v}.jar`)).filter((p) => fs.existsSync(p) && fs.statSync(p).size > 5e6);
  const order = (p) => path.basename(p, ".jar").split(/[.-]/).map((n) => (/^\d+$/.test(n) ? n.padStart(4, "0") : n === "snapshot" ? "  a" : n === "rc" ? "  c" : "  b")).join(".");
  return found.filter((p) => /^(2[6-9]|[3-9]\d)\./.test(path.basename(p))).sort((a, b) => (order(a) < order(b) ? -1 : 1)).pop() || found.sort((a, b) => fs.statSync(a).mtimeMs - fs.statSync(b).mtimeMs).pop() || "-";
}
const nexo = options.nexo || "-";
const setupOf = (name) => fs.readFileSync(path.join(setup, name), "utf8").trim();
const alive = (pid) => { try { process.kill(pid, 0); return true; } catch (e) { return e.code === "EPERM"; } };

/** What the open preview was made from: another build of Terra, other Nexo configs or another client need a new one. */
function version() {
  const hash = crypto.createHash("sha1");
  const add = (p) => {
    const stat = fs.statSync(p, { throwIfNoEntry: false });
    if (!stat) return;
    if (!stat.isDirectory()) hash.update(`${p} ${stat.size} ${stat.mtimeMs}\n`);
    else for (const name of fs.readdirSync(p).sort()) add(path.join(p, name));
  };
  hash.update(setupOf("classpath.txt") + jdk + nexo);
  for (const p of setupOf("classpath.txt").split(path.delimiter)) if (ours(p)) add(p);
  add(client());
  if (nexo !== "-") add(path.join(nexo, "items"));
  return hash.digest("hex");
}
const ours = (p) => path.resolve(p).toLowerCase().startsWith(path.resolve(repo).toLowerCase());

const temp = os.tmpdir();
const state = path.join(temp, `terra-preview-open-${crypto.createHash("sha1").update(path.resolve(repo)).digest("hex").slice(0, 10)}.json`);
const opened = () => { try { return JSON.parse(fs.readFileSync(state, "utf8")); } catch { return null; } };

/** Sends something to the open preview: resolves to its answer, or to null when there is none. */
const ask = (open, what) => new Promise((resolve, reject) => {
  let text = "", there = false;
  const socket = net.connect(open.port, "127.0.0.1", () => { there = true; socket.write(`${JSON.stringify({ password: open.password, ...what })}\n`); });
  socket.setEncoding("utf8");
  socket.on("data", (part) => { text += part; });
  socket.on("error", (e) => (there ? reject(e) : resolve(null)));
  socket.on("end", () => { try { resolve(JSON.parse(text)); } catch { resolve(null); } });
});

/** Starts one. It works with copies, so that Terra can be built and packs edited while it is open. */
async function open(is) {
  // Folders of the ones that closed
  for (const name of fs.readdirSync(temp)) {
    const found = /^terra-preview-(\d+)$/.exec(name);
    if (!found) continue;
    const folder = path.join(temp, name), pid = path.join(folder, "pid");
    if (alive(Number(found[1])) || (fs.existsSync(pid) && alive(Number(fs.readFileSync(pid, "utf8"))))) continue;
    try { fs.rmSync(folder, { recursive: true, force: true }); } catch { /* somebody still reads it: next time */ }
  }
  const work = path.join(temp, `terra-preview-${process.pid}`);
  fs.mkdirSync(path.join(work, "packs"), { recursive: true });
  const classpath = setupOf("classpath.txt").split(path.delimiter).map((p, i) => {
    if (!ours(p)) return p;
    const copy = path.join(work, "classes", `${i}-${path.basename(p)}`);
    fs.cpSync(p, copy, { recursive: true });
    return copy;
  });
  spawnSync(path.join(jdk, "bin/jar"), ["xf", setupOf("jar.txt"), "addons"], { cwd: work });
  if (!fs.existsSync(path.join(work, "addons"))) stop(`no addons in ${setupOf("jar.txt")}: run again with --build`);
  const quote = (text) => `"${String(text).replaceAll("\\", "/")}"`, password = crypto.randomBytes(16).toString("hex");
  fs.writeFileSync(path.join(work, "args"), ["-cp", quote(classpath.join(path.delimiter)), "-Xmx7g", "-XX:MinHeapFreeRatio=5", "-XX:MaxHeapFreeRatio=20",
    quote(`-Dpreview.taste=${path.join(HERE, "taste.json")}`), "--enable-native-access=ALL-UNNAMED", "-Djava.awt.headless=true", "--sun-misc-unsafe-memory-access=allow",
    "com.dfsek.terra.bukkit.preview.Main", ...[work, client(), nexo, password].map(quote)].join("\n"), { mode: 0o600 });
  const log = path.join(work, "log.txt"), to = fs.openSync(log, "w");
  const java = spawn(path.join(jdk, "bin/java"), [`@${path.join(work, "args")}`], { cwd: work, detached: true, windowsHide: true, stdio: ["ignore", to, to] });
  fs.writeFileSync(path.join(work, "pid"), String(java.pid));
  let closed = false;
  java.on("exit", () => { closed = true; });
  for (const until = Date.now() + 300000; !fs.existsSync(path.join(work, "port")); ) {
    if (closed || Date.now() > until) stop(`the preview did not start. The end of ${log}:\n${fs.readFileSync(log, "utf8").trim().split("\n").slice(-12).join("\n")}`);
    await new Promise((resolve) => setTimeout(resolve, 100));
  }
  java.unref();
  const made = { is, password, pid: java.pid, port: Number(fs.readFileSync(path.join(work, "port"), "utf8")) };
  fs.writeFileSync(state, JSON.stringify(made), { mode: 0o600 });
  return made;
}

if (options.stop) {
  const open = opened();
  if (open) await ask(open, { quit: true });
  fs.rmSync(state, { force: true });
  console.log("The preview is closed.");
  process.exit(0);
}

const out = path.resolve(options.out || path.join(ROOT, "build/preview", path.basename(pack)));
fs.mkdirSync(out, { recursive: true });

fs.rmSync(path.join(out, "report.json"), { force: true });
const began = Date.now(), is = version();
const job = { pack, out, seed: options.seed || "77", names: names.slice(1) };
let now = opened(), answer = null;
if (now && now.is !== is) {
  await ask(now, { quit: true });
  now = null;
}
if (now) answer = await ask(now, job).catch((e) => stop(`the preview closed in the middle: ${e.message}`));
if (!answer) {
  now = await open(is);
  answer = await ask(now, job).catch((e) => stop(`the preview closed in the middle: ${e.message}`));
}
if (options.once) await ask(now, { quit: true });
const log = path.join(out, "preview.log"), text = answer ? answer.log : "no answer";
fs.writeFileSync(log, text);
if (!answer?.done || !fs.existsSync(path.join(out, "report.json"))) stop(`the preview stopped. The end of ${log}:\n${text.trim().split("\n").slice(-12).join("\n")}`);
for (const line of text.split("\n")) if (line.startsWith("WARNING")) console.log(line);

const report = JSON.parse(fs.readFileSync(path.join(out, "report.json"), "utf8"));
console.log(`${path.basename(pack)}: ${report.loaded ? "loaded" : "DID NOT LOAD"}, ${report.problems.length} problem(s), ${((Date.now() - began) / 1000).toFixed(0)}s`);
for (const problem of report.problems.slice(0, 6)) console.log(`\n${problem}`);
if (report.problems.length > 6) console.log(`\n... ${report.problems.length - 6} more in ${path.join(out, "report.json")}`);
for (const [id, biome] of Object.entries(report.biomes)) {
  console.log(`\n== ${id}`);
  for (const note of biome.notes) console.log(`  ${{ FAIL: "✗", WARN: "⚠", OK: "✓" }[note.level]} ${note.text}`);
  if (biome.image) console.log(`  image ${biome.image}`);
}
process.exit(report.loaded && !Object.values(report.biomes).some((b) => b.notes.some((n) => n.level === "FAIL")) ? 0 : 2);
