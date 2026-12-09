import { createHash, randomInt } from "node:crypto";
import type {
  ContentGenerationSettings,
  ContentGenerationSettingsReader,
} from "../../content-formation/application/generate-english-candidates.js";

export type SceneStartPayload =
  | Readonly<{
      kind: "RECOMMENDATION";
      recommendationId: string;
      shortTopicZh: string;
      whyRelevantZh: string;
      sourceRefs: readonly string[];
    }>
  | Readonly<{
      kind: "TEMPLATE";
      templateId: string;
      titleZh: string;
      scopeZh: string;
    }>
  | Readonly<{ kind: "DIRECT_DESCRIPTION"; description: string }>;
export type SceneAnswerPayload = Readonly<{
  questionId: string;
  questionZh?: string | undefined;
  answerZh: string;
}>;
export type SceneUnitPayload = Readonly<{
  unitId: string;
  speaker: "USER" | "OTHER" | null;
  textZh: string;
  factReferences: readonly string[];
}>;
export type SceneSessionPayload = Readonly<{
  operationId: string;
  start: SceneStartPayload;
  contentType: "DIALOGUE" | "ARTICLE";
  answers: readonly SceneAnswerPayload[];
  collectedFacts: readonly string[];
  missingNonBlockingFacts: readonly string[];
  practiceGoalRef?: string | undefined;
}>;
export interface SceneFormationProvider {
  execute(
    task: string,
    command: Readonly<Record<string, unknown>>,
  ): Promise<unknown>;
}

const MAXIMUM_SCENE_QUESTIONS = 10;

export class GenerateSceneRecommendations {
  public constructor(private readonly provider: SceneFormationProvider) {}
  public async execute(
    command: Readonly<{
      accountId: string;
      commandId: string;
      sources: readonly Readonly<{
        sourceId: string;
        sourceType: "DIARY" | "QUICK_RECORDING" | "AI_SCENE";
        completedLocalDate: string;
        topicSummaryZh: string;
        confirmedTextZh: string;
        sceneContextZh: string;
      }>[];
    }>,
  ) {
    if (!command.accountId || !command.commandId || command.sources.length > 12)
      throw new Error("Invalid scene recommendation input");
    const orderedSources = [...command.sources].sort((left, right) =>
      right.completedLocalDate.localeCompare(left.completedLocalDate),
    );
    const value = record(
      await this.provider.execute("RECENT_SCENE_RECOMMENDATION_V1", {
        ...command,
        sources: orderedSources,
      }),
    );
    if (
      !Array.isArray(value.recommendations) ||
      value.recommendations.length > 4
    )
      throw new Error("Invalid scene recommendation output");
    const sourceIds = new Set(command.sources.map((source) => source.sourceId));
    const recommendations = value.recommendations.map((item) => {
      const recommendation = record(item);
      if (
        !strings(recommendation, [
          "recommendationId",
          "shortTopicZh",
          "whyRelevantZh",
          "differentiationKey",
        ]) ||
        !Array.isArray(recommendation.sourceRefs) ||
        !recommendation.sourceRefs.every(
          (id) => typeof id === "string" && sourceIds.has(id),
        )
      )
        throw new Error("Invalid scene recommendation output");
      return recommendation as {
        recommendationId: string;
        shortTopicZh: string;
        whyRelevantZh: string;
        sourceRefs: string[];
        differentiationKey: string;
      };
    });
    if (
      new Set(recommendations.map((item) => item.differentiationKey)).size !==
      recommendations.length
    )
      throw new Error("Invalid scene recommendation output");
    const recency = new Map(
      orderedSources.map((source, index) => [source.sourceId, index]),
    );
    const rank = (sourceRefs: readonly string[]) =>
      Math.min(
        ...sourceRefs.map((id) => recency.get(id) ?? Number.MAX_SAFE_INTEGER),
      );
    return {
      recommendations: recommendations
        .map((recommendation, index) => ({ recommendation, index }))
        .sort(
          (left, right) =>
            rank(left.recommendation.sourceRefs) -
              rank(right.recommendation.sourceRefs) || left.index - right.index,
        )
        .map(({ recommendation }) => recommendation),
    };
  }
}

