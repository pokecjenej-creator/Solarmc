// Run: node --test Rclient/server/rclient/special-capes.test.ts   (Node 24 strips the types)
import { test } from "node:test";
import assert from "node:assert/strict";
import { SPECIAL_CAPES, isSpecialCape, mayWear } from "./special-capes.ts";

const OWNER = { uuid: "416c2fa92c804c34871b6046d427e6f9", tags: ["Owner"] };
const MYVAL = { uuid: "205e2ebd465045dda224e030803b7eb4", tags: ["Partner"] };
const BETA = { uuid: "11111111111111111111111111111111", tags: ["Beta Tester"] };
const ADMIN = { uuid: "22222222222222222222222222222222", tags: ["admin", "Most Active"] };
const NOBODY = { uuid: "33333333333333333333333333333333", tags: [] as string[] };

test("the special capes exist", () => {
  assert.deepEqual(SPECIAL_CAPES.map((c) => c.id).sort(), ["cape_admin", "cape_beta", "cape_myval", "cape_owner", "cape_snowman", "cape_solar_plus", "cape_wexro"]);
  assert.ok(isSpecialCape("cape_owner"));
  assert.ok(!isSpecialCape("gold"));
});

test("a tag unlocks its cape, in any letter case", () => {
  assert.ok(mayWear("cape_beta", BETA));
  assert.ok(mayWear("cape_admin", ADMIN));
  assert.ok(mayWear("cape_owner", OWNER));
  assert.ok(!mayWear("cape_owner", ADMIN));
  assert.ok(!mayWear("cape_beta", NOBODY));
});

test("the raccoon cape is only for myval_peta", () => {
  assert.ok(mayWear("cape_myval", MYVAL));
  assert.ok(!mayWear("cape_myval", OWNER));
});

test("Wexro's cape is only for Wexro, even for the owner", () => {
  assert.ok(mayWear("cape_wexro", { uuid: "34a21bd5863044ce87be180fc3f2bcef", tags: [] }));
  assert.ok(!mayWear("cape_wexro", OWNER));
  assert.ok(!mayWear("cape_wexro", MYVAL));
});
test("losing the tag takes the cape away", () => {
  assert.ok(!mayWear("cape_beta", { ...BETA, tags: [] }));
});

test("other capes are not decided here", () => {
  assert.ok(!mayWear("gold", OWNER));
});

test("the snowman cape is for the owner and admins", () => {
  assert.ok(mayWear("cape_snowman", OWNER));
  assert.ok(mayWear("cape_snowman", ADMIN));
  assert.ok(!mayWear("cape_snowman", BETA));
  assert.ok(!mayWear("cape_snowman", NOBODY));
});

test("the Solar+ cape is for active Solar+ tier 2 and 3", () => {
  assert.ok(mayWear("cape_solar_plus", { ...NOBODY, plus: 2 }));
  assert.ok(mayWear("cape_solar_plus", { ...NOBODY, plus: 3 }));
  assert.ok(!mayWear("cape_solar_plus", { ...NOBODY, plus: 1 }));
  assert.ok(!mayWear("cape_solar_plus", NOBODY));
  assert.ok(!mayWear("cape_solar_plus", OWNER));
});
