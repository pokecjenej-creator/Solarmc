// Run: node --test Rclient/server/rclient/friends.test.ts   (Node 24 strips the types)
import { test } from "node:test";
import assert from "node:assert/strict";
import { friendVersion, presenceVersion } from "./friends.ts";

test("presence keeps short Minecraft version names", () => {
  assert.equal(presenceVersion("1.8.9"), "1.8.9");
  assert.equal(presenceVersion("1.21.11"), "1.21.11");
  assert.equal(presenceVersion("26.2"), "26.2");
  assert.equal(presenceVersion(" 1.21.4 "), "1.21.4");
});

test("presence drops anything that isn't a version name", () => {
  assert.equal(presenceVersion(undefined), null);
  assert.equal(presenceVersion(""), null);
  assert.equal(presenceVersion("latest"), null);
  assert.equal(presenceVersion("1.21<script>"), null);
  assert.equal(presenceVersion("1." + "1".repeat(40)), null);
});

test("a friend's version is only shown while they are online on a public server", () => {
  const f = { online: true, presence_where: "multiplayer", presence_version: "1.21.11" };
  assert.equal(friendVersion(f), "1.21.11");
  assert.equal(friendVersion({ ...f, online: false }), null);
  assert.equal(friendVersion({ ...f, presence_where: "singleplayer" }), null);
  assert.equal(friendVersion({ ...f, presence_where: "hidden" }), null);
  assert.equal(friendVersion({ ...f, presence_version: null }), null);
});