export class GetNextSceneQuestion {
  public constructor(private readonly provider: SceneFormationProvider) {}
  public async execute(
    command: Readonly<{
      accountId: string;
      commandId: string;
      operationId: string;
      start: SceneStartPayload;
      contentType: "DIALOGUE" | "ARTICLE";
      confirmedAnswers: readonly SceneAnswerPayload[];
      remainingQuestions: number;
      remainingContentBudget: number;
      stepIndex: number;
      allowEarlyGeneration?: true | undefined;
      practiceGoalRef?: string | undefined;
    }>,
  ) {
    if (
      !command.accountId ||
      !command.commandId ||
      !command.operationId ||
      command.stepIndex !== command.confirmedAnswers.length ||
      command.stepIndex > MAXIMUM_SCENE_QUESTIONS ||
      command.remainingQuestions !==
        Math.max(0, MAXIMUM_SCENE_QUESTIONS - command.stepIndex) ||
      command.remainingContentBudget < 3
    )
      throw new Error("Invalid next-question input");
    const providerStart =
      command.start.kind === "RECOMMENDATION"
        ? {
            kind: "RECOMMENDATION" as const,
            shortTopicZh: command.start.shortTopicZh,
          }
        : command.start;
    const facts = sceneFactSources(command.start, command.confirmedAnswers);
    const lockedGoal = facts.find((fact) => fact.id === command.practiceGoalRef);
    if (command.practiceGoalRef && !lockedGoal) throw new Error("Unknown scene practice goal reference");
    const substantialAnswers = command.confirmedAnswers.filter((answer) => {
      const text = answer.answerZh.trim();
      return normalizeQuestion(text).length >= 20 && /[,，。；;、]/u.test(text) && !declinesExtraDetails(text);
    });
    const lastAnswer = command.confirmedAnswers.at(-1);
    if (command.allowEarlyGeneration && lastAnswer && declinesExtraDetails(lastAnswer.answerZh)) {
      const confirmed = substantialAnswers.length ? substantialAnswers.map((answer) => answer.answerZh)
        : recoverableSceneFacts(command);
      if (confirmed) return {
        action: "GENERATE" as const,
        collectedFacts: confirmed,
        missingNonBlockingFacts: [],
        ...(lockedGoal ? { practiceGoalRef: lockedGoal.id }
          : substantialAnswers[0] ? { practiceGoalRef: `answer:${substantialAnswers[0].questionId}` } : {}),
      };
    }
    const value = record(
      await this.provider.execute("SCENE_NEXT_QUESTION_V1", {
        ...command,
        start: providerStart,
        minimumOutputUnits: command.allowEarlyGeneration ? (command.contentType === "ARTICLE" ? 1 : 2) : 3,
        ...(command.allowEarlyGeneration ? { factSources: facts } : {}),
        minimumQuestions: command.allowEarlyGeneration ? 0 : 3,
        preferredMaximumQuestions: 3,
        maximumQuestions: MAXIMUM_SCENE_QUESTIONS,
        preferredConcreteSceneMoments: 1,
        maximumConcreteSceneMoments: 2,
        missingOutsideChosenMomentIsNonBlocking: true,
      }),
    );
    const repeatedQuestion = typeof value.questionZh === "string" &&
      command.confirmedAnswers.some((answer) =>
        answer.questionId === value.questionId ||
        (answer.questionZh !== undefined &&
          questionKey(answer.questionZh) === questionKey(value.questionZh as string)),
      );
    const proposedGoal = lockedGoal ??
      facts.find((fact) => fact.id === value.practiceGoalRef) ??
      (substantialAnswers[0]
        ? facts.find((fact) => fact.id === `answer:${substantialAnswers[0]!.questionId}`)
        : undefined);
    // An unavailable or repeated clarification must not send a usable scene
    // back around the question loop. Leave vague starts open for clarification.
    if (command.allowEarlyGeneration && (
      value.action === "INSUFFICIENT_INFORMATION" ||
      (value.action === "ASK" && (repeatedQuestion || command.remainingQuestions === 0 ||
        (command.stepIndex >= 3 && proposedGoal !== undefined)))
    )) {
      const recoveredFacts = recoverableSceneFacts(command);
      const goalAnswer = command.confirmedAnswers.find(
        (answer) => `answer:${answer.questionId}` === proposedGoal?.id,
      );
      const confirmedGoal = goalAnswer?.answerZh.trim();
      const fallbackFacts = recoveredFacts ?? (confirmedGoal && normalizeQuestion(confirmedGoal).length >= 20
        ? [confirmedGoal]
        : null);
      if (fallbackFacts !== null) {
        return {
          action: "GENERATE" as const,
          collectedFacts: fallbackFacts,
          missingNonBlockingFacts: [],
          ...(proposedGoal ? { practiceGoalRef: proposedGoal.id } : {}),
        };
      }
      if (command.remainingQuestions === 0) return { action: "INSUFFICIENT_INFORMATION" as const };
      if (repeatedQuestion || value.action === "INSUFFICIENT_INFORMATION") {
        const questions = command.contentType === "ARTICLE"
          ? ["这段内容里，你最想写清楚哪一件事？", "这件事里，你想保留哪个具体细节？"]
          : ["这段对话里，你最想对对方说什么？", "你会和谁聊这件事？"];
        const questionZh = questions.find((question) =>
          !command.confirmedAnswers.some(
            (answer) => answer.questionZh !== undefined && questionKey(answer.questionZh) === questionKey(question),
          ),
        );
        if (questionZh) return {
          action: "ASK" as const,
          questionId: `clarify-scene-${command.stepIndex}`,
          questionZh,
          options: [],
          ...(lockedGoal ? { practiceGoalRef: lockedGoal.id } : {}),
        };
      }
    }
    if (value.action === "INSUFFICIENT_INFORMATION") {
      if (command.stepIndex !== MAXIMUM_SCENE_QUESTIONS)
        throw new Error("Invalid next-question output");
      const recoveredFacts = recoverableSceneFacts(command);
      if (recoveredFacts !== null)
        return {
          action: "GENERATE" as const,
          collectedFacts: recoveredFacts,
          missingNonBlockingFacts: [],
        };
      return { action: "INSUFFICIENT_INFORMATION" as const };
    }
    if (value.action === "GENERATE") {
      if (
        (!command.allowEarlyGeneration && command.confirmedAnswers.length < 3) ||
        (command.confirmedAnswers.length === 0 && command.start.kind !== "DIRECT_DESCRIPTION") ||
        !arrayOfStrings(value.collectedFacts) ||
        !arrayOfStrings(value.missingNonBlockingFacts)
      )
        throw new Error("Invalid next-question output");
      const practiceGoalRef = proposedGoal?.id ??
        (command.allowEarlyGeneration && command.start.kind === "DIRECT_DESCRIPTION" ? "description" : undefined);
      if (practiceGoalRef !== undefined && !facts.some((source) => source.id === practiceGoalRef))
        throw new Error("Unknown scene practice goal reference");
      return {
        action: "GENERATE" as const,
        collectedFacts: value.collectedFacts,
        missingNonBlockingFacts: value.missingNonBlockingFacts,
        ...(typeof practiceGoalRef === "string" ? { practiceGoalRef } : {}),
      };
    }
    if (
      value.action !== "ASK" ||
      command.stepIndex >= MAXIMUM_SCENE_QUESTIONS ||
      !strings(value, ["questionId", "questionZh"]) ||
      !arrayOfStrings(value.options) ||
      repeatedQuestion
    )
      throw new Error("Invalid next-question output");
    return {
      action: "ASK" as const,
      questionId: value.questionId,
      questionZh: value.questionZh,
      options: uniqueSceneOptions(value.options),
      ...(lockedGoal ? { practiceGoalRef: lockedGoal.id } :
        typeof value.practiceGoalRef === "string" && facts.some((source) => source.id === value.practiceGoalRef)
          ? { practiceGoalRef: value.practiceGoalRef } : {}),
    };
  }
}

