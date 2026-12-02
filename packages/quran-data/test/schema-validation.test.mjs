import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import test from "node:test";
import Ajv2020 from "ajv/dist/2020.js";

const here = dirname(fileURLToPath(import.meta.url));
const schemaDirectory = resolve(here, "../schemas");
const ajv = new Ajv2020({ allErrors: true, strict: true });

async function loadSchema(fileName) {
  return JSON.parse(await readFile(resolve(schemaDirectory, fileName), "utf8"));
}

const cases = [
  { name: "surah accepts synthetic metadata", schema: "surah.schema.json", valid: true, instance: { number: 1, name_ar: "اسم اختباري", ayah_count: 1 } },
  { name: "surah rejects an out-of-range number", schema: "surah.schema.json", valid: false, instance: { number: 115, name_ar: "اسم اختباري", ayah_count: 1 } },
  { name: "ayah accepts a synthetic placeholder", schema: "ayah.schema.json", valid: true, instance: { id: "001:001", surah_number: 1, ayah_number: 1, text_uthmani: "SYNTHETIC_PLACEHOLDER_NOT_QURANIC_TEXT" } },
  { name: "ayah rejects an invalid identifier", schema: "ayah.schema.json", valid: false, instance: { id: "1-1", surah_number: 1, ayah_number: 1, text_uthmani: "SYNTHETIC_PLACEHOLDER_NOT_QURANIC_TEXT" } },
  { name: "tafsir accepts a synthetic placeholder", schema: "tafsir-entry.schema.json", valid: true, instance: { id: "SYNTHETIC-1", tafsir_id: "synthetic-source", surah_number: 1, ayah_number: 1, text: "SYNTHETIC_PLACEHOLDER_NOT_TAFSIR", source_version: "SYNTHETIC_TEST_VERSION" } },
  { name: "tafsir requires a source version", schema: "tafsir-entry.schema.json", valid: false, instance: { id: "SYNTHETIC-1", tafsir_id: "synthetic-source", surah_number: 1, ayah_number: 1, text: "SYNTHETIC_PLACEHOLDER_NOT_TAFSIR" } }
];

const schemaCache = new Map();
for (const item of cases) {
  test(item.name, async () => {
    if (!schemaCache.has(item.schema)) schemaCache.set(item.schema, await loadSchema(item.schema));
    const validate = ajv.compile(schemaCache.get(item.schema));
    assert.equal(validate(item.instance), item.valid, JSON.stringify(validate.errors));
  });
}
