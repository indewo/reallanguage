import { createCipheriv, createDecipheriv, createHash, createHmac, hkdfSync, randomBytes, randomUUID } from "node:crypto";
import { NotFoundException, ServiceUnavailableException } from "@nestjs/common";
import type { AiResultDeliveryReader } from "@reallanguage/backend-modules/ai";
import { vocabularyDetailTask } from "../vocabulary-detail.js";
import type { VocabularyCards } from "./vocabulary-cards.js";
import {
  AiChargeReconciliationRequiredError,
  AiDeliveryUnavailableError,
  type ExistingAiChargeReader,
  type RunMeteredProviderAttempt,
} from "@reallanguage/backend-modules/billing";
import { sql, type Kysely } from "kysely";

export const vocabularyIllustrationTask = "VOCABULARY_ILLUSTRATION_V1";
const illustrationVersion = "en-US:zh-CN:paper-cartoon:v1";
const leaseMs = 120_000;

type MemoryKind = "SOUND" | "MEANING";
type IllustrationImage = { mimeType: "image/png" | "image/jpeg" | "image/webp"; imageBase64: string };
export type VocabularyIllustration = IllustrationImage & { memoryKind: MemoryKind; captionZh: string };
type IllustrationSeed = {
  termEn: string;
  meaningZh: string;
  senseKey: string;
  memoryKind: MemoryKind;
  captionZh: string;
  illustrationPrompt: string;
};

type IllustrationClaim =
  | { status: "COMPLETED"; illustration: VocabularyIllustration }
  | { status: "CLAIMED"; cacheKey: string; token: string; owner: ClaimOwner }
  | { status: "PROCESSING" };
type ClaimOwner = Readonly<{ accountId: string; commandId: string }>;

interface VocabularyIllustrationStore {
  claim(termEn: string, meaningZh: string, canonicalKey: string, owner: ClaimOwner): Promise<IllustrationClaim>;
  reassign(cacheKey: string, token: string, owner: ClaimOwner): Promise<boolean>;
  complete(cacheKey: string, token: string, illustration: VocabularyIllustration): Promise<boolean>;
  release(cacheKey: string, token: string): Promise<void>;
}

export class GenerateVocabularyIllustration {
  constructor(
    private readonly details: AiResultDeliveryReader,
    private readonly charges: Required<Pick<ExistingAiChargeReader, "readAttempt">>,
    private readonly images: VocabularyIllustrationStore,
    private readonly attempts?: Pick<RunMeteredProviderAttempt, "execute">,
    private readonly cards?: Pick<VocabularyCards, "source">,
  ) {}

  private async detailOutput(accountId: string, detailCommandId: string) {
    const card = await this.cards?.source(accountId, detailCommandId);
    if (card) return card;
    // Authenticate the source text operation before any access to the shared cache.
    const detail = await this.details.readExisting({
      accountId, commandId: detailCommandId, task: vocabularyDetailTask, historicalAttemptIds: [],
    });
    if (detail.status === "PROCESSING" || detail.status === "EXPIRED") throw new AiDeliveryUnavailableError(detail.status);
    if (detail.status !== "COMPLETED") throw new NotFoundException();
    if (await this.chargeStatus(accountId, detail.providerAttemptId) !== "SETTLED") throw new AiChargeReconciliationRequiredError();
    return asRecord(asRecord(detail.result)?.output);
  }