export class GenerateSceneDraft {
  public constructor(
    private readonly provider: SceneFormationProvider,
    private readonly settings?: ContentGenerationSettingsReader,
  ) {}
  public async execute(
    command: Readonly<{
      accountId: string;
      commandId: string;
      task: "SCENE_DIALOGUE_TURN_V1" | "SCENE_ARTICLE_DRAFT_V1";
      session: SceneSessionPayload;
      remainingContentBudget: number;
      previousUnits?: readonly SceneUnitPayload[] | undefined;
      draftVersion?: 2 | undefined;
    }>,
  ) {
    if (
      !command.accountId ||
      !command.commandId ||
      (command.session.answers.length === 0 && command.session.start.kind !== "DIRECT_DESCRIPTION") ||
      command.remainingContentBudget < 3 ||
      command.remainingContentBudget > 10 ||
      (command.task === "SCENE_ARTICLE_DRAFT_V1") !==
        (command.session.contentType === "ARTICLE")
    )
      throw new Error("Invalid scene generation input");
    const providerSession =
      command.session.start.kind === "RECOMMENDATION"
        ? {
            ...command.session,
            start: {
              kind: "RECOMMENDATION" as const,
              shortTopicZh: command.session.start.shortTopicZh,
            },
          }
        : command.session;
    const generationSettings: ContentGenerationSettings | undefined =
      await this.settings?.read(command.accountId);
    // Model summaries and rejected drafts are not additional user facts.
    // Retain each answer's question so a bare agreement keeps its exact scope.
    const confirmedAnswerFacts = command.session.answers.map((answer) =>
      answer.questionZh?.trim()
        ? `${answer.questionZh.trim()}：${answer.answerZh}`
        : answer.answerZh,
    );
    if (confirmedAnswerFacts.length === 0 && command.session.start.kind === "DIRECT_DESCRIPTION") {
      confirmedAnswerFacts.push(command.session.start.description);
    }
    const factSources = sceneFactSources(command.session.start, command.session.answers);
    const confirmedText = [
      ...(command.session.start.kind === "DIRECT_DESCRIPTION" ? [command.session.start.description] : []),
      ...command.session.answers.map((answer) => answer.answerZh),
    ].join("\n");
    const goal = factSources.find((source) => source.id === command.session.practiceGoalRef);
    if (command.session.practiceGoalRef && !goal) throw new Error("Unknown scene practice goal reference");
    const minimumOutputUnits = command.draftVersion === 2
      ? (command.session.contentType === "ARTICLE" ? 1 : 2)
      : 3;
    const generateCandidate = async (
      attempt: number,
      fidelityIssues: readonly SceneFidelityIssue[] = [],
      previousUnits = command.previousUnits,
      shapeCorrection?: SceneDraftOutputError,
      compactRebuild = false,
    ) => {
      const raw = await this.provider.execute(command.task, {
          ...command,
          ...(compactRebuild
            ? {
                commandId: `${command.commandId}:compact-rebuild-v1`,
                billingOperationId: command.commandId,
                callType: "AUTOMATIC_RETRY",
                fidelityIssues,
                compactRebuild: true,
              }
            : shapeCorrection
            ? {
                commandId: `${command.commandId}:${shapeCorrection.speakers ? "speaker" : "shape"}-repair-v1`,
                billingOperationId: command.commandId,
                callType: "AUTOMATIC_RETRY",
                ...(shapeCorrection.speakers ? {
                  speakerCorrection: "Return a full dialogue with at least one USER turn and at least one OTHER turn. If no reply was confirmed, use an open question or a neutral acknowledgement from the counterpart. Add no facts, promises, or outcomes.",
                } : {
                  shapeCorrection: `Previous draft failed: ${shapeCorrection.message}. Return a complete draft within the given unit count. Dialogue turns may use up to 48 characters. Article units may use up to 80. Use shorter complete sentences and preserve confirmed facts and speaker roles.`,
                }),
              }
            : attempt === 0
            ? {}
            : {
                commandId: `${command.commandId}:fidelity-repair-v1`,
                billingOperationId: command.commandId,
                callType: "AUTOMATIC_RETRY",
                previousUnits,
                fidelityIssues,
              }),
          session: { ...providerSession, collectedFacts: confirmedAnswerFacts },
          ...(generationSettings === undefined
            ? {}
            : { settings: generationSettings }),
          minimumOutputUnits,
          generationMode: attempt > 0 ? "FACT_REPAIR" : command.previousUnits?.length ? "USER_REGENERATE" : "INITIAL",
          ...(command.draftVersion === 2 ? { factSources, practiceGoal: goal ?? null } : {}),
      });
      if (!raw || typeof raw !== "object" || Array.isArray(raw))
        throw new SceneDraftOutputError("Invalid scene generation output");
      const value = record(raw);
      const patchOnly = attempt > 0 && command.draftVersion === 2;
      const outputUnits = Array.isArray(value.units) ? value.units.map(parseUnit) : [];
      const replacements = patchOnly
        ? outputUnits.filter((unit) => fidelityIssues.some((issue) => issue.unitId === unit.unitId))
        : outputUnits;
      if (patchOnly && (!previousUnits || fidelityIssues.some((issue) =>
        !replacements.some((replacement) => replacement.unitId === issue.unitId)) ||
        new Set(outputUnits.map((unit) => unit.unitId)).size !== outputUnits.length ||
        outputUnits.some((unit) => !previousUnits.some((old) => old.unitId === unit.unitId)))) {
        throw new SceneDraftOutputError("Scene repair returned no usable replacements");
      }
      const originalUnits = patchOnly && previousUnits
        ? previousUnits.map((unit) => replacements.find((replacement) => replacement.unitId === unit.unitId) ?? unit)
        : outputUnits;
      if (
        !strings(value, ["draftId", "contentType"]) ||
        value.contentType !== command.session.contentType ||
        originalUnits.length < minimumOutputUnits ||
        originalUnits.length > command.remainingContentBudget
      )
        throw new SceneDraftOutputError("Invalid scene generation output");
      if (command.draftVersion === 2 && originalUnits.some((unit) =>
        unit.factReferences.some((ref) => !factSources.some((source) => source.id === ref))))
        throw new SceneDraftOutputError("Unknown scene draft fact reference");
      if (new Set(originalUnits.map((unit) => unit.unitId)).size !== originalUnits.length)
        throw new SceneDraftOutputError("Duplicate scene unit identity");
      const maximumUnitCodePoints =
        command.session.contentType === "DIALOGUE" ? 48 : 80;
      // Preserve every character and its source references. Never split a
      // dialogue turn or cut a sentence in the middle to satisfy the limit.
      let units = originalUnits.flatMap((unit, index) => {
        if (command.session.contentType !== "ARTICLE" ||
            Array.from(unit.textZh.trim()).length <= maximumUnitCodePoints) return [unit];
        const sentences = unit.textZh.split(/(?<=[。！？；!?;])(?![”’」』）】])/u);
        const segments: string[] = [];
        for (const sentence of sentences) {
          const previous = segments.at(-1);
          if (previous !== undefined && Array.from((previous + sentence).trim()).length <= maximumUnitCodePoints)
            segments[segments.length - 1] = previous + sentence;
          else if (sentence.trim()) segments.push(sentence);
        }
        if (segments.length < 2) return [unit];
        return segments.map((textZh, part) => ({
          ...unit,
          textZh,
          unitId: `article-part:${index}:${part}:${createHash("sha256").update(unit.unitId).digest("hex").slice(0, 16)}`,
        }));
      });
      if (
        units.length > command.remainingContentBudget || units.some(
          (unit) =>
            Array.from(unit.textZh.trim()).length > maximumUnitCodePoints,
        )
      )
        throw new SceneDraftOutputError("Scene unit is too long for focused learning");
      if (
        value.contentType === "ARTICLE"
          ? units.some((unit) => unit.speaker !== null)
          : units.some((unit) => unit.speaker === null)
      )
        throw new SceneDraftOutputError("Invalid scene generation output");
      if (compactRebuild && value.contentType === "DIALOGUE" &&
        !hasConfirmedCounterpartReply(command.session.answers, confirmedText)) {
        const otherIds = new Set(units.filter((unit) => unit.speaker === "OTHER").map((unit) => unit.unitId));
        // A forecast or approval is unneeded when only the learner's request was supplied.
        // The independently reviewed fallback can still preserve all of the learner's lines.
        if (otherIds.size > 0 && units.some((unit) => unit.speaker === "OTHER" &&
          unconfirmedSceneFacts([unit], confirmedText, command.session.answers).length > 0)) {
          const firstOtherId = units.find((unit) => unit.speaker === "OTHER")!.unitId;
          units = units.flatMap((unit) => unit.unitId === firstOtherId
            ? [{ ...unit, textZh: "请稍等，我确认一下。", factReferences: [] }]
            : otherIds.has(unit.unitId) ? [] : [unit]);
        }
      }
      if (value.contentType === "DIALOGUE" &&
        (!units.some((unit) => unit.speaker === "USER") ||
          !units.some((unit) => unit.speaker === "OTHER")))
        throw new SceneDraftOutputError("Scene draft must include both speakers", true);
      if (new Set(units.map((unit) => unit.unitId)).size !== units.length)
        throw new SceneDraftOutputError("Duplicate scene unit identity");
      if (value.contentType === "DIALOGUE") {
        const turns = units.map((unit) => ({
          speaker: unit.speaker,
          text: normalizeQuestion(unit.textZh),
        })).filter(({ text }) => Array.from(text).length >= 7);
        if (new Set(turns.map(({ speaker, text }) => JSON.stringify([speaker, text]))).size !== turns.length)
          throw new SceneDraftOutputError("Dialogue repeats the same speaker's turn");
      }
      if (attempt > 0 && command.draftVersion === 2 && previousUnits) {
        const preserved = previousUnits.filter((unit) => !fidelityIssues.some((issue) => issue.unitId === unit.unitId));
        const retained = units.filter((unit) => preserved.some((old) => old.unitId === unit.unitId));
        if (preserved.length !== retained.length || preserved.some((old, index) => {
          const unit = retained[index]!;
          return old.unitId !== unit.unitId || old.speaker !== unit.speaker ||
            old.textZh !== unit.textZh || JSON.stringify(old.factReferences) !== JSON.stringify(unit.factReferences);
        }))
          throw new SceneDraftOutputError("Scene repair changed unaffected units");
      }
      if (attempt === 0 && command.previousUnits?.length &&
        sceneContentKey(units) === sceneContentKey(command.previousUnits))
        throw new SceneDraftOutputError("Scene regeneration repeated previous content");
      return {
        contentType: value.contentType as "DIALOGUE" | "ARTICLE",
        units,
      };
    };
    const reviewCandidate = async (
      candidate: Awaited<ReturnType<typeof generateCandidate>>,
      attempt: string,
    ) => {
      const review = parseSceneFidelityReview(
        await this.provider.execute("SCENE_DRAFT_FIDELITY_V1", {
          accountId: command.accountId,
          commandId: `${command.commandId}:fidelity-v1:${attempt}`,
          billingOperationId: command.commandId,
          session: { ...providerSession, collectedFacts: confirmedAnswerFacts },
          contentType: candidate.contentType,
          units: candidate.units,
          ...(command.draftVersion === 2 ? { factSources, practiceGoal: goal ?? null } : {}),
        }),
        candidate.units,
      );
      return [...review.issues, ...unconfirmedSceneFacts(candidate.units, confirmedText, command.session.answers)];
    };
    let issues: readonly SceneFidelityIssue[] = [];
    let candidate: Awaited<ReturnType<typeof generateCandidate>>;
    try {
      candidate = await generateCandidate(0).catch((error: unknown) => {
        if (!(error instanceof SceneDraftOutputError)) throw error;
        return generateCandidate(0, [], command.previousUnits, error);
      });
      issues = await reviewCandidate(candidate, "0");
      if (issues.length > 0) {
        await new Promise((resolve) => setTimeout(resolve, 100 + randomInt(151)));
        candidate = await generateCandidate(1, issues, candidate.units);
        issues = await reviewCandidate(candidate, "1");
        if (issues.length > 0)
          throw new SceneDraftOutputError("Scene draft failed factual fidelity review");
      }
    } catch (error) {
      if (!(error instanceof SceneDraftOutputError) || command.draftVersion !== 2) throw error;
      candidate = await generateCandidate(0, issues, command.previousUnits, undefined, true);
      if ((await reviewCandidate(candidate, "compact")).length > 0)
        throw new SceneDraftOutputError("Scene draft failed factual fidelity review");
    }
    const previous = command.previousUnits;
    if (previous?.length && sceneContentKey(candidate.units) === sceneContentKey(previous))
      throw new SceneDraftOutputError("Scene regeneration repeated previous content");
    return {
      draftId: `scene-${createHash("sha256")
        .update(JSON.stringify([command.accountId, command.commandId]))
        .digest("hex")
        .slice(0, 32)}`,
      ...candidate,
    };
  }
}

