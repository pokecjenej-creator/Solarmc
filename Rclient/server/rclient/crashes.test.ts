// Run: node --test Rclient/server/rclient/crashes.test.ts   (Node 24 strips the types)
import { test } from "node:test";
import assert from "node:assert/strict";
import { checkCrash, cleanVersion, clientIp, crashSummary } from "./crashes.ts";
import { checkShotSize, SHOT_ID, shotId } from "./screenshots.ts";

const REPORT = `---- Minecraft Crash Report ----
// Who set us up the TNT?

Time: 2026-11-29 18:02:11
Description: Unexpected error

java.lang.NullPointerException: Cannot invoke "Object.toString()" because "x" is null
\tat dev.example.Foo.bar(Foo.java:12)
`;

test("summary is the description plus the exception", () => {
  assert.equal(crashSummary(REPORT), 'Unexpected error — java.lang.NullPointerException: Cannot invoke "Object.toString()" because "x" is null');
});

test("summary falls back to the first real line and is capped", () => {
  assert.equal(crashSummary("---- Minecraft Crash Report ----\n// joke\nsomething broke"), "something broke");
  assert.equal(crashSummary("Description: " + "x".repeat(400)).length, 200);
});

test("versions are cleaned", () => {
  assert.equal(cleanVersion("1.21.11"), "1.21.11");
  assert.equal(cleanVersion("1.2.0+build.5"), "1.2.0+build.5");
  assert.equal(cleanVersion("<script>"), "unknown");
  assert.equal(cleanVersion(undefined), "unknown");
});

test("crash input is validated", () => {
  const c = checkCrash({ body: REPORT, version: "1.2.0", mc_version: "1.21.4", mods: "fabric-api" });
  assert.equal(c.version, "1.2.0");
  assert.equal(c.mcVersion, "1.21.4");
  assert.equal(c.mods, "fabric-api");
  assert.throws(() => checkCrash({ body: "" }), /empty/);
  assert.throws(() => checkCrash({ body: "hello" }), /isn't a Minecraft crash report/);
  assert.throws(() => checkCrash({ body: "Crash Report " + "x".repeat(300 * 1024) }), /too big/);
  assert.equal(checkCrash({ body: REPORT, mods: "m".repeat(40000) }).mods.length, 32 * 1024);
});

test("client ip comes from the first forwarded address", () => {
  assert.equal(clientIp(new Headers({ "x-forwarded-for": "1.2.3.4, 10.0.0.1" })), "1.2.3.4");
  assert.equal(clientIp(new Headers()), "unknown");
});

test("screenshot sizes and ids", () => {
  assert.equal(checkShotSize(1234), 1234);
  assert.throws(() => checkShotSize(0), /empty/);
  assert.throws(() => checkShotSize("abc"), /empty/);
  assert.throws(() => checkShotSize(8 * 1024 * 1024 + 1), /8 MB/);
  for (let i = 0; i < 20; i++) assert.match(shotId(), SHOT_ID);
});
