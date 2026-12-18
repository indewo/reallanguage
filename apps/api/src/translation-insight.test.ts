import { Module } from "@nestjs/common";
import type { NestFastifyApplication } from "@nestjs/platform-fastify";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createHttpApp } from "./create-app.js";
import { AUTHENTICATE_ACCESS_TOKEN } from "./presentation/initial-settings.controller.js";
import { CHECK_CONTENT_SAFETY_APPLICATION } from "./presentation/safety-check.controller.js";
import {
  GENERATE_TRANSLATION_INSIGHT,
  TranslationInsightController,
} from "./presentation/translation-insight.controller.js";
import {
  generateInsight,
  InvalidTranslationInsightError,
  suggestedExpressions,
  translationGrammarInstructions,
  translationTermInstructions,
  validTerm,
} from "./translation-insight.js";

const context = {
  textEn: "Can you pick me up at 5?",
  textZh: "你可以五点来接我吗？",
};
const word = { ...context, kind: "WORD" as const, termEn: "pick" };
const phrase = {
  ...context,
  kind: "FIXED_EXPRESSION" as const,
  termEn: "pick me up",
};
const lexical = {
  meaningZh: "接我",
  partOfSpeech: "动词短语",
  phonetic: null,
  usageZh: "表示接人，代词放在中间。",
  exampleEn: "My sister can pick me up after class.",
  exampleZh: "我姐姐可以下课后来接我。",
  collocations: [{ textEn: "pick them up", textZh: "接他们" }],
  otherSenses: [],
};
const grammar = { ...context, kind: "GRAMMAR" as const };
const structure = {
  titleZh: "请人帮忙",
  patternEn: "Can you [动作]?",
  usageZh: "用来请对方帮忙。",
  parts: [
    { textEn: "Can", roleZh: "情态动词", textZh: "用来提出请求" },
    { textEn: "you", roleZh: "主语", textZh: "指对方" },
    { textEn: "pick me up", roleZh: "动词短语", textZh: "来接我" },
    { textEn: "at 5?", roleZh: "时间状语", textZh: "在五点" },
  ],
  variations: [
    { textEn: "Can you open the door?", textZh: "你能帮我开门吗？" },
  ],
  replies: [{ textEn: "Of course.", textZh: "当然可以。" }],
};