type SceneFidelityIssue = Readonly<{
  unitId: string;
  reason:
    | "UNSUPPORTED_FACT"
    | "ROLE_CHANGED"
    | "TEMPORAL_CHANGED"
    | "INTENT_CHANGED"
    | "PRACTICE_GOAL_MISSING"
    | "CONTRADICTION";
  explanationZh: string;
}>;

const hasConfirmedCounterpartReply = (answers: readonly SceneAnswerPayload[], confirmedText: string) =>
  answers.some(({ questionZh = "", answerZh }) =>
    !declinesExtraDetails(answerZh) &&
    /(?:对方|室友|朋友|同事|邻居|店员|前台|主管|老师|同桌|工作人员|成员|长辈).*(?:怎么(?:说|回复|答|回应)|(?:说|回复|回应)了什么|有没有回复|回复是|是否同意|答应吗)/u.test(questionZh) &&
    !/^(?:不清楚|没有|未|没确认|不知道|不确定|暂未|还没)/u.test(answerZh.trim()),
  ) || /(?:对方|室友|朋友|同事|邻居|店员|前台|主管|老师|同桌|工作人员|成员|长辈)(?:已经|直接|也|明确|只)?(?:说|答应|回复|同意)[：:，,\p{Script=Han}]/u.test(confirmedText);

