// Run: node --test Rclient/server/rclient/solar-plus.test.ts   (Node 24 strips the types)
import { test } from "node:test";
import assert from "node:assert/strict";
import {
  activeTier, applyPayment, badgeFor, cleanKofiUrl, coinsFor, findCode, newCode, parseKofi, tierFor, toCzk,
} from "./solar-plus.ts";

const DAY = 24 * 3600 * 1000;
const now = new Date("2026-12-06T12:00:00Z");

test("Ko-fi amounts become crowns: CZK as is, EUR and USD at fixed rates, others refused", () => {
  assert.equal(toCzk(150, "CZK"), 150);
  assert.equal(toCzk(4, "eur"), 100);
  assert.equal(toCzk(10, "USD"), 230);
  assert.equal(toCzk(10, "GBP"), null);
  assert.equal(toCzk(-5, "CZK"), null);
  assert.equal(toCzk(Number.NaN, "CZK"), null);
});

test("one crown is ten coins", () => {
  assert.equal(coinsFor(100), 1000);
  assert.equal(coinsFor(57.5), 575);
  assert.equal(coinsFor(0), 0);
});

test("tiers start at 100, 300 and 500 crowns", () => {
  assert.equal(tierFor(99), 0);
  assert.equal(tierFor(100), 1);
  assert.equal(tierFor(299), 1);
  assert.equal(tierFor(300), 2);
  assert.equal(tierFor(499), 2);
  assert.equal(tierFor(500), 3);
  assert.equal(tierFor(5000), 3);
});

test("a payment gives 30 days, added to time still left, keeping the higher tier", () => {
  const fresh = applyPayment({ tier: 0, until: null }, 300, now);
  assert.deepEqual(fresh, { tier: 2, until: new Date(now.getTime() + 30 * DAY) });
  const later = new Date(now.getTime() + 10 * DAY);
  const again = applyPayment(fresh, 100, later);
  assert.equal(again.tier, 2);
  assert.equal(again.until!.getTime(), now.getTime() + 60 * DAY);
  // expired: starts again from the payment, the old tier is gone
  const expired = applyPayment({ tier: 3, until: new Date(now.getTime() - DAY) }, 100, now);
  assert.deepEqual(expired, { tier: 1, until: new Date(now.getTime() + 30 * DAY) });
});

test("a payment under 100 crowns only gives coins (no days)", () => {
  const prev = { tier: 2, until: new Date(now.getTime() + 5 * DAY) };
  assert.deepEqual(applyPayment(prev, 50, now), prev);
  assert.deepEqual(applyPayment({ tier: 0, until: null }, 50, now), { tier: 0, until: null });
});

test("the tier counts only until the end date", () => {
  assert.equal(activeTier(3, new Date(now.getTime() + 1000), now), 3);
  assert.equal(activeTier(3, new Date(now.getTime() - 1000), now), 0);
  assert.equal(activeTier(2, null, now), 0);
});

test("the player's code is found anywhere in the Ko-fi message, any case", () => {
  assert.equal(findCode("SOLAR-AB12CD"), "SOLAR-AB12CD");
  assert.equal(findCode("for the client! solar-ab12cd thanks"), "SOLAR-AB12CD");
  assert.equal(findCode("SOLAR-AB12"), null);
  assert.equal(findCode(null), null);
});

test("new codes look like SOLAR-XXXXXX and differ", () => {
  const a = newCode(), b = newCode();
  assert.match(a, /^SOLAR-[A-Z0-9]{6}$/);
  assert.notEqual(a, b);
  assert.equal(findCode(a), a);
});

test("badge: staff before creator before beta before Solar+, else none", () => {
  assert.equal(badgeFor(["Owner"], 0), "staff");
  assert.equal(badgeFor(["Beta Tester", "Admin"], 3), "staff");
  assert.equal(badgeFor(["YouTuber", "beta tester"], 1), "creator");
  assert.equal(badgeFor(["Content Creator"], 0), "creator");
  assert.equal(badgeFor(["Tester"], 2), "beta");
  assert.equal(badgeFor(["VIP"], 1), "plus");
  assert.equal(badgeFor([], 0), null);
});

test("only https ko-fi.com pages can be the Solar+ link", () => {
  assert.equal(cleanKofiUrl("https://ko-fi.com/solarclient"), "https://ko-fi.com/solarclient");
  assert.equal(cleanKofiUrl(" https://www.ko-fi.com/solar "), "https://www.ko-fi.com/solar");
  assert.equal(cleanKofiUrl("http://ko-fi.com/solar"), null);
  assert.equal(cleanKofiUrl("https://ko-fi.com.evil.example/solar"), null);
  assert.equal(cleanKofiUrl("https://ko-fi.com/"), null);
  assert.equal(cleanKofiUrl("javascript:alert(1)"), null);
});

const kofi = (fields: Record<string, unknown>) =>
  "data=" + encodeURIComponent(JSON.stringify({
    verification_token: "tok", kofi_transaction_id: "tx-1", type: "Donation", amount: "300.00", currency: "CZK",
    message: "SOLAR-AB12CD", from_name: "Pepa", ...fields,
  }));

test("Ko-fi webhook body is read only with the right token", () => {
  assert.deepEqual(parseKofi(kofi({}), "tok"), {
    txn: "tx-1", amount: 300, currency: "CZK", message: "SOLAR-AB12CD", fromName: "Pepa", type: "Donation",
  });
  assert.equal(parseKofi(kofi({}), "other"), null);
  assert.equal(parseKofi(kofi({}), ""), null);
  assert.equal(parseKofi("data=%7Bbroken", "tok"), null);
  assert.equal(parseKofi(kofi({ kofi_transaction_id: "" }), "tok"), null);
});
