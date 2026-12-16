import { describe, expect, it } from "vitest";
import { EvaluateFullSentenceSpeaking } from "./evaluate-full-sentence-speaking.js";

const candidate = {
  decision: "PASS",
  completenessScore: 90,
  coreMeaningRecognizable: true,
  pronunciationIntelligible: true,
  feedbackZh: "内容完整且发音清楚。",
  pronunciationConfidence: 0.9,
};
const failure = {
  ...candidate,
  decision: "FAIL",
  coreMeaningRecognizable: false,
  feedbackZh: "原句说的是平静。",
};

describe("EvaluateFullSentenceSpeaking", () => {
  it.each(["PASS", "FAIL"])(
    "does not accept a low-confidence %s",
    async (decision) => {
      const application = new EvaluateFullSentenceSpeaking({
        generate: async () => ({
          ...candidate,
          decision,
          pronunciationConfidence: 0.4,
        }),
      });
      await expect(application.execute(command)).resolves.toMatchObject({
        decision: "INCONCLUSIVE",
      });
    },
  );
  it("returns bounded content and raw-audio pronunciation evidence", async () => {
    const application = new EvaluateFullSentenceSpeaking({
      generate: async () => candidate,
    });
    await expect(application.execute(command)).resolves.toEqual(candidate);
  });

  it("quotes the confirmed wording and keeps the learner's own meaning", async () => {
    const application = new EvaluateFullSentenceSpeaking({
      generate: async () => ({
        ...failure,
        transcriptMeaningZh: " 我今天很紧张。 ",
        transcriptErrorText: " very nervous ",
      }),
    });
    await expect(
      application.execute({
        ...command,
        confirmedTranscript: "I felt very nervous today.",
      }),
    ).resolves.toEqual({
      ...failure,
      transcriptMeaningZh: "我今天很紧张。",
      transcriptErrorText: "very nervous",
    });
  });

  it.each([
    ["Please bring four apples.", "你说的是四个，试试改成五个。", "four"],
    ["Please bring four apples.", "这里需要五个。", undefined],
    ["Please bring four apples.", "发音可以再清晰些。", undefined],
    ["Please bring four oranges.", "你说的是四个，试试改成五个。", undefined],
    ["Please bring apples.", "你说的是四个，试试改成五个。", undefined],
  ] as const)(
    "uses only an explicit numeric correction when the quote was omitted",
    async (spoken, feedbackZh, expected) => {
      const application = new EvaluateFullSentenceSpeaking({
        generate: async () => ({ ...failure, feedbackZh }),
      });
      const result = await application.execute({
        ...command,
        targetTextEn: "Please bring five apples.",
        confirmedTranscript: spoken,
      });
      expect(result.transcriptErrorText).toBe(expected);
    },
  );

  it("withholds the reference time when it leaked into the learner's translation", async () => {
    const application = new EvaluateFullSentenceSpeaking({
      generate: async () => ({
        ...failure,
        feedbackZh: "请将时间从七点更正为六点。",
        transcriptMeaningZh: "你能六点来接我吗？",
        transcriptErrorText: "at seven",
      }),
    });
    const result = await application.execute({
      ...command,
      targetTextEn: "Could you pick me up at six?",
      confirmedTranscript: "Could you pick me up at seven?",
    });
    expect(result.decision).toBe("FAIL");
    expect(result.feedbackZh).toBe("请将时间从七点更正为六点。");
    expect(result.transcriptErrorText).toBe("seven");
    expect(result).not.toHaveProperty("transcriptMeaningZh");
  });

  it.each([
    ["at six", "at seven", "at seven", "seven"],
    ["the red light", "the blue light", "the blue light", "blue"],
    ["up at six", "up", "up", undefined],
    ["the red light", "the green light", "light", undefined],
    ["a red bike", "a red bike", "red", undefined],
  ] as const)(
    "trims only unchanged context in %s",
    async (target, spoken, quote, expected) => {
      const application = new EvaluateFullSentenceSpeaking({
        generate: async () => ({ ...failure, transcriptErrorText: quote }),
      });
      const result = await application.execute({
        ...command,
        targetTextEn: `Try ${target}.`,
        confirmedTranscript: `Try ${spoken}.`,
      });
      expect(result.transcriptErrorText).toBe(expected);
    },
  );

  it.each([
    ["I felt nervous today.", "calm"],
    ["I felt nervous today.", "nerv"],
    ["I felt nervous today.", "Nervous"],
    ["I felt nervous today.", "."],
    ["I'm nervous today.", "I"],
    ["I felt nervous, very nervous.", "nervous"],
    ["I felt nervous today.", ""],
    ["I felt nervous today.", "a".repeat(121)],
  ])("discards a bad or ambiguous quote in %s (%s)", async (text, quote) => {
    const application = new EvaluateFullSentenceSpeaking({
      generate: async () => ({
        ...failure,
        transcriptMeaningZh: "我今天很紧张。",
        transcriptErrorText: quote,
      }),
    });
    await expect(
      application.execute({ ...command, confirmedTranscript: text }),
    ).resolves.toEqual({ ...failure, transcriptMeaningZh: "我今天很紧张。" });
  });

  it.each([
    candidate,
    { ...candidate, decision: "INCONCLUSIVE" },
    { ...failure, pronunciationConfidence: 0.4 },
  ])("omits corrections for passing or uncertain evidence", async (output) => {
    const application = new EvaluateFullSentenceSpeaking({
      generate: async () => ({
        ...output,
        transcriptMeaningZh: "我今天很平静。",
        transcriptErrorText: "calm",
      }),
    });
    const result = await application.execute(command);
    expect(result).not.toHaveProperty("transcriptMeaningZh");
    expect(result).not.toHaveProperty("transcriptErrorText");
  });

  it.each([undefined, false, "untranslated", "", "错".repeat(2001)])(
    "keeps the assessment on absent or malformed optional translation",
    async (meaning) => {
      const application = new EvaluateFullSentenceSpeaking({
        generate: async () => ({ ...failure, transcriptMeaningZh: meaning }),
      });
      await expect(application.execute(command)).resolves.toEqual(failure);
    },
  );

  it("rejects blank confirmed content before provider evaluation", async () => {
    const application = new EvaluateFullSentenceSpeaking({
      generate: async () => candidate,
    });
    await expect(
      application.execute({ ...command, confirmedTranscript: " " }),
    ).rejects.toThrow("Invalid full sentence speaking input");
  });
});

const command = {
  accountId: "a1",
  chapterId: "c1",
  sentenceId: "s1",
  targetTextEn: "I felt calm today.",
  confirmedTranscript: "I felt calm today.",
  targetHidden: true as const,
  answerAudioPlayed: false,
  userTranscriptConfirmed: true as const,
  audioMimeType: "audio/mp4" as const,
  audioBase64: "YWJj",
  commandId: "cmd",
};
