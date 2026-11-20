// Kiểm tra mọi ngôn ngữ có đủ file và đủ key như tiếng Việt (ngôn ngữ gốc).
import { readdirSync, readFileSync, existsSync } from 'node:fs';
import { join } from 'node:path';

const root = new URL('../src/i18n/locales/', import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1');
const BASE = 'vi';
const langs = readdirSync(root);

function flatten(obj, prefix = '') {
  return Object.entries(obj).flatMap(([k, v]) =>
    v && typeof v === 'object' ? flatten(v, `${prefix}${k}.`) : [`${prefix}${k}`],
  );
}

let errors = 0;
const namespaces = readdirSync(join(root, BASE)).filter((f) => f.endsWith('.json'));
for (const lang of langs.filter((l) => l !== BASE)) {
  for (const ns of namespaces) {
    const file = join(root, lang, ns);
    if (!existsSync(file)) {
      console.error(`THIẾU FILE: ${lang}/${ns}`);
      errors++;
      continue;
    }
    const base = new Set(flatten(JSON.parse(readFileSync(join(root, BASE, ns), 'utf8'))));
    const other = new Set(flatten(JSON.parse(readFileSync(file, 'utf8'))));
    for (const k of base) if (!other.has(k)) (console.error(`THIẾU KEY: ${lang}/${ns} → ${k}`), errors++);
    for (const k of other) if (!base.has(k)) (console.error(`THỪA KEY: ${lang}/${ns} → ${k}`), errors++);
  }
}
if (errors) process.exit(1);
console.log(`i18n OK (${langs.join(', ')})`);
