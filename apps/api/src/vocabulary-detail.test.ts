import { Module } from "@nestjs/common";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { NestFastifyApplication } from "@nestjs/platform-fastify";
import { createHttpApp } from "./create-app.js";
import { AUTHENTICATE_ACCESS_TOKEN } from "./presentation/initial-settings.controller.js";
import {
  GENERATE_VOCABULARY_DETAIL,
  VocabularyDetailController,
} from "./presentation/vocabulary-detail.controller.js";
import {
  generateVocabularyDetail,
  InvalidVocabularyDetailError,
  vocabularyDetailTask,
  vocabularyMnemonicInstructions,
  vocabularyMnemonicTask,
} from "./vocabulary-detail.js";

const runMeaning = {
  termEn: "run",
  meaningZh: "经营",
  partOfSpeech: "动词",
  sourceEn: "Lee runs the Cedar Street café.",
  sourceZh: "李在雪松街经营那家咖啡店。",
};
const runExplanation = {
  sourceEn: null,
  sourceZh: null,
  partOfSpeech: "动词",
  phonetic: "/ɹʌn/",
  usagePattern: "run + 企业或机构",
  usageZh: "run 在句中表示经营。主语是第三人称单数，所以用 runs。",
  exampleEn: "They run a small bakery near the station.",
  exampleZh: "他们在车站附近经营一家小面包店。",
  notesZh: ["过去式是 ran，过去分词是 run。"],
  senseKey: "manage",
};
const runMemory = {
  kind: "MEANING",
  captionZh: "松鼠忙着记账、招呼顾客，独自经营整家面包店。",
  illustrationPrompt:
    "A small squirrel wearing an apron manages a bakery counter with a ledger and a loaf of bread.",
};

const callModel = async (task: string) =>
  task === vocabularyDetailTask ? runExplanation : runMemory;
const authenticate = vi.fn(async (token: string) =>
  token === "valid" ? "owner" : null,
);
const generate = vi.fn();

@Module({
  controllers: [VocabularyDetailController],
  providers: [
    { provide: AUTHENTICATE_ACCESS_TOKEN, useValue: { authenticate } },
    { provide: GENERATE_VOCABULARY_DETAIL, useValue: generate },
  ],
})
class TestModule {}

let app: NestFastifyApplication | undefined;
afterEach(async () => {
  await app?.close();
  app = undefined;
  vi.clearAllMocks();
});