  async execute(accountId: string, detailCommandId: string): Promise<VocabularyIllustration> {
    const output = await this.detailOutput(accountId, detailCommandId);
    if (output?.memory === null && output.senseKey === null) throw new NotFoundException();
    const seed = illustrationSeed(output);
    const termEn = normalizeTerm(seed.termEn);
    const canonicalKey = createHash("sha256").update(JSON.stringify([
      illustrationVersion, termEn, seed.senseKey,
    ])).digest("hex");
    const owner = { accountId, commandId: detailCommandId };
    const claim = await this.images.claim(termEn, normalizeMeaning(seed.meaningZh), canonicalKey, owner);
    if (claim.status === "COMPLETED") return claim.illustration;
    if (claim.status === "PROCESSING") throw new AiDeliveryUnavailableError("PROCESSING");
    const { cacheKey } = claim;
    let settled = false;
    try {
      const previous = await this.details.readExisting({
        ...claim.owner, task: vocabularyIllustrationTask, historicalAttemptIds: [],
      });
      if (previous.status === "COMPLETED") {
        const originalSeed = illustrationSeed(await this.detailOutput(claim.owner.accountId, claim.owner.commandId));
        const status = await this.chargeStatus(claim.owner.accountId, previous.providerAttemptId);
        const storedImage = asRecord(previous.result)?.output;
        // A completed encrypted envelope is written before billing settlement.
        // Replay the exact command when only settlement was interrupted.
        const image = status === "RESERVED" ? await this.generate(claim.owner, originalSeed) : storedImage;
        if (status !== "RESERVED" && status !== "SETTLED") throw new AiChargeReconciliationRequiredError();
        settled = true;
        const result = {
          ...illustrationImage(image),
          memoryKind: originalSeed.memoryKind, captionZh: originalSeed.captionZh,
        };
        return await this.publish(cacheKey, claim.token, result);
      }
      if (previous.status === "PROCESSING" || previous.status === "INVALID_DELIVERY") {
        settled = true; // Upstream outcome is unknown. Keep the original attempt for recovery.
        throw new AiDeliveryUnavailableError("PROCESSING");
      }
      if (!(await this.images.reassign(cacheKey, claim.token, owner))) throw new AiDeliveryUnavailableError("PROCESSING");
      const image = await this.generate(owner, seed);
      settled = true;
      return await this.publish(cacheKey, claim.token, { ...image, memoryKind: seed.memoryKind, captionZh: seed.captionZh });
    } catch (error) {
      if (!settled && !(error instanceof AiChargeReconciliationRequiredError)) {
        await this.images.release(cacheKey, claim.token).catch(() => {});
      }
      throw error;
    }
  }

  private async chargeStatus(accountId: string, providerAttemptId: string) {
    const receipts = await this.charges.readAttempt(accountId, providerAttemptId);
    return receipts.length === 1 ? receipts[0]?.status : undefined;
  }

  private async generate(owner: ClaimOwner, seed: IllustrationSeed): Promise<IllustrationImage> {
    if (!this.attempts) throw new ServiceUnavailableException("Vocabulary illustration is unavailable");
    return illustrationImage(await this.attempts.execute({
      ...owner, operationId: owner.commandId, operationLabelZh: "生成单词插画",
      task: vocabularyIllustrationTask, callType: "INITIAL_CALL",
      input: { illustrationPrompt: seed.illustrationPrompt },
    }));
  }

  private async publish(cacheKey: string, token: string, result: VocabularyIllustration): Promise<VocabularyIllustration> {
    if (!(await this.images.complete(cacheKey, token, result))) throw new Error("Vocabulary illustration claim expired");
    return result;
  }
}

/**
 * The shared table holds generated art and its matching generic caption only.
 * A short committed lease avoids holding a DB transaction during the model call.
 */
export class KyselyVocabularyIllustrationStore implements VocabularyIllustrationStore {
  private readonly key: Buffer;
  private readonly aliasKey: Buffer;

  constructor(
    private readonly database: Kysely<unknown>,
    private readonly secret: { key: Uint8Array; version: number },
    private readonly clock = { now: () => new Date() },
  ) {
    this.key = Buffer.from(hkdfSync(
      "sha256", secret.key, Buffer.from("reallanguage:ai:vocabulary-illustration:v1"),
      Buffer.from("encryption"), 32,
    ));
    this.aliasKey = Buffer.from(hkdfSync(
      "sha256", secret.key, Buffer.from("reallanguage:ai:vocabulary-illustration:v1"),
      Buffer.from("gloss-alias"), 32,
    ));
  }

