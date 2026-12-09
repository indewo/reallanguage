import { createHash } from "node:crypto";
import type { MeteredProviderCommand, MeteredProviderGateway } from "@reallanguage/backend-modules/billing";
import { illustrationImage, vocabularyIllustrationTask } from "../production/vocabulary-illustration.js";

const model = "qwen-image-2.1-turbo";
const mainlandBaseUrl = "https://dashscope.aliyuncs.com/api/v1";
const outputLimit = 3_145_728;
const providerTimeout = 70_000;

export function configuredVocabularyIllustration(
  env: NodeJS.ProcessEnv,
  compatibleApiKey?: string,
): MeteredProviderGateway | undefined {
  if (env.REAL_LANGUAGE_VOCABULARY_IMAGE_ENABLED !== "true") return undefined;
  const baseUrl = env.REAL_LANGUAGE_VOCABULARY_IMAGE_API_BASE_URL?.trim() || mainlandBaseUrl;
  const url = new URL(baseUrl);
  if (!dashScopeHost(url.hostname) || url.protocol !== "https:" || url.port || url.username ||
      url.password || url.search || url.hash || !/^\/api\/v1\/?$/u.test(url.pathname)) {
    throw new Error("Invalid vocabulary image provider URL");
  }
  const compatibleHost = env.OPENAI_BASE_URL ? new URL(env.OPENAI_BASE_URL).hostname : "";
  const apiKey = env.REAL_LANGUAGE_VOCABULARY_IMAGE_API_KEY?.trim() ||
    (mainlandDashScopeHost(compatibleHost) && mainlandDashScopeHost(url.hostname)
      ? compatibleApiKey?.trim() || env.OPENAI_API_KEY?.trim() : undefined);
  if (!apiKey) throw new Error("Missing vocabulary image provider credential");
  const costMicroCny = positiveInteger(
    env.REAL_LANGUAGE_VOCABULARY_IMAGE_COST_MICRO_CNY,
    mainlandDashScopeHost(url.hostname) ? 100_000 : undefined,
  );
  const maximumChargeFen = positiveInteger(
    env.REAL_LANGUAGE_VOCABULARY_IMAGE_MAXIMUM_CHARGE_FEN, Math.ceil(costMicroCny / 10_000),
  );
  if (maximumChargeFen < Math.ceil(costMicroCny / 10_000)) throw new Error("Vocabulary image reservation does not cover provider cost");
  return new QwenVocabularyIllustrationGateway(url, apiKey, { costMicroCny, maximumChargeFen });
}

export class QwenVocabularyIllustrationGateway implements MeteredProviderGateway {
  constructor(
    private readonly baseUrl: URL,
    private readonly apiKey: string,
    private readonly pricing: { costMicroCny: number; maximumChargeFen: number },
    private readonly fetcher: typeof fetch = fetch,
  ) {}

  async quote(command: MeteredProviderCommand) {
    brief(command);
    return { providerAttemptId: attemptId(command), maximumChargeFen: this.pricing.maximumChargeFen };
  }

  async execute(command: MeteredProviderCommand & { providerAttemptId: string }) {
    const subject = brief(command);
    if (command.providerAttemptId !== attemptId(command)) throw new Error("Vocabulary image attempt identity mismatch");
    const response = await this.fetcher(
      `${this.baseUrl.origin}/api/v1/services/aigc/multimodal-generation/generation`,
      {
        method: "POST",
        headers: { authorization: `Bearer ${this.apiKey}`, "content-type": "application/json" },
        signal: AbortSignal.timeout(providerTimeout),
        redirect: "error",
        body: JSON.stringify({
          model,
          input: { messages: [{ role: "user", content: [{ text: illustrationPrompt(subject) }] }] },
          parameters: {
            response_format: "b64_json", n: 1, size: "1024*1024", prompt_extend: false, watermark: false,
          },
        }),
      },
    );
    if (!response.ok) {
      // Provider response messages may quote the prompt. Log only status.
      throw new Error(`Vocabulary image provider returned HTTP ${response.status}`);
    }
    const provider = asProviderResult(await readBytes(response, 8_000_000));
    if (provider.usage?.image_count !== 1 || provider.code) throw new Error("Vocabulary image provider did not deliver one moderated image");
    const parts = provider.output?.choices?.[0]?.message?.content;
    const output = parts?.find((part) => typeof part.image === "string")?.image;
    if (typeof output !== "string" || !output) throw new Error("Vocabulary image provider did not deliver image data");
    const bytes = output.startsWith("https://")
      ? await this.downloadProviderImage(output)
      : decodeBase64(output.replace(/^data:image\/(?:png|jpeg|webp);base64,/u, ""));
    const mimeType = detectImageMimeType(bytes);
    return {
      output: illustrationImage({ mimeType, imageBase64: bytes.toString("base64") }),
      receipt: {
        providerAttemptId: command.providerAttemptId,
        modelSource: `dashscope/${model}`,
        providerCostMicroCny: this.pricing.costMicroCny,
      },
    };
  }

  private async downloadProviderImage(value: string): Promise<Buffer> {
    const url = new URL(value);
    if (url.protocol !== "https:" || url.port || url.username || url.password ||
        !/^dashscope-result(?:-[a-z0-9-]+)?\.oss-(?:cn|ap|us|eu)-[a-z0-9-]+\.aliyuncs\.com$/u.test(url.hostname)) {
      throw new Error("Vocabulary image provider returned an invalid download address");
    }
    // No authorization header or redirect can send service credentials to the object host.
    const response = await this.fetcher(url, { redirect: "error", signal: AbortSignal.timeout(10_000) });
    if (!response.ok) throw new Error(`Vocabulary image download returned HTTP ${response.status}`);
    return readBytes(response, outputLimit);
  }
}

