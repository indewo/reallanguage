import { describe, expect, it, vi } from "vitest";
import {
  generateBilingualPassages,
  textBatches,
} from "./generate-bilingual-passages.js";

const cmd = {
  accountId: "test",
  commandId: "review",
  sourceType: "DIARY" as const,
  contentShape: "ARTICLE" as const,
  text: "我需要再找找发票。",
};
const safety = { execute: async () => ({ status: "PASSED" as const }) };
const wording = {
  paragraphs: [
    {
      sourceText: cmd.text,
      textZh: cmd.text,
      textEn: "I still need to track down that receipt.",
      continuesPrevious: false,
    },
  ],
};
const sentences = {
  paragraphs: [
    {
      id: 0,
      sentences: [
        {
          textEn: "I still need to track down that receipt.",
          textZh: "我还得找到那张发票。",
        },
      ],
    },
  ],
};
describe("whole-paragraph bilingual formation", () => {
  it("opts in to contextual phrases without extra calls or changes to the approved translation", async () => {
    const source = wording.paragraphs[0]!.textEn;
    const expression = { textEn: "track down", textZh: "找找" };
    const supplier = vi.fn(async (task: string, input: Record<string, unknown>) => {
      if (task.includes("WORDING")) {
        expect(input.translation).toBe(true);
        return { paragraphs: [{ ...wording.paragraphs[0], sourceText: source }] };
      }
      if (task.includes("FIDELITY")) return { faithful: true };
      expect(input.includeExpressions).toBe(true);
      expect(input.paragraphs).toEqual([{ id: 0, textEn: source, verifiedTextZh: cmd.text }]);
      return {
        paragraphs: [{ id: 0, sentences: [{
          ...sentences.paragraphs[0]!.sentences[0],
          expressions: [expression, { textEn: "turn down", textZh: "拒绝" }],
        }] }],
      };
    });
    const result = await generateBilingualPassages(
      { ...cmd, text: source, includeExpressions: true }, safety, supplier,
    );
    expect(supplier).toHaveBeenCalledTimes(3);
    expect(result.paragraphs[0]?.sentences).toEqual([{
      textZh: cmd.text, textEn: source, expressions: [expression],
    }]);
  });

  it("drops a different dictionary sense without dropping the verified translation", async () => {
    const text = "Would you turn down the volume?";
    const textZh = "可以把音量调低吗？";
    const result = await generateBilingualPassages(
      { ...cmd, text, includeExpressions: true }, safety, async (task) => {
        if (task.includes("WORDING")) return { paragraphs: [
          { sourceText: text, textZh, textEn: text, continuesPrevious: false },
        ] };
        if (task.includes("FIDELITY")) return { faithful: true };
        return { paragraphs: [{ id: 0, sentences: [{
          textEn: text, textZh: "你能拒绝吗？",
          expressions: [{ textEn: "turn down", textZh: "拒绝" }],
        }] }] };
      },
    );
    expect(result.paragraphs[0]?.sentences).toEqual([{ textEn: text, textZh, expressions: [] }]);
  });

  it("matches a phrase to its own unit within a multi-sentence translation", async () => {
    const text = "He turned down the offer. She turned down the radio.";
    const textZh = "他拒绝了邀请。她调低了收音机音量。";
    const expressions = [{ textEn: "turned down", textZh: "拒绝" }];
    const result = await generateBilingualPassages(
      { ...cmd, text, includeExpressions: true }, safety, async (task) => {
        if (task.includes("WORDING")) return { paragraphs: [
          { sourceText: text, textZh, textEn: text, continuesPrevious: false },
        ] };
        if (task.includes("FIDELITY")) return { faithful: true };
        return { paragraphs: [{ id: 0, sentences: [
          { textEn: "He turned down the offer.", textZh: "他拒绝了邀请。", expressions },
          { textEn: "She turned down the radio.", textZh: "她调低了收音机音量。", expressions },
        ] }] };
      },
    );
    expect(result.paragraphs[0]?.sentences).toMatchObject([{ expressions }, { expressions: [] }]);
  });

  it("repairs a copied English translation column before verifying or delivering it", async () => {
    const entry = { ...wording.paragraphs[0]!, sourceText: "alone", textEn: "alone" };
    let drafts = 0;
    const result = await generateBilingualPassages(
      { ...cmd, text: "alone", includeExpressions: true },
      safety,
      async (task) => {
        if (task.includes("WORDING")) return {
          paragraphs: [{ ...entry, textZh: ++drafts === 1 ? entry.textEn : "独自" }],
        };
        if (task.includes("FIDELITY")) return { faithful: true };
        return { paragraphs: [{ id: 0, sentences: [{ textEn: "alone", textZh: "单独" }] }] };
      },
    );
    expect(drafts).toBe(2);
    expect(result.paragraphs).toEqual([{
      textEn: "alone", textZh: "独自",
      sentences: [{ textEn: "alone", textZh: "独自", expressions: [] }],
    }]);
  });

  it("drafts a paragraph, validates its fidelity, then splits only the accepted English", async () => {
    const tasks: string[] = [];
    const result = await generateBilingualPassages(
      cmd,
      safety,
      async (task, input) => {
        tasks.push(task);
        if (task.includes("WORDING")) return wording;
        if (task.includes("FIDELITY")) return { faithful: true };
        expect(input).toEqual({
          paragraphs: [{ id: 0, textEn: wording.paragraphs[0]!.textEn }],
          correction: "",
        });
        return sentences;
      },
    );
    expect(tasks).toEqual([
      "BILINGUAL_PASSAGE_WORDING_V1",
      "BILINGUAL_PASSAGE_FIDELITY_V1",
      "BILINGUAL_ENGLISH_UNITS_V1",
    ]);
    expect(result.paragraphs[0]?.sentences).toEqual(
      sentences.paragraphs[0]?.sentences,
    );
  });
  it("fails rather than returning omissions or fabrications", async () => {
    for (const issue of ["missing", "fidelity"]) {
      await expect(
        generateBilingualPassages(cmd, safety, async (task) => {
          if (task.includes("WORDING"))
            return issue === "missing"
              ? {
                  paragraphs: [
                    { ...wording.paragraphs[0], sourceText: "少。" },
                  ],
                }
              : wording;
          if (task.includes("FIDELITY"))
            return { faithful: issue !== "fidelity" };
          return {
            paragraphs: [
              {
                id: 0,
                sentences: [
                  { textEn: "I'll find it.", textZh: "我会找到的。" },
                ],
              },
            ],
          };
        }),
      ).rejects.toThrow();
    }
  });
  it("keeps the verified bilingual paragraph when both split attempts rewrite it", async () => {
    const result = await generateBilingualPassages(
      cmd,
      safety,
      async (task) => {
        if (task.includes("WORDING")) return wording;
        if (task.includes("FIDELITY")) return { faithful: true };
        return {
          paragraphs: [
            {
              id: 0,
              sentences: [{ textEn: "I'll find it.", textZh: "我会找到的。" }],
            },
          ],
        };
      },
    );
    expect(result.paragraphs[0]?.sentences).toEqual([
      {
        textEn: wording.paragraphs[0]!.textEn,
        textZh: cmd.text,
      },
    ]);
  });
  it("checks all source batches before delivering any of them, even when a late batch is blocked", async () => {
    const long = {
      ...cmd,
      text: "周一讨论了报销。".repeat(450) + "另外一件事。",
    };
    const ai = vi.fn();
    const chunks = textBatches(long.text);
    expect(chunks.length).toBeGreaterThan(1);
    expect(chunks.join("")).toBe(long.text);
    let n = 0;
    await expect(
      generateBilingualPassages(
        long,
        {
          execute: async () =>
            ++n === chunks.length
              ? { status: "BLOCKED", safetyCaseId: "synthetic" }
              : { status: "PASSED" },
        },
        ai,
      ),
    ).rejects.toThrow();
    expect(ai).not.toHaveBeenCalled();
  });
});

