import { test } from "node:test";
import assert from "node:assert/strict";
import { buildOffer, offerPrice, weekStart } from "./offer.ts";

const store = Array.from({ length: 30 }, (_, i) => ({ id: `item_${i}`, price: 300 + i * 50 }));

test("the week starts on Monday 00:00 UTC", () => {
  assert.equal(weekStart(new Date("2026-12-09T12:00:00Z")).toISOString(), "2026-12-07T00:00:00.000Z");
  assert.equal(weekStart(new Date("2026-12-07T00:00:00Z")).toISOString(), "2026-12-07T00:00:00.000Z");
  assert.equal(weekStart(new Date("2026-12-13T23:59:59Z")).toISOString(), "2026-12-07T00:00:00.000Z");
});

test("everyone gets the same offer all week, and a new one the next week", () => {
  const a = buildOffer(store, new Date("2026-12-08T10:00:00Z"));
  const b = buildOffer(store, new Date("2026-12-13T22:00:00Z"));
  const next = buildOffer(store, new Date("2026-12-14T01:00:00Z"));
  assert.deepEqual(a, b);
  assert.notDeepEqual(a.items.map((i) => i.id), next.items.map((i) => i.id));
  assert.equal(a.week, "2026-12-07");
  assert.equal(a.endsAt, "2026-12-14T00:00:00.000Z");
});

test("four different store items, 20 to 40 % off, prices rounded to 10", () => {
  const o = buildOffer(store, new Date("2026-12-09T00:00:00Z"));
  assert.equal(o.items.length, 4);
  assert.equal(new Set(o.items.map((i) => i.id)).size, 4);
  for (const it of o.items) {
    const base = store.find((s) => s.id === it.id)!;
    assert.equal(it.was, base.price);
    assert.ok(it.off >= 20 && it.off <= 40, `off ${it.off}`);
    assert.equal(it.price, Math.round((base.price * (100 - it.off)) / 1000) * 10);
    assert.equal(it.price % 10, 0);
  }
});

test("an admin's pick replaces the automatic one, unknown items are skipped and the discount is kept sane", () => {
  const o = buildOffer(store, new Date("2026-12-09T00:00:00Z"), [
    { id: "item_3", off: 50 },
    { id: "nope", off: 30 },
    { id: "item_9", off: 99 },
  ]);
  assert.deepEqual(o.items.map((i) => [i.id, i.off]), [["item_3", 50], ["item_9", 90]]);
  // an empty pick falls back to the automatic offer
  assert.equal(buildOffer(store, new Date("2026-12-09T00:00:00Z"), []).items.length, 4);
});

test("the price you pay is the offer price only for items on offer", () => {
  const o = buildOffer(store, new Date("2026-12-09T00:00:00Z"), [{ id: "item_2", off: 30 }]);
  assert.equal(offerPrice(o, "item_2", 400), 280);
  assert.equal(offerPrice(o, "item_5", 550), 550);
});
