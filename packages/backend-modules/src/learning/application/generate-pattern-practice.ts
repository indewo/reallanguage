import { createHash } from "node:crypto";

export type PatternPracticeGenerationCommand = Readonly<{
  accountId: string;
  chapterId: string;
  sourceSentenceId: string;
  sourceTextEn: string;
  sourceTextZh: string;
  patternId: string;
  structure: string;
  explanationZh: string;
  commandId: string;
}>;

export interface PatternPracticeGenerationProvider {
  generate(command: PatternPracticeProviderCommand): Promise<unknown>;
}

type PatternPracticeProviderCommand = PatternPracticeGenerationCommand & {
  billingOperationId?: string;
};

export class GeneratePatternPractice {
  public constructor(
    private readonly provider: PatternPracticeGenerationProvider,
  ) {}

  public async execute(command: PatternPracticeGenerationCommand) {
    if (
      !command.sourceTextEn.trim() ||
      !command.sourceTextZh.trim() ||
      !command.structure.trim() ||
      !command.explanationZh.trim()
    )
      throw new Error("Invalid pattern practice input");
    const first = await this.provider.generate(command);
    const practice = readPractice(first, command.patternId);
    if (practice !== null) return practice;
    // A retry of the original request may replay a stored, invalid provider response.
    // Use one stable corrective attempt within the same billing operation.
    const retry = await this.provider.generate({
      ...command,
      commandId: `pattern-practice-repair-${createHash("sha256").update(command.commandId).digest("hex")}`,
      billingOperationId: command.commandId,
    });
    const repaired = readPractice(retry, command.patternId);
    if (repaired === null) throw new Error("Invalid pattern practice output");
    return repaired;
  }
}

function readPractice(output: unknown, patternId: string) {
  if (
    !record(output) ||
    (output.status !== "READY" && output.status !== "NOT_NATURALLY_VERIFIABLE")
  )
    return null;
  if (output.status === "NOT_NATURALLY_VERIFIABLE")
    return { status: output.status };
  if (
    output.patternId !== patternId ||
    !Array.isArray(output.examples) ||
    output.examples.length > 5
  )
    return null;
  const ids = new Set<string>();
  const prompts = new Set<string>();
  const responses = new Set<string>();
  const examples: PracticeExample[] = [];
  for (const value of output.examples as unknown[]) {
    if (!isPracticeExample(value)) continue;
    const prompt = practicePromptKey(value.aiPromptEn);
    const response = practicePromptKey(value.targetResponseEn);
    if (
      ids.has(value.exampleId) ||
      !prompt ||
      !response ||
      prompts.has(prompt) ||
      responses.has(response) ||
      (response.split(" ").length >= 3 &&
        ` ${prompt} `.includes(` ${response} `))
    ) {
      continue;
    }
    ids.add(value.exampleId);
    prompts.add(prompt);
    responses.add(response);
    const {
      exampleId,
      sceneZh,
      aiPromptEn,
      targetResponseEn,
      targetResponseZh,
    } = value;
    examples.push({
      exampleId,
      sceneZh,
      aiPromptEn,
      targetResponseEn,
      targetResponseZh,
    });
  }
  return examples.length
    ? { status: "READY" as const, patternId, examples }
    : null;
}

const exampleFields = [
  "exampleId",
  "sceneZh",
  "aiPromptEn",
  "targetResponseEn",
  "targetResponseZh",
] as const;
type PracticeExample = Record<(typeof exampleFields)[number], string>;
const isPracticeExample = (value: unknown): value is PracticeExample =>
  record(value) &&
  exampleFields.every((field) => {
    const text = value[field];
    return typeof text === "string" && text.trim().length > 0;
  }) &&
  String(value.exampleId).length <= 128;

const record = (value: unknown): value is Record<string, unknown> =>
  typeof value === "object" && value !== null;

const practicePromptKey = (value: string) =>
  value
    .normalize("NFKC")
    .toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, " ")
    .trim();
