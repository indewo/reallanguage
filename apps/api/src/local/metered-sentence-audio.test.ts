import { createHash } from "node:crypto";
import { expect, it, vi } from "vitest";
import { MeteredSentenceAudio } from "./metered-sentence-audio.js";

it("does not publish unbilled output or call billing if the cache cannot be checked", async () => {
  const execute = vi.fn().mockRejectedValue(new Error("unsettled"));
  const retain = vi.fn();
  const findSaved = vi.fn().mockResolvedValueOnce(null).mockRejectedValueOnce(new Error("storage unavailable"));
  const app = new MeteredSentenceAudio({ execute }, { get: vi.fn(), findSaved, retain });
  const input = { commandId: "one", text: "Tomorrow.", language: "en-US", speed: 3,
    requireWordTimings: false, purpose: "READING" } as const;
  await expect(app.render("owner", input)).rejects.toThrow("unsettled");
  await expect(app.render("owner", input)).rejects.toThrow("storage unavailable");
  expect(execute).toHaveBeenCalledTimes(1);
  expect(retain).not.toHaveBeenCalled();
});

it("links one stable explicit user retry to its exact failed original without silently retrying", async () => {
  const execute = vi.fn().mockResolvedValue({ audioObjectRef: "isolated" });
  const failed = vi.fn().mockResolvedValue(true);
  const app = new MeteredSentenceAudio({ execute }, { get: vi.fn() }, failed);
  const original = { commandId: "original", text: "Hello.", language: "en-US" as const, speed: 3 as const,
    requireWordTimings: false as const, purpose: "READING" as const };
  const commandId = `sentence-audio-retry-${createHash("sha256").update(original.commandId).digest("hex")}`;
  await app.render("owner", { ...original, commandId, retryOfCommandId: original.commandId });
  expect(failed.mock.calls[0]![0]).toMatchObject({ accountId: "owner", commandId: "original",
    request: { operationId: "original", callType: "INITIAL_CALL", input: { text: "Hello." } } });
  expect(execute.mock.calls[0]![0]).toMatchObject({ accountId: "owner", commandId, callType: "USER_RETRY", input: { retryOfCommandId: "original" } });
  failed.mockResolvedValue(false);
  await expect(app.render("owner", { ...original, commandId, retryOfCommandId: "original" })).rejects.toThrow();
  expect(execute).toHaveBeenCalledTimes(1);
  await expect(app.render("owner", { ...original, commandId: "arbitrary", retryOfCommandId: "original" })).rejects.toThrow();
  expect(execute).toHaveBeenCalledTimes(1);
});

it("links repeated regeneration to the exact previous retry, preserving first-retry compatibility", async () => {
  const execute = vi.fn().mockResolvedValue({});
  const eligible = vi.fn().mockResolvedValue(true);
  const app = new MeteredSentenceAudio({ execute }, { get: vi.fn() }, eligible);
  const root = "original";
  const command = (generation: number) => `sentence-audio-retry-${createHash("sha256").update(generation === 1 ? root : `${root}:${generation}`).digest("hex")}`;
  const input = { text: "Hello.", language: "en-US" as const, speed: 3 as const, requireWordTimings: false as const, purpose: "READING" as const };
  for (const generation of [2, 3]) {
    await app.render("owner", { ...input, commandId: command(generation), retryOfCommandId: root, retryGeneration: generation });
    expect(eligible.mock.calls.at(-1)![0]).toMatchObject({ commandId: command(generation - 1), request: {
      callType: "USER_RETRY", input: { ...input, retryOfCommandId: root, ...(generation > 2 ? { retryGeneration: generation - 1 } : {}) },
    } });
  }
  eligible.mockResolvedValue(false);
  await expect(app.render("owner", { ...input, commandId: command(4), retryOfCommandId: root, retryGeneration: 4 })).rejects.toThrow();
  await expect(app.render("owner", { ...input, commandId: "invalid", retryGeneration: 2 })).rejects.toThrow();
  expect(execute).toHaveBeenCalledTimes(2);
});
