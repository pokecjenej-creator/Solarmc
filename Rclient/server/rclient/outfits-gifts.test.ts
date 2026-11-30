// Run: node --test Rclient/server/rclient/outfits-gifts.test.ts   (Node 24 strips the types)
import { test } from "node:test";
import assert from "node:assert/strict";
import { itemsFromJson, itemsFromPlayer, outfitId, outfitName, planApply, PlayerError } from "./outfits.ts";
import { dayStart, GIFTS_PER_DAY, giftRequest, limitMessage, seenIds } from "./gifts.ts";
import { hours, streakRow, teamRow } from "./leaderboard.ts";

const me = "0123456789abcdef0123456789abcdef";
const friend = "fedcba9876543210fedcba9876543210";

test("outfit names are trimmed and 1-20 characters", () => {
  assert.equal(outfitName("  PvP   look "), "PvP look");
  assert.equal(outfitName("x".repeat(20)), "x".repeat(20));
  assert.throws(() => outfitName("   "), PlayerError);
  assert.throws(() => outfitName(undefined), PlayerError);
  assert.throws(() => outfitName("x".repeat(21)), PlayerError);
  assert.throws(() => outfitName("bad\u0007name"), PlayerError);
});

test("outfit ids must be positive integers", () => {
  assert.equal(outfitId("12"), 12);
  assert.throws(() => outfitId("abc"), PlayerError);
  assert.throws(() => outfitId(-1), PlayerError);
  assert.throws(() => outfitId(1.5), PlayerError);
});

test("outfit items come from the equipped columns; missing means none", () => {
  const items = itemsFromPlayer({ equipped_cape: "aurora", equipped_hat: null, equipped_pet: "pet_fox" });
  assert.deepEqual(items, { cape: "aurora", hat: "none", aura: "none", boots: "none", back: "none", face: "none", pet: "pet_fox" });
});

test("stored outfits are cleaned", () => {
  const items = itemsFromJson({ cape: "ember", hat: "DROP TABLE", aura: 5, extra: "x" });
  assert.equal(items.cape, "ember");
  assert.equal(items.hat, "none");
  assert.equal(items.aura, "none");
  assert.equal(Object.keys(items).length, 7);
  assert.equal(itemsFromJson(null).cape, "none");
  assert.equal(itemsFromJson(["x"]).cape, "none");
});

test("applying skips items the player can't wear any more", () => {
  const items = itemsFromJson({ cape: "aurora", hat: "halo_sun", aura: "aura_sparks" });
  const wearable = { cape: true, hat: false, aura: true, boots: true, back: true, face: true, pet: true };
  const { apply, skipped } = planApply(items, wearable);
  assert.deepEqual(skipped, ["halo_sun"]);
  assert.equal(apply.cape, "aurora");
  assert.equal(apply.hat, undefined);
  assert.equal(apply.boots, "none");
});

test("gift requests need an item and a friend that isn't you", () => {
  assert.deepEqual(giftRequest(me, { item: "aurora", to_uuid: friend.toUpperCase() }), { item: "aurora", to: friend });
  assert.deepEqual(giftRequest(me, { item: "aurora", to_uuid: "fedcba98-7654-3210-fedc-ba9876543210" }).to, friend);
  assert.throws(() => giftRequest(me, { item: "aurora", to_uuid: me }), PlayerError);
  assert.throws(() => giftRequest(me, { item: "aurora", to_uuid: "nope" }), PlayerError);
  assert.throws(() => giftRequest(me, { item: "Aurora!", to_uuid: friend }), PlayerError);
  assert.throws(() => giftRequest(me, {}), PlayerError);
});

test("gift limit resets at UTC midnight", () => {
  assert.equal(dayStart(new Date("2026-11-30T23:59:59Z")), "2026-11-30T00:00:00.000Z");
  assert.equal(limitMessage(GIFTS_PER_DAY - 1), null);
  assert.match(limitMessage(GIFTS_PER_DAY) ?? "", /a day/);
});

test("gifts_seen ids are positive integers, deduplicated, at most 50", () => {
  assert.deepEqual(seenIds([1, "2", 2, -3, "x", 1.5]), [1, 2]);
  assert.deepEqual(seenIds("1"), []);
  assert.equal(seenIds(Array.from({ length: 80 }, (_, i) => i + 1)).length, 50);
});

test("leaderboard rows", () => {
  assert.equal(hours(5400), 1.5);
  assert.deepEqual(teamRow({ name: "Steve", team_seconds: "7200", invites: "3" }), { name: "Steve", hours: 2, invites: 3 });
  assert.deepEqual(streakRow({ name: "Alex", streak: 9 }), { name: "Alex", streak: 9 });
});