// A template or recommendation supplies a topic, not concrete identities, bookings or gifts.
const unconfirmedSceneFacts = (
  units: readonly SceneUnitPayload[],
  confirmedText: string,
  answers: readonly SceneAnswerPayload[],
): SceneFidelityIssue[] => units.flatMap((unit, index) => {
  const followsHealthQuestion = /身体.{0,8}(?:怎么样|如何|还好吗|好吗)/u.test(units[index - 1]?.textZh ?? "");
  const healthClaim = followsHealthQuestion
    ? /^(?:我身体)?(?:挺好|很好|好着呢|不太好|好多了|已经好了|没事了)/u.exec(unit.textZh)?.[0]
    : undefined;
  const claims = [
    ...(healthClaim ? [healthClaim] : []),
    ...[...unit.textZh.matchAll(/(?:^|[，。！？、：\s])([赵钱孙李周吴郑王冯陈蒋沈韩杨朱秦许何吕张刘黄林梁谢宋唐徐郭罗高马胡][\p{Script=Han}]?(?:经理|老师|医生|师傅|主管|先生|女士|同学|总监|主任))(?=[，。！？：,.!?：\s]|$)/gu)]
      .map((match) => match[1]!),
    ...[...unit.textZh.matchAll(/(?:(?:今天|昨天|前天|明天|后天|(?:这|上|下)?周[一二三四五六日天])(?:早上|上午|中午|下午|晚上)(?:[零〇一二三四五六七八九十两\d]{1,3}点)?|(?:从)?本周起|每周(?:[一二三四五六日天])?|(?:会议室|房间|教室|房号|门牌号)\s*(?:是|在)?\s*[\d零〇一二三四五六七八九]{2,5}|[\d零〇一二三四五六七八九]{2,5}\s*(?:室|号房间|号教室|号会议室))/gu)]
      .map((match) => match[0]),
    ...[...unit.textZh.matchAll(/(?:我姓|本人姓)([\p{Script=Han}]{1,2})(?=[，。！、；,.!;\s]|$)/gu)].map((match) => `姓${match[1]}`),
    ...[...unit.textZh.matchAll(/(?:姓名是|我叫|本人叫)[“"「]?([\p{Script=Han}]{2,5})[”"」]?(?=[，。！、；,.!;\s]|$)/gu)]
      .map((match) => match[1]!)
      .filter((claim) => !/^(什么|谁|本人|我本人|本人姓名|我的名字|我的姓名|你的名字|您的名字)$/u.test(claim)),
    ...[...unit.textZh.matchAll(/(?:我|已经|有的[，,])[^。！？!?；;]{0,12}(?:预订|订了)(?:了|一间|两间|一套|两套|的)*(大床|双床|单人|双人|标准|豪华|家庭)(?:房|间)/gu)].map((match) => match[1]!),
    ...[...unit.textZh.matchAll(/(?:我(?:给(?:您|你))?|给(?:您|你))(?:特意)?(?:带了|买了|准备了)(?:一[些点份盒袋]|点|些)?([^，。！？!?；;,.]{1,20})/gu)]
      .flatMap((match) => match[1]!.split(/和|及|还有|、/u))
      .map((claim) => claim.trim())
      .filter((claim) => claim.length >= 2),
  ];
  const evidence = normalizeQuestion(confirmedText);
  const normalizeDigits = (value: string) =>
    value.normalize("NFKC").replace(/[零〇一二三四五六七八九]/gu,
      (character) => String("〇一二三四五六七八九".indexOf(character === "零" ? "〇" : character)));
  const unsupported = [...new Set(claims.filter((claim) => {
    const room = /室|房间|房号|门牌号/u.test(claim)
      ? /\d{2,5}/u.exec(normalizeDigits(claim))?.[0]
      : undefined;
    return room ? !new RegExp(`(?:^|\\D)${room}(?:\\D|$)`, "u").test(normalizeDigits(confirmedText))
      : !evidence.includes(normalizeQuestion(claim));
  }))];
  const proceduralText = /(?:不需要|不用|没必要).{0,12}(?:写入|加入|练习里|练习中)|(?:按|仅用|以)(?:前面|现有|已有).{0,12}(?:即可|就好|为准)/u;
  const replyEvidence = hasConfirmedCounterpartReply(answers, confirmedText);
  if (proceduralText.test(unit.textZh)) unsupported.push("关于如何生成或写入练习的说明");
  const reportedAction = /(?:已(?:经)?|刚刚)(?:向[^，。！？]{1,10})?(?:提交(?:了)?(?:报修|申请|报告)|报修(?:了)?|预约(?:了)?|登记(?:了)?|预订(?:了)?)/u.exec(unit.textZh)?.[0];
  if (reportedAction && !/(?:已(?:经)?|刚刚).{0,12}(?:提交|报修|预约|登记|预订)/u.test(confirmedText)) {
    unsupported.push(reportedAction);
  }
  if (unit.speaker === "OTHER" && !replyEvidence &&
    /(?:有的[，,]|还有(?:一次|一场|一班)|(?:每周|每晚|每天)(?:[一二三四五六日天]|都有)|(?:免费|不收费)|没问题|(?:确定|已经)(?:有|预订|预约|安排)|(?:^|[。！，,])\s*是\s*[0-9零〇一二三四五六七八九]{2,5}\s*室)/u.test(unit.textZh)) {
    unsupported.push("对方的具体答复或承诺");
  }
  const approval = /^(?:(?:好[的啊呀]?)[，、,]\s*)?(当然可以|可以|没问题)(?=\s*(?:[，。！、；,.!;]|$))/u.exec(unit.textZh.trim())?.[1];
  if (unit.speaker === "OTHER" && approval &&
    !answers.some(({ questionZh, answerZh }) => /(?:对方|朋友|同事|店员|前台|主管|老师|同桌).*(?:怎么(?:说|回复|答|回应)|说了什么|是否同意|接受吗|答应吗)/u.test(questionZh ?? "") &&
      /(?:同意|答应|接受|可以|没问题)/u.test(answerZh) && !/(?:不同意|没同意|不能|不接受|没有答应)/u.test(answerZh)) &&
    !/(?:对方|朋友|同事|店员|前台|主管|老师|同桌)(?:已经|也|明确)?(?:同意|答应|接受|说可以|说没问题)/u.test(confirmedText)) {
    unsupported.push(approval);
  }
  return unsupported.length ? [{
    unitId: unit.unitId,
    reason: "UNSUPPORTED_FACT",
    explanationZh: `用户未确认“${unsupported.join("、")}”。保留沟通目的，移除未经确认的具体内容，必要时用自然问句承接。`,
  }] : [];
});

