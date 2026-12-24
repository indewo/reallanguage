import type { RunMeteredProviderAttempt } from "@reallanguage/backend-modules/billing";
import type { SentenceAudioApplication, SentenceAudioRequest } from "../presentation/sentence-audio.controller.js";
import type { SentenceAudioStore } from "./sentence-audio-store.js";
import { createHash } from "node:crypto";
import { ConflictException } from "@nestjs/common";
import type { AiDeliveryIdentity } from "@reallanguage/backend-modules/ai";

export class MeteredSentenceAudio implements SentenceAudioApplication {
  private readonly pending = new Map<string, Promise<unknown>>();
  constructor(private readonly attempts: Pick<RunMeteredProviderAttempt, "execute">, private readonly store: Pick<SentenceAudioStore, "get"> & Partial<Pick<SentenceAudioStore, "findSaved" | "retain">>,
    private readonly canRegenerate?: (identity: AiDeliveryIdentity) => Promise<boolean>) {}
  async render(accountId: string, request: SentenceAudioRequest) {
    const variant = JSON.stringify(["qwen3-tts-flash", "Jennifer", request.language, request.speed,
      request.requireWordTimings, request.text]);
    const key = JSON.stringify([accountId, variant]);
    // Serialize concurrent cache fills even if different screens use different command IDs.
    while (this.pending.has(key)) await this.pending.get(key);
    const work = this.resolveAudio(accountId, request, variant);
    this.pending.set(key, work);
    try { return await work; }
    finally { if (this.pending.get(key) === work) this.pending.delete(key); }
  }
  private async resolveAudio(accountId: string, request: SentenceAudioRequest, variant: string) {
    const { commandId, retryOfCommandId, retryGeneration, ...originalInput } = request;
    if (retryGeneration && !retryOfCommandId) throw new ConflictException("Missing original speech request");
    const generation = retryGeneration ?? 1;
    const retryCommand = (root: string, index: number) => `sentence-audio-retry-${createHash("sha256").update(index === 1 ? root : `${root}:${index}`).digest("hex")}`;
    if (retryOfCommandId && commandId !== retryCommand(retryOfCommandId, generation)) throw new ConflictException("Invalid speech retry");
    const saved = await this.store.findSaved?.(accountId, variant);
    if (saved) return saved;
    if (retryOfCommandId) {
      const previous = generation === 1 ? retryOfCommandId : retryCommand(retryOfCommandId, generation - 1);
      const previousInput = generation === 1 ? originalInput : { ...originalInput, retryOfCommandId,
        ...(generation > 2 ? { retryGeneration: generation - 1 } : {}) };
      const providerAttemptId = `qwen-tts-${createHash("sha256").update(JSON.stringify([accountId, previous, "TTS_RENDER_V1"])).digest("hex")}`;
      if (!this.canRegenerate || !(await this.canRegenerate({ accountId, commandId: previous,
        task: "TTS_RENDER_V1", providerAttemptId, request: { input: previousInput, operationId: previous, callType: generation === 1 ? "INITIAL_CALL" : "USER_RETRY" } }))) {
        throw new ConflictException("Original speech request is not eligible for a new user attempt");
      }
    }
    const input = retryOfCommandId ? { ...originalInput, retryOfCommandId, ...(retryGeneration ? { retryGeneration } : {}) } : originalInput;
    const result = await this.attempts.execute({ accountId, commandId, operationId: commandId, operationLabelZh: "英文发音",
      task: "TTS_RENDER_V1", callType: retryOfCommandId ? "USER_RETRY" : "INITIAL_CALL", input });
    // Only settled output may be reused without going through billing.
    if (result && typeof result === "object" && "audioObjectRef" in result && typeof result.audioObjectRef === "string") {
      return (await this.store.retain?.(accountId, variant, result.audioObjectRef)) ?? result;
    }
    return result;
  }
  read(accountId: string, objectRef: string) { return this.store.get(accountId, objectRef); }
}
