// Run: node --test Rclient/server/rclient/chat.test.ts   (Node 24 strips the types)
import { test } from "node:test";
import assert from "node:assert/strict";
import { ChatError, cleanBody, dmChannel, MAX_BODY, parseChannel } from "./chat.ts";

const A = "0".repeat(31) + "a";
const B = "f".repeat(32);

test("dm channel ids are the same from both sides", () => {
  assert.equal(dmChannel(A, B), `dm:${A}:${B}`);
  assert.equal(dmChannel(B, A), `dm:${A}:${B}`);
});

test("parse channel", () => {
  assert.deepEqual(parseChannel(`dm:${A}:${B}`), { kind: "dm", a: A, b: B });
  assert.equal(parseChannel(`dm:${B}:${A}`), null); // unsorted
  assert.equal(parseChannel(`dm:${A}:${A}`), null); // yourself
  assert.equal(parseChannel(`dm:${A.toUpperCase()}:${B}`), null);
  assert.deepEqual(parseChannel("party:12"), { kind: "party", id: 12 });
  assert.deepEqual(parseChannel("club:7"), { kind: "club", id: 7 });
  for (const bad of ["party:0", "party:-1", "party:01", "club:", "club:1e3", "guild:1", "", null, undefined, "party:1 ", "party:12345678901234567"]) {
    assert.equal(parseChannel(bad), null, String(bad));
  }
});

test("clean body strips formatting and control characters", () => {
  assert.equal(cleanBody("  hi  "), "hi");
  assert.equal(cleanBody("§ared §lbold§r text"), "red bold text");
  assert.equal(cleanBody("a\nb\tc"), "a b c");
  assert.equal(cleanBody("x\u0000\u0007‮y​"), "xy");
  assert.equal(cleanBody("trailing §"), "trailing");
  assert.equal(cleanBody("héllo 👋"), "héllo 👋");
});

test("clean body rejects empty and too long", () => {
  assert.throws(() => cleanBody("   "), ChatError);
  assert.throws(() => cleanBody("§a§l"), ChatError);
  assert.throws(() => cleanBody(undefined), ChatError);
  assert.equal(cleanBody("x".repeat(MAX_BODY)).length, MAX_BODY);
  assert.throws(() => cleanBody("x".repeat(MAX_BODY + 1)), ChatError);
  // emoji count as one character each (like Postgres char_length)
  assert.equal([...cleanBody("👋".repeat(MAX_BODY))].length, MAX_BODY);
});