const parseSceneFidelityReview = (
  raw: unknown,
  units: readonly SceneUnitPayload[],
) => {
  const value = record(raw);
  if (
    !Array.isArray(value.issues) ||
    !["PASS", "FAIL"].includes(String(value.decision))
  )
    throw new SceneDraftOutputError("Invalid scene fidelity review");
  const issues = value.issues.map((rawIssue): SceneFidelityIssue => {
    const issue = record(rawIssue);
    if (
      !strings(issue, ["unitId", "reason", "explanationZh"]) ||
      !units.some((unit) => unit.unitId === issue.unitId) ||
      ![
        "UNSUPPORTED_FACT",
        "ROLE_CHANGED",
        "TEMPORAL_CHANGED",
        "INTENT_CHANGED",
        "PRACTICE_GOAL_MISSING",
        "CONTRADICTION",
      ].includes(String(issue.reason))
    )
      throw new SceneDraftOutputError("Invalid scene fidelity issue");
    return issue as SceneFidelityIssue;
  });
  if ((value.decision === "PASS") !== (issues.length === 0))
    throw new SceneDraftOutputError("Inconsistent scene fidelity decision");
  return { decision: value.decision as "PASS" | "FAIL", issues };
};

export class ReviewSceneEdit {
  public constructor(private readonly provider: SceneFormationProvider) {}
  public async execute(
    command: Readonly<{
      accountId: string;
      commandId: string;
      contentType: "DIALOGUE" | "ARTICLE";
      changedUnitIds: readonly string[];
      originalUnits: readonly SceneUnitPayload[];
      editedUnits: readonly SceneUnitPayload[];
    }>,
  ) {
    if (
      !command.accountId ||
      !command.commandId ||
      command.changedUnitIds.length < 1 ||
      command.originalUnits.length !== command.editedUnits.length
    )
      throw new Error("Invalid scene edit review input");
    const value = record(
      await this.provider.execute("SCENE_EDIT_REVIEW_V1", command),
    );
    if (value.decision === "PASS") return { decision: "PASS" as const };
    const valid = new Set([
      "REQUIRED_INFORMATION_MISSING",
      "CONTRADICTION",
      "UNINTELLIGIBLE",
      "SEVERELY_UNNATURAL",
    ]);
    if (
      value.decision !== "NEEDS_USER_EDIT" ||
      !Array.isArray(value.issues) ||
      value.issues.length < 1
    )
      throw new Error("Invalid scene edit review output");
    const issues = value.issues.map((item) => {
      const issue = record(item);
      if (
        !strings(issue, ["unitId", "reason", "explanationZh"]) ||
        typeof issue.startOffset !== "number" ||
        typeof issue.endOffset !== "number" ||
        issue.startOffset < 0 ||
        issue.endOffset <= issue.startOffset ||
        !valid.has(issue.reason as string) ||
        !command.changedUnitIds.includes(issue.unitId as string)
      )
        throw new Error("Invalid scene edit review output");
      return issue as {
        unitId: string;
        startOffset: number;
        endOffset: number;
        reason:
          | "REQUIRED_INFORMATION_MISSING"
          | "CONTRADICTION"
          | "UNINTELLIGIBLE"
          | "SEVERELY_UNNATURAL";
        explanationZh: string;
      };
    });
    return { decision: "NEEDS_USER_EDIT" as const, issues };
  }
}

