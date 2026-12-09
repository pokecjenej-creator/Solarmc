import { test } from "node:test";
import assert from "node:assert/strict";
import { releaseView, stableDownloads } from "./releases.ts";

test("stable names for the .deb and the Mac disk images", () => {
  assert.deepEqual(stableDownloads("1.0.44", ["windows-x86_64", "linux-x86_64", "macos-aarch64", "macos-x86_64"]), [
    ["SolarClient-1.0.44-amd64.deb", "SolarClient-amd64.deb"],
    ["SolarClient-1.0.44-aarch64.dmg", "SolarClient-aarch64.dmg"],
    ["SolarClient-1.0.44-x86_64.dmg", "SolarClient-x86_64.dmg"],
  ]);
  assert.deepEqual(stableDownloads("1.0.44", ["windows-x86_64"]), []);
});

test("the website sees which systems a release has", () => {
  const v = releaseView({ version: "1.0.44", notes: "- New", date: "2026-12-09T10:00:00Z", banner: null, platforms: { "windows-x86_64": {}, "macos-aarch64": {} } });
  assert.equal(v.date, "2026-12-09T10:00:00.000Z");
  assert.deepEqual([v.windows, v.linux, v.macos], [true, false, true]);
});