describe("contextual translation insight", () => {
  it("scopes grammar claims to the utterance for single words, expressions and sentences", () => {
    for (const prompt of [
      translationTermInstructions(true),
      translationTermInstructions(false),
      translationGrammarInstructions,
    ]) {
      expect(prompt).toContain(
        "Never infer a universal usage ban from a single example",
      );
      expect(prompt).toContain(
        "unless this utterance actually makes a comparison",
      );
      expect(prompt).toContain("Omit uncertain or unrelated restrictions");
    }
  });

  it("keeps the reusable core without names, numeric details or nested fragments", () => {
    const phrase = (textEn: string) => ({ textEn, textZh: "搭配" });
    expect(
      suggestedExpressions("Let's meet at River School at 10.", [
        phrase("River School"),
        phrase("at River School"),
        phrase("at 10"),
      ]),
    ).toEqual([]);
    expect(
      suggestedExpressions("Look after Sam tomorrow.", [
        phrase("Look after"),
        phrase("Look after Sam"),
        phrase("after Sam"),
      ]),
    ).toEqual([phrase("Look after")]);
  });
  it("matches whole English tokens only and preserves contractions, accents, case and hyphens", () => {
    const textEn = "I'm enjoying a well-known café. It isn't crowded.";
    for (const termEn of ["I’m", "well-known", "café", "isn't", "it"])
      expect(validTerm({ ...word, textEn, termEn })).toBe(true);
    for (const termEn of [
      "well",
      "known",
      "isn",
      "enjoy",
      "cafe",
      "I",
      "I’m enjoying",
    ])
      expect(validTerm({ ...word, textEn, termEn })).toBe(false);
    expect(validTerm(phrase)).toBe(true);
    expect(validTerm({ ...phrase, termEn: "pick up" })).toBe(false);
    expect(validTerm({ ...phrase, termEn: "pick" })).toBe(false);
  });

  it("discards invented, duplicate or malformed optional suggestions", () => {
    const pair = { textEn: phrase.termEn, textZh: lexical.meaningZh };
    expect(
      suggestedExpressions(context.textEn, [
        pair,
        pair,
        { ...pair, textEn: "pick up" },
      ]),
    ).toEqual([pair]);
    expect(
      suggestedExpressions(context.textEn, [
        { ...pair, textZh: "pick me up" },
        null,
        ["pick"],
      ]),
    ).toEqual([]);
  });

  it("does not present the same phrase as its own alternative", async () => {
    const result = await generateInsight(phrase, async () => ({
      ...lexical,
      collocations: [
        { textEn: "Pick me up", textZh: "接我" },
        ...lexical.collocations,
        ...lexical.collocations,
      ],
    }));
    expect(result).toEqual({
      ...lexical,
      kind: phrase.kind,
      termEn: phrase.termEn,
    });
  });

  it("preserves fixed chunks, even if the model's short pattern drops a word", async () => {
    const result = await generateInsight(grammar, async () => ({
      ...structure,
      patternEn: "Can you [时间]?",
      parts: structure.parts.map((part, i) => ({
        ...part,
        slotZh: i === 3 ? "时间" : null,
      })),
    }));
    expect(result).toMatchObject({ patternEn: "Can you pick me up [时间]?" });
  });

  it("asks for a complete repair of the failed grammar fields without echoing invalid values", async () => {
    const ask = vi
      .fn()
      .mockResolvedValueOnce({
        ...structure,
        usageZh: "untrusted response",
        replies: [{ textEn: "Yes.", textZh: "untrusted response" }],
      })
      .mockResolvedValueOnce(structure);
    expect(await generateInsight(grammar, ask)).toMatchObject({
      usageZh: structure.usageZh,
      replies: structure.replies,
    });
    expect(ask).toHaveBeenCalledTimes(2);
    const repair = ask.mock.calls[1]?.[0].correction;
    expect(repair).toContain("usageZh");
    expect(repair).toContain("replies");
    expect(repair).not.toContain("untrusted response");
    expect(translationGrammarInstructions).toContain("input.correction");
  });

  it("requests a new variation instead of accepting a copy or changing the source", async () => {
    const ask = vi
      .fn()
      .mockResolvedValueOnce({
        ...structure,
        variations: [{ ...context, textEn: context.textEn.toUpperCase() }],
      })
      .mockResolvedValueOnce(structure);
    expect(await generateInsight(grammar, ask)).toMatchObject({
      variations: structure.variations,
    });
    expect(ask).toHaveBeenLastCalledWith({
      ...grammar,
      correction: expect.stringContaining("variation"),
    });
  });

  it("asks for the single word's own grammatical category inside a phrase", async () => {
    const ask = vi
      .fn()
      .mockResolvedValueOnce(lexical)
      .mockResolvedValueOnce({
        ...lexical,
        partOfSpeech: "动词",
        phonetic: "/pɪk/",
      });
    expect(await generateInsight(word, ask)).toMatchObject({
      termEn: "pick",
      partOfSpeech: "动词",
      phonetic: "/pɪk/",
    });
    expect(ask).toHaveBeenCalledTimes(2);
  });

  it("repairs omitted source words once, checks the numeric detail and returns roles paired with their actual excerpts", async () => {
    const ask = vi
      .fn()
      .mockResolvedValueOnce({
        ...structure,
        parts: structure.parts.slice(0, 3),
      })
      .mockResolvedValueOnce(structure);
    const result = await generateInsight(grammar, ask);
    expect(ask).toHaveBeenCalledTimes(2);
    expect(ask).toHaveBeenLastCalledWith({
      ...grammar,
      correction: expect.any(String),
    });
    expect(result).toMatchObject({
      kind: "GRAMMAR",
      parts: structure.parts.map(({ textEn, roleZh, textZh }) => ({
        textEn,
        textZh: roleZh + "，" + textZh,
      })),
      variations: structure.variations,
      replies: structure.replies,
    });
    await expect(
      generateInsight(
        { ...grammar, textEn: context.textEn.replace("5", "6") },
        async () => structure,
      ),
    ).rejects.toThrow(InvalidTranslationInsightError);
  });

  it("does not retry transport errors or turn invalid generated text into guidance", async () => {
    const ask = vi.fn().mockRejectedValue(new Error("offline"));
    await expect(generateInsight(word, ask)).rejects.toThrow("offline");
    expect(ask).toHaveBeenCalledTimes(1);
    for (const bad of [
      { exampleEn: word.textEn },
      { meaningZh: "pick" },
      { usageZh: " " },
      { exampleZh: "English" },
    ]) {
      await expect(
        generateInsight(word, async () => ({ ...lexical, ...bad })),
      ).rejects.toThrow(InvalidTranslationInsightError);
    }
  });
});

const auth = vi.fn(async (token: string) =>
  token === "valid" ? "owner" : null,
);
const execute = vi.fn();
const generate = vi.fn();
@Module({
  controllers: [TranslationInsightController],
  providers: [
    { provide: AUTHENTICATE_ACCESS_TOKEN, useValue: { authenticate: auth } },
    { provide: CHECK_CONTENT_SAFETY_APPLICATION, useValue: { execute } },
    { provide: GENERATE_TRANSLATION_INSIGHT, useValue: generate },
  ],
})
class TestModule {}