class SceneDraftOutputError extends Error {
  readonly code = "SCENE_DRAFT_NOT_DELIVERED";
  constructor(message: string, readonly speakers = false) { super(message); }
}

const parseUnit = (value: unknown): SceneUnitPayload => {
  const unit = record(value);
  if (
    !strings(unit, ["unitId", "textZh"]) ||
    !(
      unit.speaker === null ||
      unit.speaker === "USER" ||
      unit.speaker === "OTHER"
    ) ||
    !arrayOfStrings(unit.factReferences)
  )
    throw new SceneDraftOutputError("Invalid scene generation output");
  return unit as SceneUnitPayload;
};
const normalizeQuestion = (value: string) =>
  value
    .normalize("NFKC")
    .replace(/[\s\p{P}\p{S}]/gu, "")
    .toLocaleLowerCase();
const questionKey = (value: string) =>
  normalizeQuestion(value.replace(/([?？])\s*[（(][^()（）]*[）)]\s*$/u, "$1"));
const declinesExtraDetails = (value: string) =>
  /^(?:按前面(?:确认的情况)?(?:即可|就好)|(?:其他|其余)(?:细节)?(?:暂未确定|暂时不确定|不清楚|不用补充)|先按前面的(?:来|写|生成))(?:[，、；。\s].*)?$/u.test(value.trim());