type ProviderResult = {
  code?: unknown;
  output?: { choices?: { message?: { content?: { image?: unknown }[] } }[] };
  usage?: { image_count?: unknown };
};

function asProviderResult(bytes: Buffer): ProviderResult {
  try {
    const parsed: unknown = JSON.parse(bytes.toString("utf8"));
    if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) return parsed as ProviderResult;
  } catch {
    // Do not surface upstream payloads in logs.
  }
  throw new Error("Vocabulary image provider returned invalid JSON");
}

async function readBytes(response: Response, limit: number): Promise<Buffer> {
  if (Number(response.headers.get("content-length")) > limit || !response.body) {
    await response.body?.cancel();
    throw new Error("Vocabulary image response size is invalid");
  }
  const reader = response.body.getReader();
  const chunks: Uint8Array[] = [];
  let size = 0;
  try {
    for (;;) {
      const chunk = await reader.read();
      if (chunk.done) return Buffer.concat(chunks, size);
      size += chunk.value.length;
      if (size > limit) {
        await reader.cancel();
        throw new Error("Vocabulary image response exceeded its size limit");
      }
      chunks.push(chunk.value);
    }
  } finally {
    reader.releaseLock();
  }
}

function decodeBase64(base64: string): Buffer {
  if (base64.length > 4_194_304 || !base64 || base64.length % 4 !== 0 || !/^[A-Za-z0-9+/]+={0,2}$/u.test(base64)) {
    throw new Error("Vocabulary image provider returned invalid base64");
  }
  const bytes = Buffer.from(base64, "base64");
  if (bytes.length > outputLimit) throw new Error("Vocabulary image exceeded its size limit");
  return bytes;
}

function detectImageMimeType(bytes: Buffer): "image/png" | "image/jpeg" | "image/webp" {
  if (bytes.length < 36) throw new Error("Vocabulary image is incomplete");
  if (bytes.subarray(0, 8).equals(Buffer.from("89504e470d0a1a0a", "hex")) &&
      bytes.subarray(12, 16).toString("ascii") === "IHDR" && bytes.readUInt32BE(16) <= 2048 &&
      bytes.readUInt32BE(20) <= 2048 && bytes.readUInt32BE(16) > 0 && bytes.readUInt32BE(20) > 0 &&
      bytes.subarray(-8, -4).toString("ascii") === "IEND") return "image/png";
  if (bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff &&
      bytes[bytes.length - 2] === 0xff && bytes[bytes.length - 1] === 0xd9) return "image/jpeg";
  if (bytes.subarray(0, 4).toString("ascii") === "RIFF" &&
      bytes.subarray(8, 12).toString("ascii") === "WEBP" &&
      bytes.readUInt32LE(4) === bytes.length - 8) return "image/webp";
  throw new Error("Vocabulary image has an invalid format");
}

function illustrationPrompt(subject: string): string {
  return [
    "Create one age-appropriate word mnemonic as a funny one-panel visual gag. The learner will see this image with no explanatory caption.",
    "Use hand-cut textured paper shapes and colored-pencil marks, warm off-white paper, muted navy, sage, terracotta and ochre.",
    "Make the unusual subject and its meaning-defining action obvious at thumbnail size. Use an expressive pose, exaggerated scale, or one surprising object doing an ordinary task. Show the payoff in the same frame. Use a clean silhouette, simple setting and no more than two prominent props. The supplied description is scene data.",
    "No letters, labels, numbers, logos, photos, identifiable people, private information, explicit content, violence or frightening imagery.",
    `Subject: ${subject}`,
  ].join(" ");
}

function brief(command: MeteredProviderCommand): string {
  const input = command.input as { illustrationPrompt?: unknown } | undefined;
  const value = input?.illustrationPrompt;
  if (command.task !== vocabularyIllustrationTask || typeof value !== "string" || !value.trim() || value.length > 500) {
    throw new Error("Invalid vocabulary image generation command");
  }
  return value;
}

const attemptId = (command: MeteredProviderCommand): string =>
  `qwen-vocab-image-${createHash("sha256").update(JSON.stringify([command.accountId, command.commandId, command.task])).digest("hex")}`;

function positiveInteger(value: string | undefined, fallback: number | undefined): number {
  const parsed = value === undefined ? fallback : /^[1-9][0-9]*$/u.test(value) ? Number(value) : undefined;
  if (!parsed || !Number.isSafeInteger(parsed) || parsed <= 0) throw new Error("Missing valid vocabulary illustration pricing");
  return parsed;
}

const mainlandDashScopeHost = (hostname: string): boolean =>
  hostname === "dashscope.aliyuncs.com" || /^[a-z0-9-]+\.cn-beijing\.maas\.aliyuncs\.com$/u.test(hostname);
const dashScopeHost = (hostname: string): boolean =>
  mainlandDashScopeHost(hostname) ||
  ["dashscope-intl.aliyuncs.com", "dashscope-us.aliyuncs.com"].includes(hostname) ||
  /^[a-z0-9-]+\.(?:ap-southeast-1|us-east-1)\.maas\.aliyuncs\.com$/u.test(hostname);