describe("translation insight route", () => {
  const route = {
    method: "POST" as const,
    url: "/api/v1/knowledge/translation-insight",
  };
  const headers = { authorization: "Bearer valid", "x-request-id": "test" };
  const payload = { ...phrase, commandId: "selection-1" };
  let app: NestFastifyApplication;
  const errorLogger = vi.fn();
  beforeEach(async () => {
    app = await createHttpApp(TestModule, { errorLogger });
    execute.mockResolvedValue({ status: "PASSED" });
  });
  afterEach(async () => {
    await app.close();
    vi.clearAllMocks();
  });

  it("checks the account and selection before any metered call", async () => {
    expect((await app.inject({ ...route, payload })).statusCode).toBe(401);
    for (const bad of [
      { accountId: "other" },
      { kind: "WORD" },
      { kind: "GRAMMAR" },
      { termEn: undefined },
      { textZh: "" },
      { commandId: "" },
      { textEn: "x".repeat(1801) },
      { termEn: "not present" },
    ]) {
      expect(
        (
          await app.inject({
            ...route,
            headers,
            payload: { ...payload, ...bad },
          })
        ).statusCode,
      ).toBe(400);
    }
    expect(execute).not.toHaveBeenCalled();
    expect(generate).not.toHaveBeenCalled();
  });

  it("checks the full pair and does not generate blocked input", async () => {
    execute.mockResolvedValueOnce({
      status: "BLOCKED",
      safetyCaseId: "blocked",
    });
    const failure = await app.inject({ ...route, headers, payload });
    expect(failure.statusCode).toBe(422);
    expect(failure.json().error.code).toBe("CONTENT_BLOCKED");
    expect(execute).toHaveBeenCalledWith(
      expect.objectContaining({
        accountId: "owner",
        text: [phrase.textEn, phrase.textZh].join("\n"),
      }),
    );
    expect(generate).not.toHaveBeenCalled();
  });

  it("logs only a safe failure category after one repair and preserves the public 502 response", async () => {
    const ask = vi.fn().mockResolvedValue({
      ...structure,
      replies: [{ textEn: "Yes.", textZh: "untrusted response" }],
    });
    generate.mockImplementationOnce(() => generateInsight(grammar, ask));
    const result = await app.inject({
      ...route,
      headers,
      payload: { ...grammar, commandId: "grammar-1" },
    });
    expect(result.statusCode).toBe(502);
    expect(ask).toHaveBeenCalledTimes(2);
    expect(result.json().error).toMatchObject({
      code: "AI_OUTPUT_BUSINESS_INVALID",
      details: {},
      retryable: true,
    });
    expect(result.body).not.toContain("replies");
    expect(errorLogger).toHaveBeenCalledWith(
      expect.objectContaining({
        errorMessage: "Translation insight rejected (GRAMMAR/replies)",
      }),
    );
    const log = JSON.stringify(errorLogger.mock.calls);
    expect(log).not.toContain("untrusted response");
    expect(log).not.toContain(context.textEn);
    expect(log).not.toContain(context.textZh);
  });

  it("binds the result to the selection and separates safety and generation replay keys", async () => {
    const result = { ...lexical, termEn: phrase.termEn, kind: phrase.kind };
    generate
      .mockResolvedValueOnce(result)
      .mockResolvedValueOnce({ ...result, termEn: "unrelated" })
      .mockResolvedValueOnce({
        ...result,
        termEn: word.termEn,
        kind: word.kind,
      });
    const first = await app.inject({ ...route, headers, payload });
    expect(first.statusCode).toBe(200);
    expect(first.json()).toEqual(result);
    expect(first.headers["cache-control"]).toBe("no-store");
    expect(generate).toHaveBeenCalledWith(
      "owner",
      expect.stringMatching(/^ti-/),
      phrase,
    );
    const mismatch = await app.inject({ ...route, headers, payload });
    expect(mismatch.statusCode).toBe(502);
    expect(mismatch.json().error.code).toBe("AI_OUTPUT_BUSINESS_INVALID");
    await app.inject({
      ...route,
      headers,
      payload: { ...word, commandId: "selection-2" },
    });
    expect(new Set(execute.mock.calls.map(([cmd]) => cmd.commandId)).size).toBe(
      1,
    );
    expect(generate.mock.calls[1]?.[1]).toBe(generate.mock.calls[0]?.[1]);
    expect(generate.mock.calls[2]?.[1]).not.toBe(generate.mock.calls[0]?.[1]);
  });
});
