import { mkdtemp, readdir, readFile, rm } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { expect, it } from "vitest";
import { SentenceAudioStore } from "./sentence-audio-store.js";
import { MeteredSentenceAudio } from "./metered-sentence-audio.js";

function fixture() {
  const wav = Buffer.alloc(46);
  wav.write("RIFF"); wav.writeUInt32LE(38, 4); wav.write("WAVEfmt ", 8); wav.writeUInt32LE(16, 16);
  wav.writeUInt16LE(1, 20); wav.writeUInt16LE(1, 22); wav.writeUInt32LE(24000, 24); wav.writeUInt32LE(48000, 28);
  wav.writeUInt16LE(2, 32); wav.writeUInt16LE(16, 34); wav.write("data", 36); wav.writeUInt32LE(2, 40);
  return wav;
}

it("replays settled speech after restart and both deadlines without another metered attempt", async () => {
  const root = await mkdtemp(join(tmpdir(), "rl-tts-replay-"));
  try {
    let now = 1000, calls = 0;
    const open = () => new SentenceAudioStore(root, Buffer.alloc(32, 7), () => now);
    const store = open();
    const attempts = { execute: async ({ accountId }: { accountId: string }) => {
      calls++;
      return store.put(accountId, fixture(), 3600000);
    } };
    const request = { commandId: "one", text: "Tomorrow.", language: "en-US" as const, speed: 3 as const,
      requireWordTimings: false as const, purpose: "READING" as const };
    const app = new MeteredSentenceAudio(attempts, store);
    const results = await Promise.all(["one","two","three"].map(commandId => app.render("a", { ...request, commandId })));
    expect(calls).toBe(1);
    const ref = (results[0] as { audioObjectRef: string }).audioObjectRef;
    now += 365 * 86400000;
    const fresh = open();
    await fresh.purgeExpired(async () => true);
    const restored = new MeteredSentenceAudio(attempts, fresh);
    expect(await restored.render("a", { ...request, commandId: "new", purpose: "DICTATION" })).toEqual(results[0]);
    expect(await restored.read("a", ref)).toEqual(fixture());
    expect(await restored.read("b", ref)).toBeNull();
    expect(calls).toBe(1);
    expect(await fresh.findSaved("a", "different-voice")).toBeNull();
    await restored.render("b", request);
    await restored.render("a", { ...request, commandId: "other", text: "Today." });
    expect(calls).toBe(3);
    await fresh.purgeExpired(async id => id !== "a");
    expect(await restored.read("a", ref)).toBeNull();
    await fresh.deleteAccount("b");
    expect(await readdir(root)).toEqual([]);
  } finally { await rm(root, { recursive: true, force: true }); }
});

it("persists encrypted audio across instances, isolates owners and expires without regeneration", async () => {
  const root = await mkdtemp(join(tmpdir(), "rl-tts-test-"));
  try {
    const wav = fixture();
    const key = Buffer.alloc(32, 7);
    let now = 1000;
    const first = new SentenceAudioStore(root, key, () => now);
    const saved = await first.put("owner-one", wav, 1000);
    const restored = new SentenceAudioStore(root, key, () => now);
    expect(await restored.get("owner-one", saved.audioObjectRef)).toEqual(wav);
    expect(await restored.get("owner-two", saved.audioObjectRef)).toBeNull();
    const folder = (await readdir(root))[0]!;
    const disk = await readFile(join(root, folder, `${saved.audioObjectRef}.bin`));
    expect(disk.includes(Buffer.from(wav.toString("base64")))).toBe(false);
    await expect(restored.get("owner-one", "../../secret")).rejects.toThrow();
    now = 2000;
    expect(await restored.get("owner-one", saved.audioObjectRef)).toBeNull();
    expect(await readdir(join(root, folder))).toEqual([]);
    await restored.deleteAccount("owner-one");
    expect(await readdir(root)).toEqual([]);
    now = 3000;
    const unread = await restored.put("owner-one", wav, 1000);
    const live = await restored.put("owner-two", wav, 3000);
    now = 4000;
    await restored.purgeExpired();
    expect(await restored.get("owner-one", unread.audioObjectRef)).toBeNull();
    expect(await restored.get("owner-two", live.audioObjectRef)).toEqual(wav);
    await expect(restored.purgeExpired(async () => { throw new Error("database unavailable"); })).rejects.toThrow("database unavailable");
    expect(await restored.get("owner-two", live.audioObjectRef)).toEqual(wav);
    await restored.purgeExpired(async accountId => accountId !== "owner-two");
    expect(await restored.get("owner-two", live.audioObjectRef)).toBeNull();
  } finally { await rm(root, { recursive: true, force: true }); }
});
