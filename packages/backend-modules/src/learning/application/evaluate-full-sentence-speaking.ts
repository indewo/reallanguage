import { record, validateAudio } from "./generate-speaking-transcription.js";
import {
  consistentRetellingMeaning,
  correctionMentionsBothNumbers,
} from "./retelling-meaning.js";

export type FullSentenceSpeakingEvaluationCommand = Readonly<{
  accountId: string;
  chapterId: string;
  sentenceId: string;
  targetTextEn: string;
  confirmedTranscript: string;
  targetHidden: true;
  answerAudioPlayed: boolean;
  userTranscriptConfirmed: true;
  audioMimeType: "audio/mp4";
  audioBase64: string;
  commandId: string;
}>;

export interface FullSentenceSpeakingEvaluationProvider {
  generate(command: FullSentenceSpeakingEvaluationCommand): Promise<unknown>;
}

export class EvaluateFullSentenceSpeaking {
  public constructor(
    private readonly provider: FullSentenceSpeakingEvaluationProvider,
  ) {}

  public async execute(command: FullSentenceSpeakingEvaluationCommand) {
    validateAudio(command.audioMimeType, command.audioBase64);
    if (!command.targetTextEn.trim() || !command.confirmedTranscript.trim()) {
      throw new Error("Invalid full sentence speaking input");
    }
    const output = await this.provider.generate(command);
    if (
      !record(output) ||
      !["PASS", "FAIL", "INCONCLUSIVE"].includes(String(output.decision)) ||
      !Number.isInteger(output.completenessScore) ||
      Number(output.completenessScore) < 0 ||
      Number(output.completenessScore) > 100 ||
      typeof output.coreMeaningRecognizable !== "boolean" ||
      typeof output.pronunciationIntelligible !== "boolean" ||
      typeof output.feedbackZh !== "string" ||
      !output.feedbackZh.trim() ||
      typeof output.pronunciationConfidence !== "number" ||
      !Number.isFinite(output.pronunciationConfidence) ||
      output.pronunciationConfidence < 0 ||
      output.pronunciationConfidence > 1
    )
      throw new Error("Invalid full sentence speaking output");
    const decision =
      output.pronunciationConfidence < 0.6 ? "INCONCLUSIVE" : output.decision;
    return {
      decision,
      completenessScore: output.completenessScore,
      coreMeaningRecognizable: output.coreMeaningRecognizable,
      pronunciationIntelligible: output.pronunciationIntelligible,
      feedbackZh: output.feedbackZh,
      pronunciationConfidence: output.pronunciationConfidence,
      ...(decision === "FAIL"
        ? transcriptFeedback(
            output,
            command.confirmedTranscript,
            command.targetTextEn,
          )
        : {}),
    };
  }
}

// Extra coaching is optional. A malformed or ambiguous quote must never invalidate
// a paid assessment or result in highlighting an unrelated part of the sentence.
function transcriptFeedback(
  output: Record<string, unknown>,
  transcript: string,
  target: string,
) {
  const meaning = optionalText(output.transcriptMeaningZh, 2000);
  const quote = optionalText(output.transcriptErrorText, 120);
  const mistake = narrowQuote(
    transcript,
    target,
    quote,
    String(output.feedbackZh),
  );
  return {
    ...(meaning && consistentRetellingMeaning(transcript, meaning)
      ? { transcriptMeaningZh: meaning }
      : {}),
    ...(mistake ? { transcriptErrorText: mistake } : {}),
  };
}

// Trim shared context from a verified quote. A diff alone is never sufficient.
function narrowQuote(
  transcript: string,
  target: string,
  quote: string | undefined,
  feedback: string,
) {
  const words = (text: string) => [
    ...text.matchAll(/[\p{L}\p{N}_]+(?:['’-][\p{L}\p{N}_]+)*/gu),
  ];
  const actual = words(transcript);
  const expected = words(target);
  let first = 0;
  let end = actual.length;
  let expectedEnd = expected.length;
  while (
    first < end &&
    first < expectedEnd &&
    actual[first]![0].toLowerCase() === expected[first]![0].toLowerCase()
  )
    first++;
  while (
    end > first &&
    expectedEnd > first &&
    actual[end - 1]![0].toLowerCase() ===
      expected[expectedEnd - 1]![0].toLowerCase()
  ) {
    end--;
    expectedEnd--;
  }
  if (first === end) return;
  if (!quote) {
    if (end !== first + 1 || expectedEnd !== end) return;
    const word = actual[first]![0];
    return correctionMentionsBothNumbers(word, expected[first]![0], feedback) &&
      uniqueWordStart(transcript, word) !== undefined
      ? word
      : undefined;
  }
  const quoteStart = uniqueWordStart(transcript, quote);
  if (quoteStart === undefined) return;
  const last = actual[end - 1]!;
  const changed = transcript.slice(
    Math.max(quoteStart, actual[first]!.index),
    Math.min(quoteStart + quote.length, last.index + last[0].length),
  );
  return uniqueWordStart(transcript, changed) !== undefined
    ? changed
    : undefined;
}

function optionalText(value: unknown, limit: number) {
  if (typeof value !== "string") return;
  const text = value.trim();
  if (text.length <= limit && !/[\r\n\p{Cs}]/u.test(text)) return text;
}

function uniqueWordStart(transcript: string, quote: string) {
  if (!/^[a-z0-9](?:.*[a-z0-9])?$/iu.test(quote)) return;
  const wordPart = /[\p{L}\p{N}_'’-]/u;
  let found: number | undefined;
  for (
    let i = transcript.indexOf(quote);
    i !== -1;
    i = transcript.indexOf(quote, i + 1)
  ) {
    if (
      wordPart.test(transcript[i - 1] ?? "") ||
      wordPart.test(transcript[i + quote.length] ?? "")
    )
      continue;
    if (found !== undefined) return;
    found = i;
  }
  return found;
}
