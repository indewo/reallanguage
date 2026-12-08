import { describe, expect, it, vi } from "vitest";
import {
  GeneratePatternPractice,
  type PatternPracticeGenerationProvider,
} from "./generate-pattern-practice.js";

describe("GeneratePatternPractice", () => {
  it("accepts one to five natural bilingual scenes for the exact pattern", async () => {
    const app = new GeneratePatternPractice({ generate: async () => ready });
    await expect(app.execute(command)).resolves.toEqual(ready);
  });

  it("preserves the explicit not naturally verifiable result", async () => {
    const app = new GeneratePatternPractice({
      generate: async () => ({ status: "NOT_NATURALLY_VERIFIABLE" }),
    });
    await expect(app.execute(command)).resolves.toEqual({
      status: "NOT_NATURALLY_VERIFIABLE",
    });
  });

  it("rejects duplicate examples and a changed pattern identity", async () => {
    const app = new GeneratePatternPractice({
      generate: async () => ({ ...ready, patternId: "other" }),
    });
    await expect(app.execute(command)).rejects.toThrow(
      "Invalid pattern practice output",
    );
  });

  it("rejects a prompt that supplies the complete response", async () => {
    const example = ready.examples[0]!;
    const app = new GeneratePatternPractice({
      generate: async () => ({
        ...ready,
        examples: [
          { ...example, aiPromptEn: `Please say: ${example.targetResponseEn}` },
        ],
      }),
    });
    await expect(app.execute(command)).rejects.toThrow(
      "Invalid pattern practice output",
    );
  });

  it("keeps usable examples and drops prompts that repeat a response", async () => {
    const example = ready.examples[0]!;
    const app = new GeneratePatternPractice({
      generate: async () => ({
        ...ready,
        examples: ready.examples.concat({
          ...example,
          exampleId: "e2",
          aiPromptEn: "Tell me how you traveled to school.",
          targetResponseEn: "I used to walk to school!",
        }),
      }),
    });
    await expect(app.execute(command)).resolves.toEqual(ready);
  });

  it("uses a stable corrective attempt under the original billing operation", async () => {
    const generate = vi.fn(
      async (
        input: Parameters<PatternPracticeGenerationProvider["generate"]>[0],
      ) => (input.billingOperationId ? ready : { ...ready, examples: [] }),
    );
    const app = new GeneratePatternPractice({ generate });
    await expect(app.execute(command)).resolves.toEqual(ready);
    await expect(app.execute(command)).resolves.toEqual(ready);
    expect(generate).toHaveBeenCalledTimes(4);
    const repair = generate.mock.calls[1]![0];
    expect(repair).toMatchObject({
      billingOperationId: command.commandId,
      patternId: command.patternId,
    });
    expect(repair.commandId).not.toBe(command.commandId);
    expect(repair).toEqual(generate.mock.calls[3]![0]);
  });
});

const ready = {
  status: "READY" as const,
  patternId: "p1",
  examples: [
    {
      exampleId: "e1",
      sceneZh: "谈过去的上学方式",
      aiPromptEn: "How did you get to school?",
      targetResponseEn: "I used to walk to school.",
      targetResponseZh: "我过去常常走路上学。",
    },
  ],
};
const command = {
  accountId: "a1",
  chapterId: "c1",
  sourceSentenceId: "s1",
  sourceTextEn: "I used to write by hand.",
  sourceTextZh: "我过去常常手写。",
  patternId: "p1",
  structure: "used to + verb",
  explanationZh: "表示过去的习惯。",
  commandId: "cmd",
};