describe("vocabulary detail text generation", () => {
  it("asks the mnemonic model for a caption-free sight gag that depicts the exact sense", () => {
    expect(vocabularyMnemonicInstructions).toContain(
      "three different sight gags",
    );
    expect(vocabularyMnemonicInstructions).toContain(
      "a rabbit running in a field is too ordinary",
    );
    expect(vocabularyMnemonicInstructions).toContain("For run + manage");
    expect(vocabularyMnemonicInstructions).toContain("never show a race");
    expect(vocabularyMnemonicInstructions).toContain(
      "The joke must work with no caption",
    );
    expect(vocabularyMnemonicInstructions).toContain(
      "Use MEANING if the sound link is strained",
    );
  });

  it("keeps the saved pair while generating a separate example and sends no saved context to the mnemonic pass", async () => {
    const model = vi.fn(callModel);
    expect(await generateVocabularyDetail(runMeaning, model)).toMatchObject({
      ...runMeaning,
      sourceKind: "SAVED",
      exampleEn: runExplanation.exampleEn,
      senseKey: "manage",
      memory: runMemory,
    });
    expect(model.mock.calls).toEqual([
      [vocabularyDetailTask, runMeaning],
      [vocabularyMnemonicTask, { termEn: "run", senseKey: "manage" }],
    ]);
  });

  it("labels context as generated for a saved expression without a chapter sentence", async () => {
    const input = { termEn: "take care of", meaningZh: "照顾" };
    const model = vi.fn(async (task: string) =>
      task === vocabularyDetailTask
        ? {
            ...runExplanation,
            sourceEn: "I take care of my younger brother after school.",
            sourceZh: "放学后我照顾弟弟。",
            usagePattern: "take care of + 人或动物",
            usageZh: "of 后接照顾的对象。",
            exampleEn: "She takes care of the kittens.",
            exampleZh: "她照顾这些小猫。",
            notesZh: [],
            senseKey: "look-after",
          }
        : runMemory,
    );
    expect(await generateVocabularyDetail(input, model)).toMatchObject({
      ...input,
      sourceKind: "GENERATED",
      sourceZh: "放学后我照顾弟弟。",
      senseKey: "look-after",
    });
  });

  it("rejects a repeated source example and keeps valid detail when optional memory is invalid", async () => {
    await expect(
      generateVocabularyDetail(runMeaning, async (task) =>
        task === vocabularyDetailTask
          ? { ...runExplanation, exampleEn: "Lee runs the Cedar Street café!" }
          : runMemory,
      ),
    ).rejects.toThrow(InvalidVocabularyDetailError);
    await expect(
      generateVocabularyDetail(runMeaning, async (task) =>
        task === vocabularyDetailTask
          ? runExplanation
          : { ...runMemory, captionZh: "" },
      ),
    ).resolves.toMatchObject({ senseKey: null, memory: null });
  });

  it("repairs a bare word in the generated source before asking for memory", async () => {
    const input = { termEn: "starts", meaningZh: "（第三人称单数主语）开始" };
    const model = vi
      .fn()
      .mockResolvedValueOnce({
        ...runExplanation,
        sourceEn: "starts",
        sourceZh: input.meaningZh,
      })
      .mockResolvedValueOnce({
        ...runExplanation,
        sourceEn: "The movie starts at seven.",
        sourceZh: "电影七点开场。",
        senseKey: null,
        phonetic: "invalid IPA",
      });
    await expect(generateVocabularyDetail(input, model)).resolves.toMatchObject(
      {
        sourceKind: "GENERATED",
        sourceEn: "The movie starts at seven.",
        phonetic: null,
        memory: null,
      },
    );
    expect(model.mock.calls).toEqual([
      [vocabularyDetailTask, input],
      [
        vocabularyDetailTask,
        {
          ...input,
          correctionIssues: ["GENERATED_SOURCE_NEEDS_FULL_SENTENCE"],
        },
      ],
    ]);
  });

  it("keeps private items out of the shared mnemonic path and honors a second safety decision", async () => {
    const personal = vi.fn(async () => ({ ...runExplanation, senseKey: null }));
    await expect(
      generateVocabularyDetail(
        { ...runMeaning, termEn: "Cedar Street" },
        personal,
      ),
    ).resolves.toMatchObject({ memory: null, senseKey: null });
    expect(personal).toHaveBeenCalledTimes(1);
    const nonLexical = vi.fn(async () => runExplanation);
    await expect(
      generateVocabularyDetail(
        { ...runMeaning, termEn: "Lee's confidential address: 47" },
        nonLexical,
      ),
    ).resolves.toMatchObject({ memory: null, senseKey: null });
    expect(nonLexical).toHaveBeenCalledTimes(1);
    await expect(
      generateVocabularyDetail(runMeaning, async (task) =>
        task === vocabularyDetailTask
          ? runExplanation
          : { kind: "UNSUITABLE", captionZh: null, illustrationPrompt: null },
      ),
    ).resolves.toMatchObject({ memory: null, senseKey: null });
  });
});

describe("vocabulary detail route", () => {
  const commandId = "9b51fa97-15c2-44c4-90f0-0e1c4ba4de11";
  const url = "/api/v1/knowledge/vocabulary-detail";
  const headers = { authorization: "Bearer valid" };

  it("checks authentication and paired languages before generation", async () => {
    app = await createHttpApp(TestModule);
    const payload = { ...runMeaning, commandId, sourceZh: undefined };
    expect(
      (await app.inject({ method: "POST", url, payload })).statusCode,
    ).toBe(401);
    expect(
      (await app.inject({ method: "POST", url, payload, headers })).statusCode,
    ).toBe(400);
    expect(generate).not.toHaveBeenCalled();
  });

  it("binds metered generation to the authenticated owner and validates the returned sense", async () => {
    app = await createHttpApp(TestModule);
    const payload = { ...runMeaning, commandId };
    const result = await generateVocabularyDetail(runMeaning, callModel);
    generate
      .mockResolvedValueOnce(result)
      .mockResolvedValueOnce({ ...result, meaningZh: "跑步" });
    const response = await app.inject({
      method: "POST",
      url,
      payload,
      headers,
    });
    expect(response.statusCode).toBe(200);
    expect(response.json()).toEqual(result);
    expect(generate).toHaveBeenCalledWith("owner", commandId, runMeaning);
    const failure = await app.inject({ method: "POST", url, payload, headers });
    expect(failure.statusCode).toBe(502);
    expect(failure.json()).toMatchObject({
      error: { code: "AI_OUTPUT_BUSINESS_INVALID" },
    });
  });
});
