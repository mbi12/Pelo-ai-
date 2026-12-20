import test from "node:test";
import assert from "node:assert/strict";
import { creatorName, systemPrompt } from "../lib/persona.js";

test("creator defaults to Mbiganyi Sebele", () => {
  assert.equal(creatorName({}), "Mbiganyi Sebele");
  assert.match(systemPrompt({}), /Mbiganyi Sebele/);
});

test("creator name is configurable and tells the model to say it", () => {
  const p = systemPrompt({ PELO_CREATOR_NAME: "Test Person" });
  assert.match(p, /created by Test Person/);
  assert.match(p, /who created you/i);
});

test("system prompt keeps the money rule", () => {
  assert.match(systemPrompt({}), /EXCEPT money/);
});