const sceneContentKey = (units: readonly SceneUnitPayload[]) =>
  units.map((unit) => unit.textZh.normalize("NFKC").replace(/[\s\p{P}\p{S}]/gu, "")).join("");

const uniqueSceneOptions = (options: readonly string[]): string[] => {
  const seen = new Set<string>();
  const cleaned: string[] = [];
  for (const option of options) {
    const key = normalizeQuestion(option);
    if (!key || seen.has(key) || /^(其他(请说明|请填写)?|自行填写|自定义|自己填写)$/u.test(key)) continue;
    seen.add(key);
    cleaned.push(option.trim());
    if (cleaned.length === 5) break;
  }
  return cleaned;
};
const recoverableSceneFacts = (
  command: Readonly<{
    start: SceneStartPayload;
    confirmedAnswers: readonly SceneAnswerPayload[];
  }>,
): string[] | null => {
  const vagueAnswers = new Set([
    "不知道",
    "不清楚",
    "不确定",
    "随便",
    "没有",
    "没什么",
    "无",
    "哪知道",
  ]);
  const distinctAnswers = new Map<string, string>();
  for (const answer of command.confirmedAnswers) {
    const fact = answer.answerZh.trim();
    const normalized = normalizeQuestion(fact);
    if (
      normalized.length < 2 ||
      vagueAnswers.has(normalized) ||
      distinctAnswers.has(normalized)
    )
      continue;
    distinctAnswers.set(normalized, fact);
  }
  const answerFacts = [...distinctAnswers.values()];
  const totalAnswerCodePoints = answerFacts.reduce(
    (total, fact) => total + Array.from(fact).length,
    0,
  );
  if (
    answerFacts.length < 3 &&
    !(answerFacts.length >= 2 && totalAnswerCodePoints >= 24)
  )
    return null;
  const startFact =
    command.start.kind === "DIRECT_DESCRIPTION"
      ? command.start.description.trim()
      : command.start.kind === "TEMPLATE"
        ? `${command.start.titleZh}：${command.start.scopeZh}`.trim()
        : command.start.shortTopicZh.trim();
  return [...new Set([startFact, ...answerFacts].filter(Boolean))];
};
const record = (value: unknown): Record<string, unknown> => {
  if (typeof value !== "object" || value === null)
    throw new Error("Invalid scene provider output");
  return value as Record<string, unknown>;
};
const strings = (value: Record<string, unknown>, keys: string[]) =>
  keys.every(
    (key) => typeof value[key] === "string" && (value[key] as string).trim(),
  );
const arrayOfStrings = (value: unknown): value is string[] =>
  Array.isArray(value) && value.every((item) => typeof item === "string");

const sceneFactSources = (start: SceneStartPayload, answers: readonly SceneAnswerPayload[]) => [
  ...(start.kind === "DIRECT_DESCRIPTION" ? [{ id: "description", textZh: start.description }] : []),
  ...answers.map((answer) => ({
    id: `answer:${answer.questionId}`,
    textZh: answer.questionZh ? `${answer.questionZh}：${answer.answerZh}` : answer.answerZh,
  })),
];
