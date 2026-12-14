import { createHash } from "node:crypto";
import { UnprocessableEntityException } from "@nestjs/common";
import type { CheckContentSafety } from "@reallanguage/backend-modules/safety";
import type { BilingualPassagesRequest } from "@reallanguage/contracts";
import { suggestedExpressions } from "../translation-insight.js";

type Command = BilingualPassagesRequest & { accountId: string };
type Draft = { textZh: string; textEn: string };
type Passage = Draft & { sentences: Draft[] };
type BatchDraft = Draft & { sourceText: string; continuesPrevious: boolean };
type MeteredCall = (
  task: string,
  input: Record<string, unknown>,
  identity: string,
) => Promise<unknown>;

const WORDING = "BILINGUAL_PASSAGE_WORDING_V1";
const VERIFY = "BILINGUAL_PASSAGE_FIDELITY_V1";
const SPLIT = "BILINGUAL_ENGLISH_UNITS_V1";
const questionCorrection =
  "单独的对话问句必须保留为英文问句，不得代替原说话人作答。";
const compact = (s: string) => s.replace(/\s+/gu, "");
const normalized = (s: string) => s.trim().replace(/\s+/gu, " ");
const isHan = (s: string) => /\p{Script=Han}/u.test(s);
const words = (s: string) =>
  s
    .toLowerCase()
    .replace(/[’‘]/gu, "'")
    .match(/[a-z]+(?:'[a-z]+)?/gu) ?? [];
const nonempty = (v: unknown): v is string =>
  typeof v === "string" && v.trim().length > 0;
const object = (v: unknown): Record<string, unknown> =>
  typeof v === "object" && v !== null ? (v as Record<string, unknown>) : {};

// A supplier request budget, not a product sentence/paragraph limit. Keep reading context across batches.
export function textBatches(text: string, budget = 1800): string[] {
  const result: string[] = [];
  let start = 0;
  while (text.length - start > budget) {
    const sample = text.slice(start, start + budget);
    let end = -1;
    for (const boundary of [
      /\n+/gu,
      /[。！？.!?；;][”’"'）)]*\s*/gu,
      /[，,、:]\s*|\s+/gu,
    ]) {
      for (const match of sample.matchAll(boundary)) {
        const e = match.index + match[0].length;
        if (e >= budget * 0.5) end = e;
      }
      if (end > 0) break;
    }
    if (end < 1)
      end = /[\uD800-\uDBFF]$/u.test(sample)
        ? sample.length - 1
        : sample.length;
    result.push(text.slice(start, start + end));
    start += end;
  }
  if (start < text.length) result.push(text.slice(start));
  return result;
}

// Turn headings from scene generation/transcripts are layout metadata, not words to study or pronounce.
const role =
  "(?:用户|对方|说话人\\s*[A-Za-z0-9一二三四五六七八九十]*|顾客|店员|服务员|收银员|User|Other person|Other party|Speaker(?:\\s+[A-Za-z0-9]+)?|Customer|Cashier|Barista|Server|Clerk|Partner|Interlocutor|Assistant)";
const sourceHeadings = () =>
  new RegExp(`(?:^|\\n|(?<=[。！？!?]))\\s*${role}\\s*[：:]`, "giu");
const leadingRole = new RegExp(`^\\s*${role}\\s*[：:]\\s*`, "iu");
const englishRole =
  /(?:^|\s)(?:user|other person|other party|speaker(?:\s+[A-Za-z0-9]+)?|customer|cashier|barista|server|clerk|partner|interlocutor|assistant)\s*[:：]/iu;
const leadingEnglishRole = new RegExp(
  `^(?:Other\\s*[:：]|${englishRole.source})\\s*`,
  "iu",
);
const reportedSpeech =
  /^\s*(?:the\s+)?(?:user|other party|other person|speaker(?:\s+\w+)?|customer|assistant|clerk|cashier|barista|interlocutor)\s+(?:said|says|asked|asks|replied|replies|responded|responds)\b[\s,:：]*/iu;

function readDraft(raw: unknown, source: string, translation: boolean): BatchDraft[] {
  const paragraphs = object(raw).paragraphs;
  if (!Array.isArray(paragraphs) || !paragraphs.length)
    throw new Error("缺少段落");
  const rows = paragraphs.map((item, index): BatchDraft => {
    const { sourceText, textZh, textEn, continuesPrevious } = object(item);
    if (
      !nonempty(sourceText) ||
      !nonempty(textEn) ||
      !nonempty(textZh) ||
      typeof continuesPrevious !== "boolean"
    )
      throw new Error("段落字段不完整");
    if (!isHan(textZh) && translation) throw new Error("需要在 textZh 中提供简体中文译文。");
    if (!isHan(textZh) && isHan(sourceText)) throw new Error("缺少中文原文");
    if (isHan(textEn) || !/[a-z]/iu.test(textEn))
      throw new Error("缺少英文段落");
    if (Array.from(sourceText.matchAll(sourceHeadings())).length > 1)
      throw new Error("不同说话人要分段。每名说话人独占一个对应段落。");
    const spokenSource = sourceText.trim().replace(leadingRole, "");
    const english =
      isHan(spokenSource) && leadingRole.test(sourceText)
        ? textEn.trim().replace(leadingEnglishRole, "")
        : isHan(spokenSource)
          ? textEn.trim()
          : spokenSource;
    if (!nonempty(english)) throw new Error("缺少英文段落");
    // A direct, single-question dialogue turn must remain a question even
    // when the surrounding conversation suggests what its answer might be.
    if (
      leadingRole.test(sourceText) &&
      /^[^。！？.!?]+[？?][”’"'」』）)]*$/u.test(spokenSource) &&
      !/[?？]/u.test(english)
    )
      throw new Error(questionCorrection);
    if (englishRole.test(english))
      throw new Error(
        "英文段落只能含实际说出的话。角色标签留在中文侧，不得朗读。",
      );
    const englishSource =
      spokenSource.match(
        /[A-Za-z]+(?:['’][A-Za-z]+)?(?:[\s,;:!?."“”]+[A-Za-z]+(?:['’][A-Za-z]+)?){2,}/gu,
      ) ?? [];
    const allWords = " " + words(english).join(" ") + " ";
    for (const piece of englishSource)
      if (!allWords.includes(" " + words(piece).join(" ") + " "))
        throw new Error("原有英文被改写");
    const chinese =
      isHan(sourceText) && !/[a-z]{2,}\s+[a-z]{2,}/iu.test(sourceText)
        ? sourceText.trim()
        : textZh.trim();
    return {
      sourceText,
      textZh: chinese,
      textEn: english,
      continuesPrevious:
        index === 0 && continuesPrevious && !leadingRole.test(sourceText),
    };
  });
  if (compact(rows.map((r) => r.sourceText).join("")) !== compact(source))
    throw new Error("原文覆盖不完整");
  return rows;
}

function readUnits(
  raw: unknown,
  originals: { id: number; textEn: string; verifiedTextZh?: string }[],
  includeExpressions: boolean,
): Draft[][] {
  const output = object(raw).paragraphs;
  if (!Array.isArray(output) || output.length !== originals.length)
    throw new Error("英文段落对应错误");
  return output.map((item, i) => {
    const row = object(item);
    if (
      row.id !== originals[i]!.id ||
      !Array.isArray(row.sentences) ||
      !row.sentences.length
    )
      throw new Error("缺少可学习的英文短句");
    const verified = originals[i]!.verifiedTextZh;
    const single = row.sentences.length === 1;
    const sentences = row.sentences.map((v: unknown) => {
      const { textEn, textZh, expressions } = object(v);
      if (!nonempty(textEn) || !nonempty(textZh))
        throw new Error("短句内容不完整");
      if (includeExpressions && !isHan(textZh)) throw new Error("缺少中文译文");
      return {
        textEn: textEn.trim(),
        textZh: textZh.trim(),
        // The first preview is a quote from the checked translation. A
        // dictionary sense, or a gloss from another sentence, is misleading.
        ...(includeExpressions ? {
          expressions: suggestedExpressions(textEn, expressions).filter(
            (pair) => verified?.includes(pair.textZh) && (single || textZh.includes(pair.textZh)),
          ),
        } : {}),
      };
    });
    if (
      normalized(sentences.map((s) => s.textEn).join(" ")) !==
      normalized(originals[i]!.textEn)
    )
      throw new Error("英文未按原文完整切分");
    return sentences;
  });
}

type SceneTurn = {
  speaker: "USER" | "OTHER" | null;
  heading: string;
  source: string;
  sentences: { key: string; textZh: string }[];
};

/** Android supplies confirmed AI-scene dialogue as one headed turn per line. */
function readSceneTurns(source: string, dialogue: boolean): SceneTurn[] | null {
  const lines = source.split(/\r?\n/u).filter((line) => line.trim());
  const turns: SceneTurn[] = [];
  for (const line of lines) {
    const parsed = dialogue
      ? /^\s*(用户|对方)\s*[：:]\s*(\S[\s\S]*)$/u.exec(line)
      : null;
    if (dialogue && !parsed) return null;
    const spoken = (parsed?.[2] ?? line).trim();
    // Preserve the original clauses. Only complete sentence punctuation opens a
    // new unit; commas and corresponding arguments stay with their sentence.
    const sentences = spoken
      .split(/(?<=[。！？!?])(?=[^。！？!?」』”’"'）)])/u)
      .map((textZh) => textZh.trim())
      .filter(Boolean)
      .map((textZh, index) => ({
        key: `turn_${turns.length}_sentence_${index}`,
        textZh,
      }));
    turns.push({
      speaker: parsed ? parsed[1] === "用户" ? "USER" : "OTHER" : null,
      heading: line.trim().slice(0, line.trim().length - spoken.length),
      source: line.trim(),
      sentences,
    });
  }
  return turns.length > 0 ? turns : null;
}

function readTranslatedSceneTurns(
  raw: unknown,
  turns: readonly SceneTurn[],
): Passage[] {
  const translations = object(object(raw).translations);
  const sourceCount = turns.reduce((count, turn) => count + turn.sentences.length, 0);
  if (Object.keys(translations).length !== sourceCount)
    throw new Error("每个原句必须有一条对应译句");
  return turns.map((turn) => {
    const aligned = turn.sentences.map(({ key, textZh }, sentenceIndex) => {
      const translated = translations[key];
      if (
        !Object.hasOwn(translations, key) ||
        !nonempty(translated) ||
        isHan(translated) ||
        !/[a-z]/iu.test(translated)
      )
        throw new Error("英文译句缺失或不完整");
      const textEn = translated.trim();
      if (
        turn.speaker !== null &&
        (leadingEnglishRole.test(textEn) ||
          englishRole.test(textEn) ||
          reportedSpeech.test(textEn))
      )
        throw new Error("直接写角色说出口的话，不能加入用户说或对方问等旁白");
      if (!isHan(textZh) && normalized(textEn) !== normalized(textZh))
        throw new Error("原有英文必须逐字保留");
      if (
        turn.speaker !== null &&
        /[？?][”’"'」』）)]*$/u.test(textZh) &&
        !/\?[”’"'」』）)]*$/u.test(textEn)
      )
        throw new Error(questionCorrection);
      return {
        textEn,
        textZh: sentenceIndex === 0 ? turn.heading + textZh : textZh,
      };
    });
    return {
      textZh: turn.source,
      textEn: aligned.map((sentence) => sentence.textEn).join(" "),
      sentences: aligned,
    };
  });
}

async function translateConfirmedScene(
  turns: SceneTurn[],
  call: MeteredCall,
  identity: string,
  checkActive: () => void,
): Promise<{ paragraphs: Passage[] }> {
  // Keep the accepted Chinese sentences and speaker order under server control.
  const sourceSentences = turns.flatMap(({ speaker, sentences }) =>
    sentences.map((sentence) => ({ ...sentence, speaker })),
  );
  const knownKeys = new Set(sourceSentences.map(({ key }) => key));
  let correction = "";
  let sentenceIssues: { key: string; problem: string }[] = [];
  for (let attempt = 0; attempt < 2; attempt++) {
    const callId = `bp-scene-sentences-v3-${identity}-${attempt}`;
    checkActive();
    const raw = await call(
      WORDING,
      { fixedSentences: true, sentences: sourceSentences, correction, sentenceIssues },
      `${callId}-draft`,
    );
    let passages: Passage[];
    try {
      passages = readTranslatedSceneTurns(raw, turns);
    } catch (failure) {
      if (attempt === 1) throw failure;
      correction =
        failure instanceof Error ? failure.message : "保持原句和说话人";
      continue;
    }
    const translatedSentences = passages
      .flatMap(({ sentences }) => sentences)
      .map(({ textEn }, index) => ({ ...sourceSentences[index]!, textEn }));
    checkActive();
    const review = object(await call(
      VERIFY,
      { fixedSentences: true, sentences: translatedSentences },
      `${callId}-verify-${contentFingerprint(translatedSentences)}`,
    ));
    if (review.faithful === true && Array.isArray(review.issues) && review.issues.length === 0)
      return { paragraphs: passages };
    sentenceIssues = Array.isArray(review.issues)
      ? review.issues.flatMap((raw) => {
          const { key, problem } = object(raw);
          return typeof key === "string" && knownKeys.has(key) && nonempty(problem)
            ? [{ key, problem: problem.trim().slice(0, 280) }]
            : [];
        }).slice(0, sourceSentences.length)
      : [];
    correction =
      "核对每句的行为主体、说话人、语气和原意；问句必须仍是原说话人的问句";
  }
  throw new Error("场景翻译未通过原意核验");
}

export async function generateBilingualPassages(
  command: Command,
  safety: Pick<CheckContentSafety, "execute">,
  supplier: MeteredCall,
  checkActive: () => void = () => {},
): Promise<{ paragraphs: Passage[] }> {
  const call: MeteredCall = async (task, input, identity) => {
    try {
      return await supplier(task, input, identity);
    } catch (error) {
      const code = object(error).code;
      const message = error instanceof Error ? error.message : "";
      const status = /status (\d{3})/u.exec(message)?.[1];
      console.warn("Bilingual supplier failure", {
        task,
        code:
          typeof code === "string" && /^[A-Z_]+$/u.test(code)
            ? code
            : "PROVIDER_ERROR",
        status: status ?? null,
      });
      throw error;
    }
  };
  const includeExpressions = command.sourceType === "DIARY" &&
    command.contentShape === "ARTICLE" && command.includeExpressions === true;
  const identity = createHash("sha256")
    .update(
      JSON.stringify([
        command.commandId,
        command.text,
        command.sourceType,
        command.contentShape,
        ...(includeExpressions ? ["translation"] : []),
      ]),
    )
    .digest("hex")
    .slice(0, 26);
  const batches = textBatches(command.text).filter((v) => v.trim());
  const sourceType =
    command.sourceType === "SCREENSHOT"
      ? "DIARY"
      : command.sourceType === "AUDIO_IMPORT"
        ? "RECORDING"
        : command.sourceType;
  // Screen the entire input before the first wording call; a late blocked excerpt cannot yield a partial course.
  for (const [i, text] of batches.entries()) {
    checkActive();
    const check = await safety.execute({
      ...command,
      text,
      sourceType,
      commandId: `bp-${identity}-safe-${i}`,
    });
    if (check.status === "BLOCKED")
      throw new UnprocessableEntityException({
        error: {
          code: "CONTENT_BLOCKED",
          message: "这段内容无法用于生成学习材料。",
          safetyCaseId: check.safetyCaseId,
        },
      });
  }
  if (command.sourceType === "AI_SCENE") {
    const turns = readSceneTurns(command.text, command.contentShape === "DIALOGUE");
    if (turns)
      return translateConfirmedScene(turns, call, identity, checkActive);
  }
  const drafts: Draft[] = [];
  let priorSource = "";
  for (const [i, text] of batches.entries()) {
    const input = {
      text,
      sourceType: command.sourceType,
      contentShape: command.contentShape,
      previousContext: priorSource,
      ...(includeExpressions ? { translation: true } : {}),
    };
    let correction = "";
    for (let pass = 0; pass < 3; pass++) {
      const id = `bp-turn3-${identity}-${i}-${pass}`;
      checkActive();
      const generated = await call(
        WORDING,
        {
          ...input,
          correction,
          ...(pass === 2 ? { preserveDialogueQuestions: true } : {}),
        },
        id + "-draft",
      );
      let rows: BatchDraft[];
      try {
        rows = readDraft(generated, text, includeExpressions);
      } catch (error) {
        if (
          pass === 2 ||
          (pass === 1 &&
            !(error instanceof Error && error.message === questionCorrection))
        ) {
          console.warn("Bilingual wording invalid after correction");
          throw error;
        }
        correction =
          error instanceof Error ? error.message : "请检查原文完整性";
        continue;
      }
      checkActive();
      const paragraphs = rows.map(({ sourceText, textZh, textEn }) => ({
        sourceText,
        textZh,
        textEn,
      }));
      const verifiedInputFingerprint = contentFingerprint(paragraphs);
      const verification = await call(
        VERIFY,
        { source: text, paragraphs, ...(includeExpressions ? { translation: true } : {}) },
        `${id}-verify-${verifiedInputFingerprint}`,
      );
      if (object(verification).faithful !== true) {
        correction = "原文事实、语气或完整性需要复核";
        if (pass >= 1) {
          console.warn("Bilingual paragraph fidelity check failed");
          throw new Error(correction);
        }
        continue;
      }
      for (const row of rows) {
        const prior = drafts.at(-1);
        if (row.continuesPrevious && prior) {
          prior.textZh +=
            (/\p{Script=Han}|[。！？]/u.test(prior.textZh.slice(-1))
              ? ""
              : " ") + row.textZh;
          prior.textEn += " " + row.textEn;
        } else drafts.push({ textZh: row.textZh, textEn: row.textEn });
      }
      break;
    }
    priorSource = text.slice(-480);
  }
  const result = drafts.map((draft) => ({
    ...draft,
    sentences: [] as Draft[],
  }));
  // Split only the English already accepted above. Each processing piece retains its original paragraph.
  const groups: { paragraph: number; textEn: string }[][] = [];
  let group: { paragraph: number; textEn: string }[] = [];
  let size = 0;
  for (const [paragraph, row] of drafts.entries()) {
    // Never cut an existing English word. A very long unbroken token is one study unit.
    const pieces = row.textEn.match(/\S+\s*/gu) ?? [];
    let part = "";
    const flush = () => {
      if (!part.trim()) return;
      if (size + part.length > 2300 && group.length) {
        groups.push(group);
        group = [];
        size = 0;
      }
      group.push({ paragraph, textEn: part.trim() });
      size += part.length;
      part = "";
    };
    for (const word of pieces) {
      if (part.length > 1700 && /[.!?][”'"]?\s*$/u.test(part)) flush();
      part += word;
    }
    flush();
  }
  if (group.length) groups.push(group);
  const append = (batch: (typeof groups)[number], units: Draft[][]) => {
    units.forEach((sentences, index) =>
      result[batch[index]!.paragraph]!.sentences.push(...sentences),
    );
  };
  for (const [i, batch] of groups.entries()) {
    const input = batch.map(({ paragraph, textEn }, id) => {
      const draft = drafts[paragraph]!;
      // Only supply aligned context: a fragment of a very long paragraph
      // does not have independently verified Chinese boundaries.
      return includeExpressions && normalized(textEn) === normalized(draft.textEn)
        ? { id, textEn, verifiedTextZh: draft.textZh }
        : { id, textEn };
    });
    const wordingFingerprint = contentFingerprint(input);
    for (let pass = 0; pass < 2; pass++) {
      checkActive();
      const raw = await call(
        SPLIT,
        {
          paragraphs: input,
          ...(includeExpressions ? { includeExpressions } : {}),
          correction:
            pass === 1
              ? "Copy every English word and punctuation mark exactly in order."
              : "",
        },
        `bp-turn3-${identity}-units-${i}-${pass}-${wordingFingerprint}`,
      );
      try {
        append(batch, readUnits(raw, input, includeExpressions));
        break;
      } catch (error) {
        if (pass === 0) continue;
        // If a verified paragraph was never split into smaller request pieces,
        // its approved bilingual text is safer than the rewritten model units.
        if (
          batch.some(
            ({ paragraph, textEn }) =>
              textEn.length > 600 || textEn !== drafts[paragraph]!.textEn,
          )
        )
          throw error;
        console.warn(
          "Bilingual sentence split fell back to verified paragraphs",
        );
        append(
          batch,
          batch.map(({ paragraph }) => [drafts[paragraph]!]),
        );
      }
    }
  }
  for (const row of result)
    if (
      !row.sentences.length ||
      normalized(row.sentences.map((s) => s.textEn).join(" ")) !==
        normalized(row.textEn)
    )
      throw new Error("英文段落未完整覆盖");
  if (includeExpressions) {
    for (const row of result) {
      // Reuse the verified translation when a paragraph is one utterance.
      // The splitter only saw the English and may have lost the source context.
      if (row.sentences.length === 1) row.sentences[0]!.textZh = row.textZh;
    }
  }
  return { paragraphs: result };
}

function contentFingerprint(payload: unknown): string {
  return createHash("sha256")
    .update(JSON.stringify(payload))
    .digest("hex")
    .slice(0, 16);
}
