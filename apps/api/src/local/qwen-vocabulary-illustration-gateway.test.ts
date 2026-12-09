import type { MeteredProviderCommand } from "@reallanguage/backend-modules/billing";
import { describe, expect, it, vi } from "vitest";
import { configuredVocabularyIllustration, QwenVocabularyIllustrationGateway } from "./qwen-vocabulary-illustration-gateway.js";

const png = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+X2XkAAAAASUVORK5CYII=";
const command: MeteredProviderCommand = {
  accountId: "owner", operationId: "detail", commandId: "detail", operationLabelZh: "生成单词插画",
  callType: "INITIAL_CALL", task: "VOCABULARY_ILLUSTRATION_V1",
  input: { illustrationPrompt: "A friendly cartoon rabbit running a race." },
};
const url = new URL("https://dashscope.aliyuncs.com/api/v1");

describe("Qwen vocabulary illustration gateway", () => {
  it("uses the native mnemonic image endpoint and a metered receipt for one successful output", async () => {
    const fetcher = vi.fn<typeof fetch>().mockResolvedValue(Response.json({
      output: { choices: [{ message: { content: [{ image: png }] } }] },
      usage: { image_count: 1 },
    }));
    const gateway = new QwenVocabularyIllustrationGateway(url, "test-key", { costMicroCny: 100_000, maximumChargeFen: 10 }, fetcher);
    const quote = await gateway.quote(command);
    expect(quote.maximumChargeFen).toBe(10);
    const result = await gateway.execute({ ...command, providerAttemptId: quote.providerAttemptId });
    expect(result.output).toEqual({ mimeType: "image/png", imageBase64: png });
    expect(result.receipt).toEqual({ providerAttemptId: quote.providerAttemptId, modelSource: "dashscope/qwen-image-2.1-turbo", providerCostMicroCny: 100_000 });
    const [path, request] = fetcher.mock.calls[0] ?? [];
    expect(path).toBe("https://dashscope.aliyuncs.com/api/v1/services/aigc/multimodal-generation/generation");
    expect(request?.redirect).toBe("error");
    expect(JSON.parse(String(request?.body))).toMatchObject({
      model: "qwen-image-2.1-turbo",
      input: { messages: [{ content: [{ text: expect.stringContaining("age-appropriate") }] }] },
      parameters: { response_format: "b64_json", n: 1, size: "1024*1024" },
    });
  });

  it("rejects provider artifacts with non-DashScope links before contacting the origin", async () => {
    const fetcher = vi.fn<typeof fetch>().mockResolvedValue(Response.json({
      output: { choices: [{ message: { content: [{ image: "https://example.com/illustration.png" }] } }] },
      usage: { image_count: 1 },
    }));
    const gateway = new QwenVocabularyIllustrationGateway(url, "test-key", { costMicroCny: 100_000, maximumChargeFen: 10 }, fetcher);
    const quote = await gateway.quote(command);
    await expect(gateway.execute({ ...command, providerAttemptId: quote.providerAttemptId })).rejects.toThrow("invalid download address");
    expect(fetcher).toHaveBeenCalledTimes(1);
  });

  it("only falls back to a text credential associated with the official mainland endpoints", () => {
    expect(configuredVocabularyIllustration({ REAL_LANGUAGE_VOCABULARY_IMAGE_ENABLED: "true",
      OPENAI_BASE_URL: "https://dashscope.aliyuncs.com/compatible-mode/v1" }, "test-key")).toBeDefined();
    expect(() => configuredVocabularyIllustration({ REAL_LANGUAGE_VOCABULARY_IMAGE_ENABLED: "true",
      OPENAI_BASE_URL: "https://another-gateway.invalid/v1" }, "distinct-key")).toThrow("Missing vocabulary image provider credential");
  });
});
