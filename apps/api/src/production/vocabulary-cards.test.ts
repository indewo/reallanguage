import { randomUUID } from "node:crypto";
import { Module } from "@nestjs/common";
import { createHttpApp } from "../create-app.js";
import { AUTHENTICATE_ACCESS_TOKEN } from "../presentation/initial-settings.controller.js";
import {
  GENERATE_VOCABULARY_DETAIL,
  VocabularyDetailController,
} from "../presentation/vocabulary-detail.controller.js";
import {
  VOCABULARY_ILLUSTRATION_APPLICATION,
  VocabularyIllustrationController,
} from "../presentation/vocabulary-illustration.controller.js";
import { PGlite } from "@electric-sql/pglite";
import { migrateToLatest } from "@reallanguage/database";
import { Kysely, PGliteDialect, sql } from "kysely";
import { expect, it, vi } from "vitest";
import { VocabularyCards } from "./vocabulary-cards.js";
import {
  GenerateVocabularyIllustration,
  KyselyVocabularyIllustrationStore,
} from "./vocabulary-illustration.js";

it("shares a settled generic card and artwork, never a saved sentence or another account's command", async () => {
  const db = new Kysely<unknown>({
    dialect: new PGliteDialect({ pglite: new PGlite() }),
  });
  try {
    await migrateToLatest(db);
    const secret = { key: Buffer.alloc(32, 7), version: 1 };
    const a = randomUUID(),
      b = randomUUID(),
      first = randomUUID(),
      second = randomUUID();
    for (const id of [a, b])
      await sql`insert into identity.accounts
      (account_id,birth_year_month_ciphertext,birth_year_month_algorithm,age_eligible,birth_year_month_key_version,
       age_eligibility_confirmed_at,email_verified_at) values (${id},decode('01','hex'),'AES-256-GCM/v1',true,1,now(),now())`.execute(
        db,
      );
    const input = { termEn: "run", meaningZh: "经营", partOfSpeech: "动词" };
    const generate = vi
      .fn()
      .mockResolvedValue({
        ...input,
        sourceKind: "GENERATED",
        sourceEn: "They run a shop.",
        sourceZh: "他们经营一家商店。",
        phonetic: "/rʌn/",
        usagePattern: "run + business",
        usageZh: "表示经营企业。",
        notesZh: [],
        exampleEn: "We run a bakery.",
        exampleZh: "我们经营一家面包店。",
        senseKey: "manage",
        memory: {
          kind: "MEANING",
          captionZh: "松鼠开店。",
          illustrationPrompt: "A squirrel running a small bakery.",
        },
      });
    const cards = new VocabularyCards(db, secret);
    const load = cards.wrap(generate);
    const [one, two] = await Promise.all([
      load(a, first, {
        ...input,
        sourceEn: "I run a cafe.",
        sourceZh: "我经营一家咖啡馆。",
      }),
      load(b, second, {
        ...input,
        sourceEn: "We run a bakery.",
        sourceZh: "我们经营一家面包店。",
      }),
    ]);
    expect(one).toMatchObject({ sourceEn: "I run a cafe." });
    expect(two).toMatchObject({
      sourceEn: "We run a bakery.",
      exampleEn: "They run a shop.",
    });
    expect(generate).toHaveBeenCalledTimes(1);
    expect(generate).toHaveBeenCalledWith(a, first, input);
    const next = new VocabularyCards(db, secret);
    expect(await next.wrap(generate)(b, randomUUID(), input)).toMatchObject({
      sourceKind: "GENERATED",
      sourceEn: "They run a shop.",
    });
    expect(generate).toHaveBeenCalledTimes(1);
    expect(await next.source(b, first)).toBeUndefined();
    const execute = vi
      .fn()
      .mockResolvedValue({ mimeType: "image/png", imageBase64: "AAAA" });
    const images = () =>
      new GenerateVocabularyIllustration(
        { readExisting: vi.fn().mockResolvedValue({ status: "NO_DELIVERY" }) },
        { readAttempt: vi.fn() },
        new KyselyVocabularyIllustrationStore(db, secret),
        { execute },
        next,
      );
    const art = await images().execute(a, first);
    await expect(images().execute(b, first)).rejects.toThrow();
    await sql`delete from identity.accounts where account_id=${a}`.execute(db);
    expect(await next.source(a, first)).toBeUndefined();
    expect(await images().execute(b, second)).toEqual(art);
    expect(execute).toHaveBeenCalledTimes(1);
    await expect(
      load(b, second, { ...input, meaningZh: "跑步" }),
    ).rejects.toThrow();
    @Module({
      controllers: [
        VocabularyDetailController,
        VocabularyIllustrationController,
      ],
      providers: [
        {
          provide: AUTHENTICATE_ACCESS_TOKEN,
          useValue: {
            authenticate: async (token: string) =>
              token === "valid" ? b : null,
          },
        },
        { provide: GENERATE_VOCABULARY_DETAIL, useValue: next.wrap(generate) },
        { provide: VOCABULARY_ILLUSTRATION_APPLICATION, useValue: images() },
      ],
    })
    class TestModule {}
    const server = await createHttpApp(TestModule);
    try {
      const commandId = randomUUID();
      const headers = { authorization: "Bearer valid" };
      const detail = await server.inject({
        method: "POST",
        url: "/api/v1/knowledge/vocabulary-detail",
        headers,
        payload: { ...input, commandId },
      });
      expect(detail.json()).toMatchObject({
        sourceEn: "They run a shop.",
        senseKey: "manage",
      });
      const artwork = await server.inject({
        method: "POST",
        url: "/api/v1/vocabulary/word-detail/image",
        headers,
        payload: { detailCommandId: commandId },
      });
      expect(artwork.json()).toEqual(art);
      expect(generate).toHaveBeenCalledTimes(1);
      expect(execute).toHaveBeenCalledTimes(1);
    } finally {
      await server.close();
    }
  } finally {
    await db.destroy();
  }
}, 30000);