it("keeps explicitly labeled dialogue turns on the Chinese side and speaks only their words", async () => {
  const source = "用户：我想刷信用卡。";
  const en = "Can I pay by credit card?";
  let attempts = 0;
  const result = await generateBilingualPassages(
    { ...cmd, text: source, contentShape: "DIALOGUE" },
    safety,
    async (task, input) => {
      if (task.includes("WORDING")) {
        attempts++;
        return {
          paragraphs: [
            {
              sourceText: source,
              textZh: source,
              textEn:
                attempts === 1
                  ? "User: Please help me pay with a credit card."
                  : en,
              continuesPrevious: false,
            },
          ],
        };
      }
      if (task.includes("FIDELITY")) {
        expect(input.paragraphs).toMatchObject([
          { textZh: source, textEn: attempts === 1 ? "Please help me pay with a credit card." : en },
        ]);
        return { faithful: attempts > 1 };
      }
      return {
        paragraphs: [
          { id: 0, sentences: [{ textEn: en, textZh: "可以刷信用卡吗？" }] },
        ],
      };
    },
  );
  expect(attempts).toBe(2);
  expect(result.paragraphs[0]?.textZh).toBe(source);
  expect(result.paragraphs[0]?.sentences[0]?.textEn).toBe(en);
});

it("asks for correction when a short dialogue question is changed into an answer", async () => {
  const source = "对方：哎，最近还好吗？";
  let attempts = 0;
  const textEn = "Oh, have you been doing okay lately?";
  const result = await generateBilingualPassages(
    { ...cmd, text: source, contentShape: "DIALOGUE" },
    safety,
    async (task, input) => {
      if (task.includes("WORDING")) {
        attempts++;
        if (attempts === 2)
          expect(input.correction).toContain("不得代替原说话人作答");
        return {
          paragraphs: [
            {
              sourceText: source,
              textZh: source,
              textEn:
                attempts === 1
                  ? "Ah, I've been okay lately."
                  : `Other: ${textEn}`,
              continuesPrevious: false,
            },
          ],
        };
      }
      if (task.includes("FIDELITY")) return { faithful: true };
      return {
        paragraphs: [
          { id: 0, sentences: [{ textEn, textZh: "哎，最近还好吗？" }] },
        ],
      };
    },
  );
  expect(attempts).toBe(2);
  expect(result.paragraphs[0]?.textEn).toBe(textEn);
});

