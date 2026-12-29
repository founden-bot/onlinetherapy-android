/**
 * Writes the cases the Android app's scoring is checked against: random answers, scored by the site's own code. Run it after
 * ios/tools/export-tests.mts, from apps/app:
 *   npx tsx --tsconfig ./tsconfig.json --require ./scripts/allow-server-only.cjs ../../android/tools/vectors.mts
 */
import { readFileSync, writeFileSync } from "node:fs";
import { INSTRUMENTS } from "../../apps/shared/data/mental-health-tests";
import { bandOf, itemPoints, pcl5Clusters } from "../../apps/app/src/lib/glp1/test-scoring";

const shown = Object.keys(JSON.parse(readFileSync(new URL("../../ios/App/tests.json", import.meta.url), "utf8")).instruments);
let seed = 20261229;
const random = () => (seed = (seed * 48271) % 2147483647) / 2147483647;
const cases = shown.flatMap((key) => {
  const ins = INSTRUMENTS[key as keyof typeof INSTRUMENTS];
  const values = ins.options.map((o) => o.value);
  const sets = [...values.map((v) => ins.items.map(() => v)), ...Array.from({ length: 60 }, () => {
    // Some sets lean low and some high, so every band is met.
    const lean = random();
    return ins.items.map(() => values[Math.min(values.length - 1, Math.floor(((random() + lean) / 2) * values.length))]);
  })];
  return sets.map((answers) => {
    const score = ins.items.reduce((sum, item, i) => sum + itemPoints(item, answers[i]), 0);
    return { key, answers, score, band: bandOf(ins, score).label, ...(key === "pcl-5" ? { pattern: pcl5Clusters(answers).met } : {}) };
  });
});
writeFileSync(new URL("../app/src/test/resources/vectors.json", import.meta.url), JSON.stringify(cases) + "\n");
console.log(cases.length, "cases,", shown.length, "questionnaires,", new Set(cases.map((c) => c.key + c.band)).size, "bands met");
