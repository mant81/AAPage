import assert from "node:assert/strict";
import * as fs from "node:fs/promises";

const audits = JSON.parse(
  await fs.readFile("build/interaction-audit.json", "utf8"),
);
function color(value) {
  const match = /rgba?\(([^)]+)\)/.exec(value || "");
  if (!match) return null;
  const values = match[1].split(",").map(Number);
  return [...values.slice(0, 3), values[3] ?? 1];
}
function blend(a, b) {
  return [...a.slice(0, 3).map((x, i) => x * a[3] + b[i] * (1 - a[3])), 1];
}
function luminance(c) {
  return c
    .slice(0, 3)
    .map((x) => {
      const v = x / 255;
      return v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4;
    })
    .reduce((sum, v, i) => sum + v * [0.2126, 0.7152, 0.0722][i], 0);
}
function ratio(a, b) {
  const [low, high] = [luminance(a), luminance(b)].sort((x, y) => x - y);
  return (high + 0.05) / (low + 0.05);
}
const groups = new Map();
for (const state of audits)
  for (const rule of state.incomplete) {
    if (rule.id !== "color-contrast") continue;
    for (const node of rule.details || []) {
      const appearance = node.appearance;
      assert.ok(appearance, "Missing actual computed styles");
      let backgrounds = [[255, 255, 255, 1]],
        manual = false;
      for (const layer of [...appearance.backgrounds].reverse()) {
        if (layer.opacity !== "1") manual = true;
        const base = color(layer.color);
        if (base) backgrounds = backgrounds.map((b) => blend(base, b));
        const image = layer.image;
        if (image !== "none") {
          if (!image.startsWith("linear-gradient(")) manual = true;
          const stops = [...image.matchAll(/rgba?\([^)]+\)/g)].map((m) =>
            color(m[0]),
          );
          if (!stops.length) manual = true;
          // Endpoint bounds are sufficient only when all RGB channels move in one direction.
          for (let i = 1; i < stops.length; i++) {
            const deltas = stops[i]
              .slice(0, 3)
              .map((v, j) => v - stops[i - 1][j]);
            if (deltas.some((x) => x < 0) && deltas.some((x) => x > 0))
              manual = true;
          }
          if (stops.length)
            backgrounds = stops.flatMap((c) =>
              backgrounds.map((b) => blend(c, b)),
            );
        }
      }
      const size = parseFloat(appearance.fontSize),
        weight =
          appearance.fontWeight === "bold"
            ? 700
            : Number(appearance.fontWeight),
        threshold = size >= 24 || (size >= 18.66 && weight >= 700) ? 3 : 4.5;
      const minimum = Math.min(
        ...backgrounds.map((b) => ratio(color(appearance.color), b)),
      );
      const key = JSON.stringify([
        appearance.color,
        backgrounds,
        threshold,
        manual,
      ]);
      if (!groups.has(key))
        groups.set(key, {
          foreground: appearance.color,
          backgrounds,
          threshold,
          minimumRatio: +minimum.toFixed(3),
          status: manual
            ? "MANUAL_BACKGROUND"
            : minimum >= threshold
              ? "PASS_BOUND"
              : "FAIL_BOUND",
          example: node.target,
          states: [],
        });
      const group = groups.get(key);
      if (!group.states.includes(state.label)) group.states.push(state.label);
    }
  }
const result = {
  method:
    "WCAG relative luminance; actual computed CSS, alpha compositing, monotone linear-gradient endpoint bounds; conic/pseudo geometry remains manual",
  groups: [...groups.values()],
};
await fs.writeFile(
  "build/contrast-review.json",
  JSON.stringify(result, null, 2),
);
assert.deepEqual(
  result.groups.filter((g) => g.status === "FAIL_BOUND"),
  [],
  "Computed contrast remains below AA bound",
);
console.log(
  "CONTRAST_REVIEW=" +
    JSON.stringify({
      groups: result.groups.length,
      passedBounds: result.groups.filter((g) => g.status === "PASS_BOUND")
        .length,
      manualBackgrounds: result.groups.filter(
        (g) => g.status === "MANUAL_BACKGROUND",
      ).length,
    }),
);
