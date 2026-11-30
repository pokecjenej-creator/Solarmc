// Run: node --test Rclient/server/rclient/clubs.test.ts   (Node 24 strips the types)
import { test } from "node:test";
import assert from "node:assert/strict";
import { canKick, cleanColor, cleanDescription, cleanName, cleanTag, ClubsError, nextOwner, validUuid } from "./clubs.ts";

test("club names: 3-24 chars, trimmed, single spaces", () => {
  assert.equal(cleanName("  Sun   Riders "), "Sun Riders");
  assert.equal(cleanName("abc"), "abc");
  assert.equal(cleanName("O'Neil_Clan-2"), "O'Neil_Clan-2");
  assert.throws(() => cleanName("ab"), ClubsError);
  assert.throws(() => cleanName("x".repeat(25)), ClubsError);
  assert.throws(() => cleanName("bad§name"), ClubsError);
  assert.throws(() => cleanName(null), ClubsError);
  assert.throws(() => cleanName("Solar"), /reserved/);
  assert.throws(() => cleanName("S-T-A-F-F"), /reserved/);
});

test("club tags: 2-5 letters/digits, made upper case", () => {
  assert.equal(cleanTag("sun"), "SUN");
  assert.equal(cleanTag(" ab12 "), "AB12");
  assert.throws(() => cleanTag("a"), ClubsError);
  assert.throws(() => cleanTag("abcdef"), ClubsError);
  assert.throws(() => cleanTag("a b"), ClubsError);
  assert.throws(() => cleanTag("ADMIN"), /reserved/);
});

test("colours and descriptions", () => {
  assert.equal(cleanColor("#ff9a3a"), "#FF9A3A");
  assert.equal(cleanColor("red"), "#FFC400");
  assert.equal(cleanColor(undefined), "#FFC400");
  assert.equal(cleanDescription(" hi\n\tthere §cred "), "hi there cred");
  assert.equal(cleanDescription(null), "");
  assert.throws(() => cleanDescription("x".repeat(121)), ClubsError);
});

test("uuids", () => {
  assert.equal(validUuid("0123456789ABCDEF0123456789abcdef"), "0123456789abcdef0123456789abcdef");
  assert.equal(validUuid("01234567-89ab-cdef-0123-456789abcdef"), "0123456789abcdef0123456789abcdef");
  assert.throws(() => validUuid("nope"), ClubsError);
});

test("owner leaving: oldest officer, else oldest member, else the club ends", () => {
  const rest = [
    { uuid: "m1", role: "member", joinedAt: "2026-01-01T00:00:00Z" },
    { uuid: "o2", role: "officer", joinedAt: "2026-03-01T00:00:00Z" },
    { uuid: "o1", role: "officer", joinedAt: "2026-02-01T00:00:00Z" },
  ];
  assert.equal(nextOwner(rest), "o1");
  assert.equal(nextOwner(rest.filter((m) => m.role === "member")), "m1");
  assert.equal(nextOwner([
    { uuid: "m2", role: "member", joinedAt: "2026-05-01T00:00:00Z" },
    { uuid: "m1", role: "member", joinedAt: "2026-04-01T00:00:00Z" },
  ]), "m1");
  assert.equal(nextOwner([]), null);
});

test("who can kick whom", () => {
  assert.ok(canKick("owner", "officer"));
  assert.ok(canKick("owner", "member"));
  assert.ok(canKick("officer", "member"));
  assert.ok(!canKick("officer", "officer"));
  assert.ok(!canKick("officer", "owner"));
  assert.ok(!canKick("member", "member"));
  assert.ok(!canKick("owner", "owner"));
});
