// Run: node --test Rclient/server/rclient/daily.test.ts   (Node 24 strips the types)
import { test } from "node:test";
import assert from "node:assert/strict";
import {
  addDays, currentStreak, newlyCompleted, nextResetIso, partnerHost, questProgress, QUESTS, rewardForStreak,
  streakAfterClaim, utcDay,
} from "./daily.ts";

const today = "2026-11-28";
const yesterday = "2026-11-27";

test("utc day and day math", () => {
  assert.equal(utcDay(new Date("2026-11-28T23:59:59Z")), "2026-11-28");
  assert.equal(utcDay(new Date("2026-11-29T00:00:00Z")), "2026-11-29");
  assert.equal(addDays("2026-11-30", 1), "2026-12-01");
  assert.equal(addDays("2026-03-01", -1), "2026-02-28");
});

test("streak rewards grow, then cap at day 7", () => {
  assert.equal(rewardForStreak(0), 10);
  assert.equal(rewardForStreak(1), 10);
  assert.equal(rewardForStreak(6), 35);
  assert.equal(rewardForStreak(7), 50);
  assert.equal(rewardForStreak(30), 50);
});

test("current streak drops to 0 after a missed day", () => {
  assert.equal(currentStreak(4, yesterday, today), 4);
  assert.equal(currentStreak(4, today, today), 4);
  assert.equal(currentStreak(4, "2026-11-26", today), 0);
  assert.equal(currentStreak(0, null, today), 0);
});

test("claiming continues, restarts or refuses", () => {
  assert.equal(streakAfterClaim(4, yesterday, today), 5);
  assert.equal(streakAfterClaim(4, "2026-11-20", today), 1);
  assert.equal(streakAfterClaim(4, today, today), null);
  assert.equal(streakAfterClaim(0, null, today), 1);
});

test("quests evaluate per day", () => {
  const play30 = QUESTS.find((q) => q.id === "play_30")!;
  assert.deepEqual(questProgress(play30, { playSeconds: 1799, partnerJoins: 0 }), { progress: 29, done: false });
  assert.deepEqual(questProgress(play30, { playSeconds: 1800, partnerJoins: 0 }), { progress: 30, done: true });
  assert.deepEqual(questProgress(play30, { playSeconds: 99999, partnerJoins: 0 }), { progress: 30, done: true });
  const partner = QUESTS.find((q) => q.id === "partner")!;
  assert.equal(questProgress(partner, { playSeconds: 0, partnerJoins: 1 }).done, true);
  assert.equal(questProgress(partner, { playSeconds: 9999, partnerJoins: 0 }).done, false);
});

test("newly completed quests", () => {
  assert.deepEqual(
    newlyCompleted({ playSeconds: 1700, partnerJoins: 0 }, { playSeconds: 1900, partnerJoins: 0 }),
    ["play_30"],
  );
  assert.deepEqual(newlyCompleted({ playSeconds: 1900, partnerJoins: 0 }, { playSeconds: 2000, partnerJoins: 1 }), ["partner"]);
  assert.deepEqual(newlyCompleted({ playSeconds: 1900, partnerJoins: 1 }, { playSeconds: 2000, partnerJoins: 2 }), []);
});

test("partner hosts match the host or a subdomain only", () => {
  const partners = ["example.com", "corruptedmc.lol"];
  assert.equal(partnerHost("Play.Example.com:25565.", partners), "example.com");
  assert.equal(partnerHost("example.com", partners), "example.com");
  assert.equal(partnerHost("example.com.evil.net", partners), null);
  assert.equal(partnerHost("notexample.com", partners), null);
  assert.equal(partnerHost("", partners), null);
  assert.equal(partnerHost("mc.corruptedmc.lol", ["Corruptedmc.lol:25565"]), "corruptedmc.lol");
});

test("next reset is the next UTC midnight", () => {
  assert.equal(nextResetIso(new Date("2026-11-28T23:59:00Z")), "2026-11-29T00:00:00.000Z");
  assert.equal(nextResetIso(new Date("2026-11-28T00:00:00Z")), "2026-11-29T00:00:00.000Z");
});