describe("confirmed AI-scene dialogue", () => {
  const source = "用户：打算重新测量这条河。能在雨季结束后开始吗？\n对方：我先查一下时间安排。";
  const scene = {
    ...cmd,
    text: source,
    sourceType: "AI_SCENE" as const,
    contentShape: "DIALOGUE" as const,
  };
  const question = "Could I start after the rainy season ends?";
  const translations = {
    turn_0_sentence_0: "I plan to survey this river again.",
    turn_0_sentence_1: question,
    turn_1_sentence_0: "Let me check the schedule first.",
  };
  const mismatch = { key: "turn_0_sentence_1", problem: "把说话人换成听者，也把雨季结束后改成了之前。" };

  it.each([
    {
      issue: "an omitted sentence",
      wrong: { turn_0_sentence_0: translations.turn_0_sentence_0 },
      hint: "每个原句",
      reviews: 1,
    },
    {
      issue: "a narrative wrapper",
      wrong: { ...translations, turn_0_sentence_0: "The user said: I plan to survey this river again." },
      hint: "旁白",
      reviews: 1,
    },
    {
      issue: "a changed actor and timeline",
      wrong: { ...translations, turn_0_sentence_1: "Could you start before the rainy season ends?" },
      hint: "行为主体",
      reviews: 2,
    },
  ])("corrects $issue while keeping source keys and speaker order", async ({ wrong, hint, reviews }) => {
    let attempts = 0;
    const reviewed: unknown[] = [];
    const result = await generateBilingualPassages(scene, safety, async (task, input, id) => {
      expect(id).toMatch(/^bp-scene-sentences-v3-/u);
      expect(input.fixedSentences).toBe(true);
      expect(input.sentences).toMatchObject([
        { key: "turn_0_sentence_0", speaker: "USER", textZh: "打算重新测量这条河。" },
        { key: "turn_0_sentence_1", speaker: "USER", textZh: "能在雨季结束后开始吗？" },
        { key: "turn_1_sentence_0", speaker: "OTHER", textZh: "我先查一下时间安排。" },
      ]);
      if (task.includes("WORDING")) {
        expect(JSON.stringify(input.sentences)).not.toMatch(/用户：|对方：/u);
        if (++attempts === 1) return { translations: wrong };
        expect(input.correction).toContain(hint);
        expect(input.sentenceIssues).toEqual(reviews === 2 ? [mismatch] : []);
        return { translations };
      }
      expect(task).toContain("FIDELITY");
      reviewed.push(input.sentences);
      expect(input.sentences).toMatchObject([
        { textEn: attempts === 1 ? wrong.turn_0_sentence_0 : translations.turn_0_sentence_0 },
        { textEn: attempts === 1 ? "Could you start before the rainy season ends?" : question },
        { textEn: translations.turn_1_sentence_0 },
      ]);
      return attempts > 1
        ? { faithful: true, issues: [] }
        : { faithful: false, issues: [{ key: "unrecognized", problem: "无效编号" }, mismatch] };
    });
    expect(attempts).toBe(2);
    expect(reviewed).toHaveLength(reviews);
    expect(result.paragraphs.map(({ textZh }) => textZh)).toEqual(source.split("\n"));
    expect(result.paragraphs[0]?.sentences).toEqual([
      { textEn: translations.turn_0_sentence_0, textZh: "用户：打算重新测量这条河。" },
      { textEn: question, textZh: "能在雨季结束后开始吗？" },
    ]);
  });
});

it("translates confirmed AI-scene articles without asking the model to reconstruct the Chinese", async () => {
  const text = "我第一次见到邻居。\n我邀请她周六去二手书市。";
  const result = await generateBilingualPassages({
    ...cmd, text, sourceType: "AI_SCENE", contentShape: "ARTICLE",
  }, safety, async (task, input) => {
    expect(input.fixedSentences).toBe(true);
    expect(input.sentences).toMatchObject([
      { key: "turn_0_sentence_0", speaker: null },
      { key: "turn_1_sentence_0", speaker: null },
    ]);
    if (task.includes("FIDELITY")) return { faithful: true, issues: [] };
    return { translations: {
      turn_0_sentence_0: "I met my neighbor for the first time.",
      turn_1_sentence_0: "I invited her to go to the secondhand book market on Saturday.",
    }};
  });
  expect(result.paragraphs.map((paragraph) => paragraph.textZh)).toEqual(text.split("\n"));
  expect(result.paragraphs[1]?.sentences[0]?.textEn).toContain("on Saturday");
});