  private async resolveKey(database: Kysely<unknown>, termEn: string, meaningZh: string, canonicalKey: string): Promise<string> {
    // The model may phrase the same exact sense differently on separate accounts.
    // A durable alias selects one canonical key before either request can generate.
    const alias = createHmac("sha256", this.aliasKey)
      .update(JSON.stringify([illustrationVersion, termEn, meaningZh])).digest("hex");
    const inserted = await sql<{ cache_key: string }>`insert into ai.vocabulary_illustration_aliases (alias_key,cache_key)
      values (${alias},${canonicalKey}) on conflict (alias_key) do nothing returning cache_key`.execute(database);
    if (inserted.rows[0]) return inserted.rows[0].cache_key;
    const existing = await sql<{ cache_key: string }>`select cache_key from ai.vocabulary_illustration_aliases
      where alias_key=${alias}`.execute(database);
    const cacheKey = existing.rows[0]?.cache_key;
    if (!cacheKey) throw new Error("Vocabulary illustration alias could not be resolved");
    return cacheKey;
  }

  async claim(termEn: string, meaningZh: string, canonicalKey: string, owner: ClaimOwner): Promise<IllustrationClaim> {
    return this.database.transaction().execute(async (transaction) => {
      const cacheKey = await this.resolveKey(transaction, termEn, meaningZh, canonicalKey);
      return this.claimByKey(transaction, cacheKey, owner);
    });
  }

  private async claimByKey(database: Kysely<unknown>, cacheKey: string, owner: ClaimOwner): Promise<IllustrationClaim> {
    const token = randomUUID();
    const now = this.clock.now();
    const until = new Date(now.getTime() + leaseMs);
    const claimed = await sql<{ claim_account_id: string; claim_command_id: string }>`
      insert into ai.vocabulary_illustrations as cache (cache_key,claim_token,claim_until,claim_account_id,claim_command_id)
      values (${cacheKey},${token},${until},${owner.accountId},${owner.commandId})
      on conflict (cache_key) do update set claim_token=excluded.claim_token, claim_until=excluded.claim_until
      where cache.result_ciphertext is null and cache.claim_until <= ${now}
      returning claim_account_id,claim_command_id`.execute(database);
    const acquired = claimed.rows[0];
    if (acquired) return { status: "CLAIMED", cacheKey, token, owner: {
      accountId: acquired.claim_account_id, commandId: acquired.claim_command_id,
    } };
    const existing = await sql<{ result_ciphertext: Uint8Array | null; key_version: number | null }>`
      select result_ciphertext,key_version from ai.vocabulary_illustrations where cache_key=${cacheKey}`.execute(database);
    const row = existing.rows[0];
    if (!row?.result_ciphertext) return { status: "PROCESSING" };
    if (row.key_version !== this.secret.version) throw new Error("Vocabulary illustration cannot be decrypted with the configured key");
    const bytes = Buffer.from(row.result_ciphertext);
    const cipher = createDecipheriv("aes-256-gcm", this.key, bytes.subarray(0, 12));
    cipher.setAAD(Buffer.from(cacheKey));
    cipher.setAuthTag(bytes.subarray(12, 28));
    const result = asRecord(JSON.parse(Buffer.concat([cipher.update(bytes.subarray(28)), cipher.final()]).toString("utf8")));
    return { status: "COMPLETED", illustration: { ...illustrationImage(result), ...memoryCaption(result) } };
  }

