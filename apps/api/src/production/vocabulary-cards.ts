import {
  createCipheriv,
  createDecipheriv,
  createHmac,
  hkdfSync,
  randomBytes,
} from "node:crypto";
import { ConflictException } from "@nestjs/common";
import { sql, type Kysely } from "kysely";
import {
  vocabularyDetailResultSchema,
  type VocabularyDetailResult,
} from "@reallanguage/contracts";
import {
  validateVocabularyDetail,
  type VocabularyDetailInput,
} from "../vocabulary-detail.js";
import type { VocabularyDetailApplication } from "../presentation/vocabulary-detail.controller.js";

type Row = { cache_key: string; payload: Uint8Array; key_version: number };

export class VocabularyCards {
  private readonly key: Buffer;
  private readonly pending = new Map<string, Promise<VocabularyDetailResult>>();
  constructor(
    private readonly db: Kysely<unknown>,
    private readonly secret: { key: Uint8Array; version: number },
  ) {
    this.key = Buffer.from(
      hkdfSync(
        "sha256",
        secret.key,
        "reallanguage:vocabulary-cards",
        "encryption",
        32,
      ),
    );
  }

  private decode(row: Row) {
    if (row.key_version !== this.secret.version)
      throw new Error("Unavailable vocabulary card key");
    const bytes = Buffer.from(row.payload);
    const cipher = createDecipheriv(
      "aes-256-gcm",
      this.key,
      bytes.subarray(0, 12),
    );
    cipher.setAAD(Buffer.from(row.cache_key));
    cipher.setAuthTag(bytes.subarray(12, 28));
    return vocabularyDetailResultSchema.parse(
      JSON.parse(
        Buffer.concat([
          cipher.update(bytes.subarray(28)),
          cipher.final(),
        ]).toString(),
      ),
    );
  }

  async source(accountId: string, commandId: string) {
    const { rows } = await sql<Row>`select c.* from ai.vocabulary_card_access a
      join ai.vocabulary_cards c using(cache_key) where a.user_id=${accountId} and a.command_id=${commandId}`.execute(
      this.db,
    );
    return rows[0] && this.decode(rows[0]);
  }

  private async load(
    key: string,
    input: VocabularyDetailInput,
    generate: () => Promise<unknown>,
  ) {
    const hit =
      await sql<Row>`select * from ai.vocabulary_cards where cache_key=${key}`.execute(
        this.db,
      );
    if (hit.rows[0]) return this.decode(hit.rows[0]);
    const card = validateVocabularyDetail(input, await generate());
    if (!card.senseKey) return card;
    const iv = randomBytes(12);
    const cipher = createCipheriv("aes-256-gcm", this.key, iv);
    cipher.setAAD(Buffer.from(key));
    const body = Buffer.concat([
      cipher.update(JSON.stringify(card)),
      cipher.final(),
    ]);
    const payload = Buffer.concat([iv, cipher.getAuthTag(), body]);
    const saved =
      await sql<Row>`insert into ai.vocabulary_cards(cache_key,payload,key_version)
      values (${key},${payload},${this.secret.version}) on conflict do nothing returning *`.execute(
        this.db,
      );
    if (saved.rows.length) return card;
    const winner =
      await sql<Row>`select * from ai.vocabulary_cards where cache_key=${key}`.execute(
        this.db,
      );
    return this.decode(winner.rows[0]!);
  }

  wrap(generate: VocabularyDetailApplication): VocabularyDetailApplication {
    return async (account, command, input) => {
      const { termEn, meaningZh, partOfSpeech } = input;
      // Never feed a user's saved sentence to the shared generator.
      if (
        !/^[a-z]+(?:[-'’ ][a-z]+){0,4}$/iu.test(termEn) ||
        !/^[\p{Script=Han}，、；（）]{1,32}$/u.test(meaningZh) ||
        (partOfSpeech && !/^[a-z.\p{Script=Han} ]{1,16}$/iu.test(partOfSpeech))
      ) {
        return generate(account, command, input);
      }
      const generic = {
        termEn,
        meaningZh,
        ...(partOfSpeech ? { partOfSpeech } : {}),
      };
      const key = createHmac("sha256", this.secret.key)
        .update(JSON.stringify(["card-en-zh-v1", generic]))
        .digest("hex");
      const existing = await sql<{
        cache_key: string;
      }>`select cache_key from ai.vocabulary_card_access
        where user_id=${account} and command_id=${command}`.execute(this.db);
      if (existing.rows[0] && existing.rows[0].cache_key !== key)
        throw new ConflictException("Vocabulary command already bound");
      const prior = this.pending.get(key);
      const work =
        prior ??
        this.load(key, generic, () => generate(account, command, generic));
      this.pending.set(key, work);
      let card: VocabularyDetailResult;
      try {
        card = await work;
      } finally {
        if (this.pending.get(key) === work) this.pending.delete(key);
      }
      if (!card.senseKey && prior) return generate(account, command, input);
      if (card.senseKey) {
        const bound =
          await sql`insert into ai.vocabulary_card_access(user_id,command_id,cache_key)
          values (${account},${command},${key}) on conflict do nothing returning command_id`.execute(
            this.db,
          );
        if (!bound.rows.length) {
          const match =
            await sql`select 1 from ai.vocabulary_card_access where user_id=${account}
            and command_id=${command} and cache_key=${key}`.execute(this.db);
          if (!match.rows.length)
            throw new ConflictException("Vocabulary command already bound");
        }
      }
      if (!input.sourceEn) return card;
      const duplicate = (s: string) =>
        s
          .normalize("NFKC")
          .trim()
          .toLowerCase()
          .replace(/[.!?。！？]+$/u, "");
      const alternate =
        duplicate(input.sourceEn) === duplicate(card.exampleEn)
          ? { exampleEn: card.sourceEn, exampleZh: card.sourceZh }
          : {};
      return validateVocabularyDetail(input, {
        ...card,
        ...alternate,
        sourceKind: "SAVED",
        sourceEn: input.sourceEn,
        sourceZh: input.sourceZh,
      });
    };
  }
}
