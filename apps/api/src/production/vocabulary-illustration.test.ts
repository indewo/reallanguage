import { randomUUID } from "node:crypto";
import { PGlite } from "@electric-sql/pglite";
import { migrateToLatest } from "@reallanguage/database";
import { Kysely, PGliteDialect, sql } from "kysely";
import { describe, expect, it, vi } from "vitest";
import { GenerateVocabularyIllustration, KyselyVocabularyIllustrationStore } from "./vocabulary-illustration.js";

const image = { mimeType: "image/png", imageBase64: "AAAA" };
const firstAccount = randomUUID();
const secondAccount = randomUUID();
const firstCommand = randomUUID();
const secondCommand = randomUUID();
const differentSenseCommand = randomUUID();

const ready = (termEn: string, senseKey: string, kind: "SOUND" | "MEANING", captionZh: string, meaningZh = "跑步") => ({
  status: "COMPLETED" as const,
  providerAttemptId: randomUUID(),
  result: { output: { termEn, meaningZh, senseKey, memory: { kind, captionZh, illustrationPrompt: "An animal doing an everyday action." } } },
});

const settled = () => vi.fn().mockResolvedValue([{ status: "SETTLED" }]);

describe("vocabulary illustration shared storage", () => {
  it("shares one durable, encrypted image and matching original caption across accounts, keeping senses separate", async () => {
    const database = new Kysely<unknown>({ dialect: new PGliteDialect({ pglite: new PGlite() }) });
    try {
      await migrateToLatest(database);
      const secret = { key: Buffer.alloc(32, 3), version: 1 };
      const readExisting = vi.fn(async ({ commandId, accountId, task }) => {
        if (task === "VOCABULARY_ILLUSTRATION_V1") return { status: "NO_DELIVERY" as const };
        if (commandId === firstCommand && accountId === firstAccount) return ready("Run", "move-on-foot", "SOUND", "第一幅插画。");
        if (commandId === secondCommand && accountId === secondAccount) return ready("run", "move-on-foot", "MEANING", "第二个账号的临时联想。", "奔跑");
        if (commandId === differentSenseCommand && accountId === secondAccount) return ready("run", "manage", "MEANING", "经营一家店。", "经营");
        return { status: "NO_DELIVERY" as const };
      });
      const execute = vi.fn().mockResolvedValue(image);
      const createApplication = () => new GenerateVocabularyIllustration(
        { readExisting }, { readAttempt: settled() }, new KyselyVocabularyIllustrationStore(database, secret), { execute },
      );

      const app = createApplication();
      expect(await app.execute(firstAccount, firstCommand)).toEqual({ ...image, memoryKind: "SOUND", captionZh: "第一幅插画。" });
      // A new service instance recovers the shared artifact from the database, not an in-memory map.
      const otherInstance = createApplication();
      expect(await otherInstance.execute(secondAccount, secondCommand)).toEqual({ ...image, memoryKind: "SOUND", captionZh: "第一幅插画。" });
      await expect(otherInstance.execute(secondAccount, firstCommand)).rejects.toMatchObject({ status: 404 });
      expect(execute).toHaveBeenCalledTimes(1);
      expect(execute).toHaveBeenCalledWith(expect.objectContaining({ accountId: firstAccount, input: { illustrationPrompt: "An animal doing an everyday action." } }));
      expect(await otherInstance.execute(secondAccount, differentSenseCommand)).toEqual({ ...image, memoryKind: "MEANING", captionZh: "经营一家店。" });
      expect(execute).toHaveBeenCalledTimes(2);
      const rows = await sql<{ result_ciphertext: Uint8Array }>`select result_ciphertext from ai.vocabulary_illustrations`.execute(database);
      expect(rows.rows).toHaveLength(2);
      expect(rows.rows.every((row) => !Buffer.from(row.result_ciphertext).includes(Buffer.from("captionZh")))).toBe(true);
    } finally {
      await database.destroy();
    }
  });

  it("shares the same gloss across accounts even while different model sense keys race", async () => {
    const database = new Kysely<unknown>({ dialect: new PGliteDialect({ pglite: new PGlite() }) });
    try {
      await migrateToLatest(database);
      let markStarted!: () => void;
      let deliver!: (value: unknown) => void;
      const started = new Promise<void>((resolve) => { markStarted = resolve; });
      const generation = new Promise<unknown>((resolve) => { deliver = resolve; });
      const execute = vi.fn(async () => {
        markStarted();
        return generation;
      });
      const application = new GenerateVocabularyIllustration(
        { readExisting: vi.fn(async ({ accountId, task }) => task === "VOCABULARY_DETAIL_V1"
          ? accountId === firstAccount
            ? ready("Run", "move-on-foot", "MEANING", "在操场上跑步。")
            : ready("run", "go-fast-on-foot", "SOUND", "这条联想没有图片。", "　跑步 ")
          : { status: "NO_DELIVERY" as const }) },
        { readAttempt: settled() },
        new KyselyVocabularyIllustrationStore(database, { key: Buffer.alloc(32, 3), version: 1 }),
        { execute },
      );
      const first = application.execute(firstAccount, firstCommand);
      await started;
      await expect(application.execute(secondAccount, secondCommand)).rejects.toMatchObject({ code: "AI_OPERATION_PROCESSING" });
      deliver(image);
      expect(await first).toEqual(await application.execute(secondAccount, secondCommand));
      expect(execute).toHaveBeenCalledTimes(1);
      const aliases = await sql<{ alias_key: string; cache_key: string }>`select * from ai.vocabulary_illustration_aliases`.execute(database);
      expect(aliases.rows).toHaveLength(1);
      expect(aliases.rows[0]).toEqual({ alias_key: expect.stringMatching(/^[a-f0-9]{64}$/u), cache_key: expect.stringMatching(/^[a-f0-9]{64}$/u) });
    } finally {
      await database.destroy();
    }
  });

  it("recovers a settled interrupted generation under the original account without a second model call", async () => {
    const database = new Kysely<unknown>({ dialect: new PGliteDialect({ pglite: new PGlite() }) });
    try {
      await migrateToLatest(database);
      let time = Date.now();
      let illustrationDelivered = false;
      const store = new KyselyVocabularyIllustrationStore(database, { key: Buffer.alloc(32, 3), version: 1 }, { now: () => new Date(time) });
      const readExisting = vi.fn(async ({ accountId, commandId, task }) => {
        if (task === "VOCABULARY_DETAIL_V1") return accountId === firstAccount
          ? ready("run", "move-on-foot", "SOUND", "第一幅插画。")
          : ready("run", "move-on-foot", "MEANING", "新账号不同联想。");
        if (illustrationDelivered && accountId === firstAccount && commandId === firstCommand) {
          return { status: "COMPLETED" as const, providerAttemptId: "image-attempt", result: { output: image } };
        }
        return { status: "NO_DELIVERY" as const };
      });
      const execute = vi.fn(async () => {
        illustrationDelivered = true;
        return image;
      });
      const publish = vi.spyOn(store, "complete").mockRejectedValueOnce(new Error("commit interrupted"));
      const app = new GenerateVocabularyIllustration({ readExisting }, { readAttempt: settled() }, store, { execute });
      await expect(app.execute(firstAccount, firstCommand)).rejects.toThrow("commit interrupted");
      await expect(app.execute(secondAccount, secondCommand)).rejects.toMatchObject({ code: "AI_OPERATION_PROCESSING" });
      time += 130_000;
      await expect(app.execute(secondAccount, secondCommand)).resolves.toEqual({ ...image, memoryKind: "SOUND", captionZh: "第一幅插画。" });
      expect(execute).toHaveBeenCalledTimes(1);
      expect(publish).toHaveBeenCalledTimes(2);
    } finally {
      await database.destroy();
    }
  });
});