  async complete(cacheKey: string, token: string, illustration: VocabularyIllustration): Promise<boolean> {
    const nonce = randomBytes(12);
    const cipher = createCipheriv("aes-256-gcm", this.key, nonce);
    cipher.setAAD(Buffer.from(cacheKey));
    const bytes = Buffer.concat([cipher.update(JSON.stringify(illustration), "utf8"), cipher.final()]);
    const ciphertext = Buffer.concat([nonce, cipher.getAuthTag(), bytes]);
    const saved = await sql`update ai.vocabulary_illustrations
      set claim_token=null,claim_until=null,claim_account_id=null,claim_command_id=null,
        result_ciphertext=${ciphertext},key_version=${this.secret.version}
      where cache_key=${cacheKey} and claim_token=${token} returning cache_key`.execute(this.database);
    return saved.rows.length === 1;
  }

  async reassign(cacheKey: string, token: string, owner: ClaimOwner): Promise<boolean> {
    const updated = await sql`update ai.vocabulary_illustrations
      set claim_account_id=${owner.accountId},claim_command_id=${owner.commandId}
      where cache_key=${cacheKey} and claim_token=${token} returning cache_key`.execute(this.database);
    return updated.rows.length === 1;
  }

  async release(cacheKey: string, token: string): Promise<void> {
    await sql`delete from ai.vocabulary_illustrations where cache_key=${cacheKey} and claim_token=${token}`.execute(this.database);
  }
}

const normalizeTerm = (term: string): string =>
  term.normalize("NFKC").toLowerCase().replace(/[’‘]/gu, "'").trim().replace(/\s+/gu, " ");
const normalizeMeaning = (meaning: string): string =>
  meaning.normalize("NFKC").trim().replace(/\s+/gu, " ");
const asRecord = (value: unknown): Record<string, unknown> | undefined =>
  value !== null && typeof value === "object" && !Array.isArray(value)
    ? value as Record<string, unknown> : undefined;

function illustrationSeed(value: unknown): IllustrationSeed {
  const detail = asRecord(value);
  const memory = asRecord(detail?.memory);
  const termEn = detail?.termEn;
  const meaningZh = detail?.meaningZh;
  const senseKey = detail?.senseKey;
  const illustrationPrompt = memory?.illustrationPrompt;
  if (typeof termEn !== "string" || !normalizeTerm(termEn) || termEn.length > 150 ||
      typeof meaningZh !== "string" || !normalizeMeaning(meaningZh) || meaningZh.length > 320 ||
      typeof senseKey !== "string" || !/^[a-z]+(?:-[a-z]+)*$/u.test(senseKey) || senseKey.length < 2 || senseKey.length > 48 ||
      typeof illustrationPrompt !== "string" || !illustrationPrompt.trim() || illustrationPrompt.length > 500) {
    throw new Error("Invalid saved vocabulary illustration brief");
  }
  return { termEn, meaningZh, senseKey, illustrationPrompt, ...memoryCaption({ memoryKind: memory?.kind, captionZh: memory?.captionZh }) };
}

function memoryCaption(value: Record<string, unknown> | undefined): Pick<VocabularyIllustration, "memoryKind" | "captionZh"> {
  const { memoryKind, captionZh } = value ?? {};
  if ((memoryKind !== "SOUND" && memoryKind !== "MEANING") ||
      typeof captionZh !== "string" || !captionZh.trim() || captionZh.length > 120) {
    throw new Error("Invalid vocabulary illustration caption");
  }
  return { memoryKind, captionZh };
}

export function illustrationImage(value: unknown): IllustrationImage {
  const candidate = asRecord(value);
  const mimeType = candidate?.mimeType;
  const imageBase64 = candidate?.imageBase64;
  if ((mimeType !== "image/png" && mimeType !== "image/jpeg" && mimeType !== "image/webp") ||
      typeof imageBase64 !== "string" || imageBase64.length > 4_194_304 ||
      !imageBase64 || imageBase64.length % 4 !== 0 || !/^[A-Za-z0-9+/]+={0,2}$/u.test(imageBase64)) {
    throw new Error("Invalid vocabulary illustration image");
  }
  return { mimeType, imageBase64 };
}
