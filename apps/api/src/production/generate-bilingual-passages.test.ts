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
    async (task) => {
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
      if (task.includes("FIDELITY")) return { faithful: true };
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
  const source =
    "用户：样品已经寄出。质检报告还差一份，周四下午能补交吗？\n对方：我先查一下时间安排。";
  const scene = {
    ...cmd,
    text: source,
    sourceType: "AI_SCENE" as const,
    contentShape: "DIALOGUE" as const,
  };
  const translations = (
    question: string,
    first = "The sample has been shipped.",
  ) => ({
    turns: [
      {
        id: 0,
        sentences: [
          { id: 0, textEn: first },
          { id: 1, textEn: question },
        ],
      },
      {
        id: 1,
        sentences: [{ id: 0, textEn: "Let me check the schedule first." }],
      },
    ],
  });
  const correctQuestion =
    "We're still missing one inspection report. Could I submit it Thursday afternoon?";

  it("uses fixed keys when a model reply merges or omits dialogue turns", async () => {
    let attempts = 0;
    const result = await generateBilingualPassages(scene, safety, async (task, input) => {
      if (task.includes("FIDELITY")) return { faithful: true };
      if (++attempts === 1) return { turns: [] };
      expect(input.sentenceKeys).toEqual(["turn_0_sentence_0", "turn_0_sentence_1", "turn_1_sentence_0"]);
      return { translations: {
        turn_0_sentence_0: "The sample has been shipped.",
        turn_0_sentence_1: correctQuestion,
        turn_1_sentence_0: "Let me check the schedule first.",
      }};
    });
    expect(result.paragraphs.map((p) => p.textZh)).toEqual(source.split("\n"));
    expect(result.paragraphs[0]?.textEn).toContain(correctQuestion);
  });

  it.each([
    [
      "reports speech",
      translations(
        correctQuestion,
        "The user said: The sample has been shipped.",
      ),
      "旁白",
    ],
    [
      "reverses a request's actor",
      translations(
        "We're still missing one inspection report. Could you submit it Thursday afternoon?",
      ),
      "行为主体",
    ],
  ])(
    "corrects output that %s, then delivers exact Chinese, separated turns and direct English",
    async (_issue, wrong, hint) => {
      let attempts = 0;
      const result = await generateBilingualPassages(
        scene,
        safety,
        async (task, input, id) => {
          expect(id).toMatch(/^bp-scene-dialogue-v1-/u);
          if (task.includes("WORDING")) {
            attempts++;
            expect(input.sceneDialogue).toBe(true);
            expect(JSON.stringify(input.turns)).not.toMatch(/用户：|对方：/u);
            expect(input.turns).toMatchObject([
              {
                speaker: "USER",
                sentences: [
                  { textZh: "样品已经寄出。" },
                  { textZh: "质检报告还差一份，周四下午能补交吗？" },
                ],
              },
              { speaker: "OTHER" },
            ]);
            if (attempts === 1) return wrong;
            expect(input.correction).toContain(hint);
            return translations(correctQuestion);
          }
          expect(task).toContain("FIDELITY");
          return { faithful: true };
        },
      );
      expect(attempts).toBe(2);
      expect(result.paragraphs.map((p) => p.textZh)).toEqual(
        source.split("\n"),
      );
      expect(result.paragraphs[0]?.sentences).toEqual([
        {
          textEn: "The sample has been shipped.",
          textZh: "用户：样品已经寄出。",
        },
        {
          textEn: correctQuestion,
          textZh: "质检报告还差一份，周四下午能补交吗？",
        },
      ]);
    },
  );
});

it("translates confirmed AI-scene articles without asking the model to reconstruct the Chinese", async () => {
  const text = "我第一次见到邻居。\n我邀请她周六去二手书市。";
  const result = await generateBilingualPassages({
    ...cmd, text, sourceType: "AI_SCENE", contentShape: "ARTICLE",
  }, safety, async (task, input) => {
    expect(input.sceneArticle).toBe(true);
    if (task.includes("FIDELITY")) return { faithful: true };
    expect(input.sentenceKeys).toEqual(["turn_0_sentence_0", "turn_1_sentence_0"]);
    return { translations: {
      turn_0_sentence_0: "I met my neighbor for the first time.",
      turn_1_sentence_0: "I invited her to go to the secondhand book market on Saturday.",
    }};
  });
  expect(result.paragraphs.map((paragraph) => paragraph.textZh)).toEqual(text.split("\n"));
  expect(result.paragraphs[1]?.sentences[0]?.textEn).toContain("on Saturday");
});
