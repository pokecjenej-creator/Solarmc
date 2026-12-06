// Run: node --test Rclient/server/rclient/advent.test.ts   (Node 24 strips the types)
import { test } from "node:test";
import assert from "node:assert/strict";
import {
  ADVENT_DOORS, ADVENT_ITEM_DAYS, claimProblem, claimWindowOpen, doorReward, doorsOpen, holidayActive, holidayWindow,
  WINTER_ITEMS,
} from "./advent.ts";

const PLAYED = 600;

test("doors come one per day from 1 December, all 24 from Christmas Eve", () => {
  assert.equal(doorsOpen("2026-11-30"), 0);
  assert.equal(doorsOpen("2026-12-01"), 1);
  assert.equal(doorsOpen("2026-12-06"), 6);
  assert.equal(doorsOpen("2026-12-24"), 24);
  assert.equal(doorsOpen("2026-12-31"), 24);
  assert.equal(doorsOpen("2027-01-03"), 24);
});

test("cosmetics on days 6, 12, 18 and 24, the snow cape last; coins on every other day", () => {
  assert.deepEqual(Object.keys(ADVENT_ITEM_DAYS).map(Number), [6, 12, 18, 24]);
  assert.equal(doorReward(24).item?.id, "xmas_snow_cape");
  assert.equal(doorReward(24).item?.slot, "cape");
  assert.equal(doorReward(6).item?.id, "xmas_scarf");
  assert.equal(doorReward(1).coins, 25);
  assert.equal(doorReward(7).coins, 30);
  assert.equal(doorReward(23).coins, 40);
  for (let d = 1; d <= ADVENT_DOORS; d++) {
    const r = doorReward(d);
    assert.ok((r.coins > 0) !== (r.item !== null), `door ${d} gives exactly one thing`);
  }
});

test("every winter item has a unique id that matches its key, cape ids fit the 20 character rule", () => {
  for (const [key, item] of Object.entries(WINTER_ITEMS)) {
    assert.equal(item.id, key);
    if (item.slot === "cape") assert.ok(item.id.length <= 20);
  }
  assert.equal(new Set(Object.values(WINTER_ITEMS).map((i) => i.name)).size, Object.keys(WINTER_ITEMS).length);
});

test("missed doors can be caught up: on 6 December doors 1-6 open", () => {
  for (let d = 1; d <= 6; d++) assert.equal(claimProblem(d, "2026-12-06", new Set(), PLAYED), null);
  assert.match(claimProblem(7, "2026-12-06", new Set(), PLAYED)!, /opens on 7 December/);
});

test("a door opens once", () => {
  assert.match(claimProblem(3, "2026-12-06", new Set([3]), PLAYED)!, /already opened/);
});

test("doors need 5 minutes played today", () => {
  assert.match(claimProblem(1, "2026-12-06", new Set(), 0)!, /Play 5 more minutes/);
  assert.match(claimProblem(1, "2026-12-06", new Set(), 290)!, /Play 1 more minute today/);
  assert.equal(claimProblem(1, "2026-12-06", new Set(), 300), null);
});

test("the calendar only works from 1 December to 6 January", () => {
  assert.match(claimProblem(1, "2026-11-30", new Set(), PLAYED)!, /opens on 1 December/);
  assert.equal(claimProblem(24, "2027-01-06", new Set(), PLAYED), null);
  assert.match(claimProblem(24, "2027-01-07", new Set(), PLAYED)!, /over/);
  assert.equal(claimWindowOpen("2027-01-06"), true);
  assert.equal(claimWindowOpen("2027-01-07"), false);
});

test("bad door numbers are refused", () => {
  for (const d of [0, 25, 2.5, NaN]) assert.match(claimProblem(d, "2026-12-24", new Set(), PLAYED)!, /doesn't exist/);
});

test("the Winter Holidays event runs 20 December to 6 January", () => {
  assert.equal(holidayActive("2026-12-19"), false);
  assert.equal(holidayActive("2026-12-20"), true);
  assert.equal(holidayActive("2027-01-06"), true);
  assert.equal(holidayActive("2027-01-07"), false);
  assert.deepEqual(holidayWindow(), { startsAt: "2026-12-20T00:00:00.000Z", endsAt: "2027-01-07T00:00:00.000Z" });
});
