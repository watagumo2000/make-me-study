/**
 * content/packs/*.json から content/index.json（配信しているパックの一覧）を作る。
 * アプリはこの一覧の sha256 を見て、変わったパックだけをダウンロードする。
 *
 *   node content/scripts/build-index.ts          # index.json を書き直す
 *   node content/scripts/build-index.ts --check  # index.json が最新か確かめる（CI 用。古ければ失敗）
 *
 * Node.js 23.6 以降は .ts をそのまま実行できる（型を取り除いて動かす）。
 */
import { createHash } from "node:crypto";
import { readdirSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

interface PackEntry {
  packId: string;
  path: string;
  sha256: string;
}

interface PackIndex {
  schemaVersion: 1;
  packs: PackEntry[];
}

const contentDir = join(dirname(fileURLToPath(import.meta.url)), "..");
const packsDir = join(contentDir, "packs");
const indexPath = join(contentDir, "index.json");
const PACK_ID = /^[a-z0-9][a-z0-9-]{0,63}$/;

function buildIndex(): PackIndex {
  const files = readdirSync(packsDir)
    .filter((name) => name.endsWith(".json"))
    .sort();
  const packs = files.map((name): PackEntry => {
    const bytes = readFileSync(join(packsDir, name));
    const { packId } = JSON.parse(bytes.toString("utf8")) as { packId: string };
    if (!PACK_ID.test(packId)) throw new Error(`${name}: packId に使えない文字がある: ${packId}`);
    if (`${packId}.json` !== name) throw new Error(`${name}: ファイル名は packId と同じにする（${packId}.json）`);
    return { packId, path: `packs/${name}`, sha256: createHash("sha256").update(bytes).digest("hex") };
  });
  return { schemaVersion: 1, packs };
}

const text = `${JSON.stringify(buildIndex(), null, 2)}\n`;

if (process.argv.includes("--check")) {
  const current = readFileSync(indexPath, "utf8");
  if (current !== text) {
    console.error("content/index.json が古い。node content/scripts/build-index.ts を実行してコミットする");
    process.exit(1);
  }
  console.log("content/index.json は最新");
} else {
  writeFileSync(indexPath, text);
  console.log(`content/index.json を書き直した（パック ${JSON.parse(text).packs.length} 個）`);
}
