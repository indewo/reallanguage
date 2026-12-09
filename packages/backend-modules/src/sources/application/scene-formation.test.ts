import { describe, expect, it, vi } from "vitest";
import {
  GenerateSceneDraft,
  GenerateSceneRecommendations,
  GetNextSceneQuestion,
  ReviewSceneEdit,
} from "./scene-formation.js";

// Existing generation-shape tests isolate the independent semantic reviewer.
const generationWithIsolatedFidelityPass = (
  provider: ConstructorParameters<typeof GenerateSceneDraft>[0],
  settings?: ConstructorParameters<typeof GenerateSceneDraft>[1],
) =>
  new GenerateSceneDraft(
    {
      execute: (task, input) =>
        task === "SCENE_DRAFT_FIDELITY_V1"
          ? Promise.resolve({ decision: "PASS", issues: [] })
          : provider.execute(task, input),
    },
    settings,
  );

describe("scene draft factual gate", () => {
  const units = [
    {
      unitId: "u1",
      speaker: "USER",
      textZh: "我周五完成报告。",
      factReferences: [],
    },
    {
      unitId: "u2",
      speaker: "OTHER",
      textZh: "完成后同步项目组。",
      factReferences: [],
    },
    {
      unitId: "u3",
      speaker: "USER",
      textZh: "提交前群发给所有人。",
      factReferences: [],
    },
  ];
  const command = {
    accountId: "account",
    commandId: "root",
    task: "SCENE_DIALOGUE_TURN_V1" as const,
    session: {
      operationId: "operation",
      start: {
        kind: "DIRECT_DESCRIPTION" as const,
        description: "确认报告时间",
      },
      contentType: "DIALOGUE" as const,
      answers: [{ questionId: "q1", answerZh: "完成后同步项目组" }],
      collectedFacts: [],
      missingNonBlockingFacts: [],
    },
    remainingContentBudget: 6,
  };
  const fail = {
    decision: "FAIL",
    issues: [
      {
        unitId: "u3",
        reason: "TEMPORAL_CHANGED",
        explanationZh: "完成后不等于提交前。",
      },
    ],
  };
  it("repairs a one-sided dialogue before sending it to the factual reviewer", async () => {
    const valid = units.slice(0, 2);
    const oneSided = valid.map((unit) => ({ ...unit, speaker: "USER" }));
    const execute = vi.fn()
      .mockResolvedValueOnce({ draftId: "first", contentType: "DIALOGUE", units: oneSided })
      .mockResolvedValueOnce({ draftId: "second", contentType: "DIALOGUE", units: valid })
      .mockResolvedValueOnce({ decision: "PASS", issues: [] });
    await expect(new GenerateSceneDraft({ execute }).execute({ ...command, draftVersion: 2 }))
      .resolves.toMatchObject({ units: valid });
    expect(execute.mock.calls[1]?.[1]).toMatchObject({
      commandId: "root:speaker-repair-v1",
      billingOperationId: "root",
      callType: "AUTOMATIC_RETRY",
      speakerCorrection: expect.stringContaining("one OTHER turn"),
    });
    expect(execute.mock.calls[2]?.[0]).toBe("SCENE_DRAFT_FIDELITY_V1");
  });

  it("stops after one speaker repair if the counterpart is still absent", async () => {
    const oneSided = units.map((unit) => ({ ...unit, speaker: "USER" }));
    const execute = vi.fn().mockResolvedValue({ draftId: "draft", contentType: "DIALOGUE", units: oneSided });
    await expect(new GenerateSceneDraft({ execute }).execute(command))
      .rejects.toThrow("Scene draft must include both speakers");
    expect(execute).toHaveBeenCalledTimes(2);
  });
  it("repairs a long dialogue turn before factual review", async () => {
    const valid = units.slice(0, 2);
    const long = [{ ...valid[0], textZh: "请留意报告。".repeat(15) }, valid[1]];
    const execute = vi.fn()
      .mockResolvedValueOnce({ draftId: "first", contentType: "DIALOGUE", units: long })
      .mockResolvedValueOnce({ draftId: "second", contentType: "DIALOGUE", units: valid })
      .mockResolvedValueOnce({ decision: "PASS", issues: [] });
    await expect(new GenerateSceneDraft({ execute }).execute({ ...command, draftVersion: 2 }))
      .resolves.toMatchObject({ units: valid });
    expect(execute.mock.calls[1]?.[1]).toMatchObject({
      commandId: "root:shape-repair-v1",
      billingOperationId: "root",
      shapeCorrection: expect.stringContaining("too long"),
    });
    expect(execute.mock.calls[2]?.[0]).toBe("SCENE_DRAFT_FIDELITY_V1");
  });
  it("rechecks a gift added to a greeting even if the fidelity reviewer passes it", async () => {
    const greeting = { ...units[0]!, textZh: "奶奶，我来看您啦！" };
    const reply = { ...units[1]!, textZh: "快进来坐。" };
    const invented = { ...greeting, textZh: "奶奶，我给您带了点水果和糕点。" };
    const execute = vi.fn()
      .mockResolvedValueOnce({ draftId: "draft", contentType: "DIALOGUE", units: [invented, reply] })
      .mockResolvedValueOnce({ decision: "PASS", issues: [] })
      .mockResolvedValueOnce({ draftId: "repair", contentType: "DIALOGUE", units: [greeting] })
      .mockResolvedValueOnce({ decision: "PASS", issues: [] });
    const result = await new GenerateSceneDraft({ execute }).execute({
      ...command, draftVersion: 2,
      session: {
        ...command.session,
        start: { kind: "DIRECT_DESCRIPTION", description: "探望祖母时问好" },
        answers: [{ questionId: "greeting", answerZh: greeting.textZh }],
      },
    });
    expect(result.units).toEqual([greeting, reply]);
    expect(execute.mock.calls[2]?.[1].fidelityIssues).toMatchObject([
      { unitId: greeting.unitId, reason: "UNSUPPORTED_FACT", explanationZh: expect.stringContaining("水果、糕点") },
    ]);
  });
  it("passes the selected goal to drafting and review of a two-turn scene", async () => {
    const short = units.slice(0, 2).map((unit) => ({ ...unit, factReferences: ["answer:q1"] }));
    const execute = vi.fn()
      .mockResolvedValueOnce({ draftId: "model", contentType: "DIALOGUE", units: short })
      .mockResolvedValueOnce({ decision: "PASS", issues: [] });
    const result = await new GenerateSceneDraft({ execute }).execute({
      ...command, draftVersion: 2, session: { ...command.session, practiceGoalRef: "answer:q1" },
    });
    expect(result.units).toEqual(short);
    const goal = { id: "answer:q1", textZh: "完成后同步项目组" };
    expect(execute.mock.calls[0]?.[1]).toMatchObject({ minimumOutputUnits: 2, generationMode: "INITIAL", practiceGoal: goal });
    expect(execute.mock.calls[1]?.[1]).toMatchObject({ practiceGoal: goal });
  });
  it.each([
    ["有的，我姓李，预订了一间大床房。", "姓李、大床"],
    ["有的，我预订了房间，姓名是李明。", "李明"],
  ])("repairs invented booking details even when the model reviewer accepts %s", async (textZh, unsupported) => {
    const other = { unitId: "a", speaker: "OTHER" as const, textZh: "您好，请问您有预订吗？", factReferences: [] };
    const invented = { unitId: "b", speaker: "USER" as const, textZh, factReferences: [] };
    const corrected = { ...invented, textZh: "有的，麻烦您帮我核对一下预订信息。" };
    const execute = vi.fn()
      .mockResolvedValueOnce({ draftId: "draft", contentType: "DIALOGUE", units: [other, invented] })
      .mockResolvedValueOnce({ decision: "PASS", issues: [] })
      .mockResolvedValueOnce({ draftId: "patch", contentType: "DIALOGUE", units: [corrected] })
      .mockResolvedValueOnce({ decision: "PASS", issues: [] });
    await expect(new GenerateSceneDraft({ execute }).execute({
      ...command,
      draftVersion: 2,
      previousUnits: [other, { ...invented, textZh: "我想核对一下预订信息。" }],
      session: { ...command.session,
        start: { kind: "TEMPLATE", templateId: "travel", titleZh: "旅行、交通与住宿", scopeZh: "旅行" },
        answers: [{ questionId: "check-in", answerZh: "办理入住，核对预订信息" }],
      },
    })).resolves.toMatchObject({ units: [other, corrected] });
    expect(execute.mock.calls[2]?.[1].fidelityIssues).toEqual([
      { unitId: "b", reason: "UNSUPPORTED_FACT", explanationZh: expect.stringContaining(unsupported) },
    ]);
  });

  it("rejects references outside the current scene", async () => {
    const execute = vi.fn().mockResolvedValue({ draftId: "model", contentType: "DIALOGUE",
      units: [{ ...units[0], factReferences: ["answer:unknown"] }, ...units.slice(1)] });
    await expect(new GenerateSceneDraft({ execute }).execute({ ...command, draftVersion: 2 }))
      .rejects.toThrow("Unknown scene draft fact reference");
  });

  it("allows a single paragraph for a direct description on v2", async () => {
    const short = [{ unitId: "p1", speaker: null, textZh: "我想请酒店前台换一间安静的房间。", factReferences: ["description"] }];
    const draft = { draftId: "model", contentType: "ARTICLE", units: short };
    const execute = vi.fn().mockResolvedValueOnce(draft)
      .mockResolvedValueOnce({ decision: "PASS", issues: [] });
    const request = {
      ...command, task: "SCENE_ARTICLE_DRAFT_V1" as const,
      session: { ...command.session, contentType: "ARTICLE" as const, answers: [],
        start: { kind: "DIRECT_DESCRIPTION" as const, description: "想请酒店前台换一间安静的房间" } },
    };
    await expect(new GenerateSceneDraft({ execute }).execute({ ...request, draftVersion: 2 }))
      .resolves.toMatchObject({ units: short });
    await expect(new GenerateSceneDraft({ execute: async () => draft }).execute(request))
      .rejects.toThrow("Invalid scene generation output");
  });

  it("keeps the original unaffected turn when v2 correction also returns rewritten context", async () => {
    const corrected = { ...units[2], textZh: "我完成后同步项目组。" };
    const execute = vi.fn()
      .mockResolvedValueOnce({ draftId: "model", contentType: "DIALOGUE", units })
      .mockResolvedValueOnce(fail)
      .mockResolvedValueOnce({ draftId: "repair", contentType: "DIALOGUE", units: [
        { ...units[0], textZh: "我星期五完成报告。" }, units[1],
        corrected,
      ] })
      .mockResolvedValueOnce({ decision: "PASS", issues: [] });
    await expect(new GenerateSceneDraft({ execute }).execute({ ...command, draftVersion: 2 }))
      .resolves.toMatchObject({ units: [units[0], units[1], corrected] });
    expect(execute.mock.calls[2]?.[1]).toMatchObject({ generationMode: "FACT_REPAIR" });
  });

  it("merges only corrected turns before reviewing the whole draft", async () => {
    const fixed = { ...units[2], textZh: "我完成后同步项目组。" };
    const execute = vi.fn()
      .mockResolvedValueOnce({ draftId: "model", contentType: "DIALOGUE", units })
      .mockResolvedValueOnce(fail)
      .mockResolvedValueOnce({ draftId: "repair", contentType: "DIALOGUE", units: [fixed] })
      .mockResolvedValueOnce({ decision: "PASS", issues: [] });
    const result = await new GenerateSceneDraft({ execute }).execute({ ...command, draftVersion: 2 });
    expect(result.units).toEqual([units[0], units[1], fixed]);
    expect(execute.mock.calls[3]?.[1]).toMatchObject({ units: result.units });
  });
  it("repairs once under distinct metered identities and only returns the reviewed correction", async () => {
    const repaired = units.map((unit) =>
      unit.unitId === "u3"
        ? { ...unit, textZh: "明白，完成后同步项目组。" }
        : unit,
    );
    const execute = vi
      .fn()
      .mockResolvedValueOnce({
        draftId: "model",
        contentType: "DIALOGUE",
        units,
      })
      .mockResolvedValueOnce(fail)
      .mockResolvedValueOnce({
        draftId: "repair",
        contentType: "DIALOGUE",
        units: repaired,
      })
      .mockResolvedValueOnce({ decision: "PASS", issues: [] });
    const result = await new GenerateSceneDraft({ execute }).execute(command);
    expect(result.units).toEqual(repaired);
    expect(execute.mock.calls.map((call) => call[1].commandId)).toEqual([
      "root",
      "root:fidelity-v1:0",
      "root:fidelity-repair-v1",
      "root:fidelity-v1:1",
    ]);
    expect(execute.mock.calls[2]?.[1]).toMatchObject({
      billingOperationId: "root",
      callType: "AUTOMATIC_RETRY",
      fidelityIssues: fail.issues,
      previousUnits: units,
    });
  });
  it("fails after one unsuccessful repair without returning the unchecked draft or looping", async () => {
    const repaired = units.map((unit) => ({
      ...unit,
      textZh: unit.textZh + "嗯",
    }));
    const execute = vi
      .fn()
      .mockResolvedValueOnce({
        draftId: "model",
        contentType: "DIALOGUE",
        units,
      })
      .mockResolvedValueOnce(fail)
      .mockResolvedValueOnce({
        draftId: "repair",
        contentType: "DIALOGUE",
        units: repaired,
      })
      .mockResolvedValueOnce(fail);
    await expect(
      new GenerateSceneDraft({ execute }).execute(command),
    ).rejects.toThrow("failed factual fidelity");
    expect(execute).toHaveBeenCalledTimes(4);
  });
  it("rebuilds once and independently checks it when v2 correction leaves invented details", async () => {
    const initial = [units[0]!, { ...units[1]!, textZh: "王经理，报告今天上午已经寄出。" }] as const;
    const corrected = { ...units[1]!, textZh: "好的，完成后请同步项目组。" };
    const fullDraft = (draftUnits: readonly (typeof units)[number][]) => ({ draftId: "model", contentType: "DIALOGUE", units: draftUnits });
    const execute = vi.fn()
      .mockResolvedValueOnce(fullDraft(initial))
      .mockResolvedValueOnce({ decision: "PASS", issues: [] })
      .mockResolvedValueOnce(fullDraft([initial[1]]))
      .mockResolvedValueOnce({ decision: "PASS", issues: [] })
      .mockResolvedValueOnce(fullDraft([initial[0], corrected]))
      .mockResolvedValueOnce({ decision: "PASS", issues: [] });

    await expect(new GenerateSceneDraft({ execute }).execute({ ...command, draftVersion: 2 }))
      .resolves.toMatchObject({ units: [units[0], corrected] });
    expect(execute.mock.calls[4]?.[1]).toMatchObject({
      commandId: "root:compact-rebuild-v1", billingOperationId: "root",
      callType: "AUTOMATIC_RETRY", compactRebuild: true,
      fidelityIssues: [{ explanationZh: expect.stringContaining("王经理、今天上午") }],
    });
    expect(execute.mock.calls[5]?.[1]).toMatchObject({ commandId: "root:fidelity-v1:compact" });
  });
  it("checks precise future schedules against the answers even when the reviewer misses them", async () => {
    const learner = { ...units[0]!, textZh: "下周还有活动吗？" };
    const invented = { ...units[1]!, textZh: "下周三晚上七点还有一次活动。" };
    const neutral = { ...units[1]!, textZh: "请稍等，我确认一下。" };
    const execute = vi.fn()
      .mockResolvedValueOnce({ draftId: "model", contentType: "DIALOGUE", units: [learner, invented] })
      .mockResolvedValueOnce({ decision: "PASS", issues: [] })
      .mockResolvedValueOnce({ draftId: "repair", contentType: "DIALOGUE", units: [neutral] })
      .mockResolvedValueOnce({ decision: "PASS", issues: [] });
    await expect(new GenerateSceneDraft({ execute }).execute({
      ...command, draftVersion: 2,
      session: { ...command.session, answers: [{ questionId: "q1", answerZh: "我想问下周是否还有活动。" }] },
    })).resolves.toMatchObject({ units: [learner, neutral] });
    expect(execute.mock.calls[2]?.[1]).toMatchObject({
      fidelityIssues: [{ explanationZh: expect.stringContaining("下周三晚上七点") }],
    });
  });
  it("reviews a neutral counterpart turn when the compact draft still invents an answer", async () => {
    const learner = { ...units[0]!, textZh: "我喜欢推理小说。下周还有活动吗？" };
    const counterpart = { ...units[1]!, textZh: "下周三晚上七点还有一次活动。" };
    const initial = { draftId: "model", contentType: "DIALOGUE", units: [learner, counterpart] };
    const pass = { decision: "PASS", issues: [] };
    const execute = vi.fn()
      .mockResolvedValueOnce(initial)
      .mockResolvedValueOnce(pass)
      .mockResolvedValueOnce({ ...initial, units: [counterpart] })
      .mockResolvedValueOnce(pass)
      .mockResolvedValueOnce(initial)
      .mockResolvedValueOnce(pass);
    const result = await new GenerateSceneDraft({ execute }).execute({
      ...command, draftVersion: 2,
      session: { ...command.session, answers: [{ questionId: "q1", answerZh: "我喜欢推理小说，想问下周有没有活动。" }] },
    });
    expect(result.units).toEqual([learner, { ...counterpart, textZh: "请稍等，我确认一下。" }]);
    expect(execute.mock.calls[5]?.[1]).toMatchObject({ units: result.units });
  });
  it("rejects a contradictory PASS with issues instead of trusting the label", async () => {
    const execute = vi
      .fn()
      .mockResolvedValueOnce({
        draftId: "model",
        contentType: "DIALOGUE",
        units,
      })
      .mockResolvedValueOnce({ ...fail, decision: "PASS" });
    await expect(
      new GenerateSceneDraft({ execute }).execute(command),
    ).rejects.toThrow("Inconsistent scene fidelity");
    expect(execute).toHaveBeenCalledTimes(2);
  });
});

describe("scene formation application boundary", () => {
  it("does not promote derived summary claims into confirmed generation facts", async () => {
    const execute = vi.fn().mockResolvedValue(null);
    await expect(
      generationWithIsolatedFidelityPass({ execute }).execute({
        accountId: "account",
        commandId: "command",
        task: "SCENE_DIALOGUE_TURN_V1",
        remainingContentBudget: 10,
        session: {
          operationId: "operation",
          start: {
            kind: "TEMPLATE",
            templateId: "work",
            titleZh: "工作沟通",
            scopeZh: "确认时间",
          },
          contentType: "DIALOGUE",
          answers: [
            {
              questionId: "response",
              questionZh: "对方如何回应时间安排？",
              answerZh: "同意该时间安排",
            },
          ],
          collectedFacts: ["对方已协调好资源"],
          missingNonBlockingFacts: [],
        },
      }),
    ).rejects.toThrow();
    expect(execute.mock.calls[0]?.[1].session.collectedFacts).toEqual([
      "对方如何回应时间安排？：同意该时间安排",
    ]);
    expect(execute.mock.calls[0]?.[1].session.answers[0].answerZh).toBe(
      "同意该时间安排",
    );
  });
  it("owns draft identity so repeated model IDs cannot reopen an old review screen", async () => {
    const provider = {
      execute: vi.fn().mockResolvedValue({
        draftId: "draft-1",
        contentType: "ARTICLE",
        units: [
          {
            unitId: "u1",
            speaker: null,
            textZh: "今天完成了计划。",
            factReferences: [],
          },
          {
            unitId: "u2",
            speaker: null,
            textZh: "我检查了最后的结果。",
            factReferences: [],
          },
          {
            unitId: "u3",
            speaker: null,
            textZh: "明天会开始下一步。",
            factReferences: [],
          },
        ],
      }),
    };
    const base = {
      accountId: "account",
      commandId: "first",
      task: "SCENE_ARTICLE_DRAFT_V1" as const,
      session: {
        operationId: "operation",
        start: { kind: "DIRECT_DESCRIPTION" as const, description: "我的计划" },
        contentType: "ARTICLE" as const,
        answers: [{ questionId: "q1", answerZh: "完成计划" }],
        collectedFacts: ["完成计划"],
        missingNonBlockingFacts: [],
      },
      remainingContentBudget: 10,
    };
    const app = generationWithIsolatedFidelityPass(provider);
    const first = await app.execute(base);
    const retry = await app.execute(base);
    const regenerated = await app.execute({ ...base, commandId: "second" });
    expect(first.draftId).toBe(retry.draftId);
    expect(regenerated.draftId).not.toBe(first.draftId);
  });
  it("splits an oversized article paragraph without changing its text or facts", async () => {
    const sentence = "我计划到北京参加商务会议，抵达后先前往酒店，再核对自己已安排的出差行程。";
    const textZh = sentence.repeat(3);
    const first = { unitId: "u1", speaker: null, textZh, factReferences: ["商务出差"] };
    const provider = { execute: vi.fn().mockResolvedValue({
      draftId: "draft",
      contentType: "ARTICLE",
      units: [first, { ...first, unitId: "u2", textZh: "我会核对行程。" },
        { ...first, unitId: "u3", textZh: "我计划参加会议。" }],
    }) };
    const app = generationWithIsolatedFidelityPass(provider);
    const command = {
      accountId: "account", commandId: "article-bounds", task: "SCENE_ARTICLE_DRAFT_V1" as const,
      session: {
        operationId: "operation",
        start: { kind: "DIRECT_DESCRIPTION" as const, description: "北京出差" },
        contentType: "ARTICLE" as const,
        answers: [{ questionId: "q1", answerZh: "商务出差" }],
        collectedFacts: ["商务出差"], missingNonBlockingFacts: [],
      },
      remainingContentBudget: 4,
    };
    const result = await app.execute(command);
    expect(result.units).toHaveLength(4);
    expect(result.units.slice(0, 2).map((unit) => unit.textZh).join("")).toBe(textZh);
    expect(result.units.slice(0, 2).map((unit) => unit.factReferences)).toEqual([["商务出差"], ["商务出差"]]);
    await expect(app.execute({ ...command, remainingContentBudget: 3 })).rejects.toThrow("too long");
  });
  it("uses the account learning range when choosing the generated scene", async () => {
    const execute = vi.fn().mockResolvedValue({
      draftId: "draft",
      contentType: "DIALOGUE",
      units: [
        {
          unitId: "u1",
          speaker: "USER",
          textZh: "不好意思，我刚才手机没电了。",
          factReferences: ["手机没电"],
        },
        {
          unitId: "u2",
          speaker: "OTHER",
          textZh: "没事，你现在在哪里？",
          factReferences: [],
        },
        {
          unitId: "u3",
          speaker: "USER",
          textZh: "我在苏州街，可能晚点到。",
          factReferences: ["在苏州街"],
        },
      ],
    });
    const read = vi.fn().mockResolvedValue({
      formalityLevel: 3,
      slangEnabled: false,
      basicVocabulary: "CET_6",
      purposeVocabularies: ["IELTS_TOEFL"],
      styleReference: "natural short dialogue",
    });
    await generationWithIsolatedFidelityPass({ execute }, { read }).execute({
      accountId: "account",
      commandId: "command",
      task: "SCENE_DIALOGUE_TURN_V1",
      session: {
        operationId: "operation",
        start: {
          kind: "DIRECT_DESCRIPTION",
          description: "手机没电后联系朋友",
        },
        contentType: "DIALOGUE",
        answers: [{ questionId: "q1", answerZh: "我在苏州街" }],
        collectedFacts: ["手机没电", "在苏州街"],
        missingNonBlockingFacts: [],
      },
      remainingContentBudget: 6,
    });
    expect(read).toHaveBeenCalledWith("account");
    expect(execute).toHaveBeenCalledWith(
      "SCENE_DIALOGUE_TURN_V1",
      expect.objectContaining({
        settings: expect.objectContaining({
          basicVocabulary: "CET_6",
          purposeVocabularies: ["IELTS_TOEFL"],
        }),
      }),
    );
  });

  it("rejects essay-length dialogue turns before they reach the editor", async () => {
    const longTurn = "这是一段不应该被压缩在一个对话框里的长篇总结，".repeat(3);
    const execute = vi.fn().mockResolvedValue({
      draftId: "draft",
      contentType: "DIALOGUE",
      units: [
        { unitId: "u1", speaker: "USER", textZh: longTurn, factReferences: [] },
        {
          unitId: "u2",
          speaker: "OTHER",
          textZh: "你现在在哪里？",
          factReferences: [],
        },
        {
          unitId: "u3",
          speaker: "USER",
          textZh: "我在苏州街。",
          factReferences: [],
        },
      ],
    });
    await expect(
      generationWithIsolatedFidelityPass({ execute }).execute({
        accountId: "account",
        commandId: "command",
        task: "SCENE_DIALOGUE_TURN_V1",
        session: {
          operationId: "operation",
          start: { kind: "DIRECT_DESCRIPTION", description: "手机没电" },
          contentType: "DIALOGUE",
          answers: [{ questionId: "q1", answerZh: "我在苏州街" }],
          collectedFacts: ["手机没电"],
          missingNonBlockingFacts: [],
        },
        remainingContentBudget: 6,
      }),
    ).rejects.toThrow("Scene unit is too long for focused learning");
  });
  it("rejects regeneration that only changes IDs, whitespace or punctuation", async () => {
    const previousUnits = [
      {
        unitId: "u1",
        speaker: null,
        textZh: "今天完成了计划。",
        factReferences: [],
      },
      {
        unitId: "u2",
        speaker: null,
        textZh: "我检查了最后的结果。",
        factReferences: [],
      },
      {
        unitId: "u3",
        speaker: null,
        textZh: "明天会开始下一步。",
        factReferences: [],
      },
    ];
    const execute = vi.fn().mockResolvedValue({
      draftId: "new",
      contentType: "ARTICLE",
      units: previousUnits.map((unit, index) => ({
        ...unit,
        unitId: `new-u${index + 1}`,
        textZh: `${unit.textZh.replace(/。$/u, "")}！ `,
      })),
    });
    const command = {
      accountId: "account",
      commandId: "regenerate",
      task: "SCENE_ARTICLE_DRAFT_V1" as const,
      session: {
        operationId: "operation",
        start: { kind: "DIRECT_DESCRIPTION" as const, description: "我的计划" },
        contentType: "ARTICLE" as const,
        answers: [{ questionId: "q1", answerZh: "完成计划" }],
        collectedFacts: ["完成计划"],
        missingNonBlockingFacts: [],
      },
      remainingContentBudget: 10,
      previousUnits,
    };
    await expect(
      generationWithIsolatedFidelityPass({ execute }).execute(command),
    ).rejects.toThrow("Scene regeneration repeated previous content");
    execute.mockResolvedValue({
      draftId: "new",
      contentType: "ARTICLE",
      units: [
        { ...previousUnits[0], textZh: "计划中的事情今天都做好了。" },
        previousUnits[1],
        previousUnits[2],
      ],
    });
    await expect(
      generationWithIsolatedFidelityPass({ execute }).execute(command),
    ).resolves.toMatchObject({ draftId: expect.stringMatching(/^scene-/u) });
    expect(execute).toHaveBeenLastCalledWith(
      "SCENE_ARTICLE_DRAFT_V1",
      expect.objectContaining({ previousUnits }),
    );
  });
  it("validates up to four differentiated recent recommendations", async () => {
    const execute = vi.fn().mockResolvedValue({
      recommendations: [
        {
          recommendationId: "r1",
          shortTopicZh: "和同事确认计划",
          whyRelevantZh: "最近学习过工作沟通",
          sourceRefs: ["source-1"],
          differentiationKey: "work-plan",
        },
      ],
    });
    const result = await new GenerateSceneRecommendations({ execute }).execute({
      accountId: "account",
      commandId: "command",
      sources: [
        {
          sourceId: "source-1",
          sourceType: "DIARY",
          completedLocalDate: "2026-09-01",
          topicSummaryZh: "工作沟通",
          confirmedTextZh: "今天确认了计划。",
          sceneContextZh: "办公室",
        },
      ],
    });
    expect(result.recommendations).toHaveLength(1);
  });

  it("orders recommendations by newest referenced source regardless of model order", async () => {
    const execute = vi.fn().mockResolvedValue({
      recommendations: [
        {
          recommendationId: "old",
          shortTopicZh: "旧主题",
          whyRelevantZh: "旧",
          sourceRefs: ["old-source"],
          differentiationKey: "old",
        },
        {
          recommendationId: "new",
          shortTopicZh: "新主题",
          whyRelevantZh: "新",
          sourceRefs: ["new-source"],
          differentiationKey: "new",
        },
      ],
    });
    const sources = [
      {
        sourceId: "old-source",
        sourceType: "DIARY" as const,
        completedLocalDate: "2026-08-01",
        topicSummaryZh: "旧",
        confirmedTextZh: "旧内容",
        sceneContextZh: "",
      },
      {
        sourceId: "new-source",
        sourceType: "AI_SCENE" as const,
        completedLocalDate: "2026-09-14",
        topicSummaryZh: "新",
        confirmedTextZh: "新内容",
        sceneContextZh: "",
      },
    ];
    const result = await new GenerateSceneRecommendations({ execute }).execute({
      accountId: "account",
      commandId: "command",
      sources,
    });
    expect(result.recommendations.map((item) => item.recommendationId)).toEqual(
      ["new", "old"],
    );
    expect(execute).toHaveBeenCalledWith(
      "RECENT_SCENE_RECOMMENDATION_V1",
      expect.objectContaining({ sources: [sources[1], sources[0]] }),
    );
  });

  it("requires three confirmed answers before scene generation", async () => {
    const execute = vi.fn().mockResolvedValue({
      action: "GENERATE",
      collectedFacts: ["和朋友见面", "手机没电"],
      missingNonBlockingFacts: [],
    });
    const answers = [
      { questionId: "q1", questionZh: "和谁？", answerZh: "和朋友" },
      { questionId: "q2", questionZh: "发生了什么？", answerZh: "手机没电" },
    ];
    await expect(
      new GetNextSceneQuestion({ execute }).execute({
        accountId: "account",
        commandId: "command",
        operationId: "operation",
        start: { kind: "DIRECT_DESCRIPTION", description: "约朋友见面" },
        contentType: "DIALOGUE",
        confirmedAnswers: answers,
        remainingQuestions: 8,
        remainingContentBudget: 6,
        stepIndex: 2,
      }),
    ).rejects.toThrow("Invalid next-question output");
  });

  it("accepts a complete direct description without questions for a compatible client", async () => {
    const result = { action: "GENERATE", collectedFacts: ["请酒店前台换一间安静的房间"], missingNonBlockingFacts: [] };
    const execute = vi.fn().mockResolvedValue(result);
    const command = {
      accountId: "account", commandId: "command", operationId: "operation",
      start: { kind: "DIRECT_DESCRIPTION" as const, description: "房间太吵，想请酒店前台换一间安静的房间" },
      contentType: "DIALOGUE" as const, confirmedAnswers: [], remainingQuestions: 10,
      remainingContentBudget: 6, stepIndex: 0, allowEarlyGeneration: true as const,
    };
    const next = new GetNextSceneQuestion({ execute });
    await expect(next.execute(command)).resolves.toEqual({ ...result, practiceGoalRef: "description" });
    await expect(next.execute({ ...command, start: { kind: "TEMPLATE", templateId: "travel", titleZh: "旅行", scopeZh: "住宿" } }))
      .rejects.toThrow("Invalid next-question output");
  });

  it("reassesses after the third answer and generates as soon as one concrete moment is sufficient", async () => {
    const execute = vi.fn().mockResolvedValue({
      action: "GENERATE",
      collectedFacts: ["手机没电", "联系朋友", "我在苏州街"],
      missingNonBlockingFacts: ["充电地点的店名"],
    });
    const answers = [
      { questionId: "q1", questionZh: "发生了什么？", answerZh: "手机没电" },
      {
        questionId: "q2",
        questionZh: "你要做什么？",
        answerZh: "联系朋友说会晚到",
      },
      { questionId: "q3", questionZh: "你在哪里？", answerZh: "我在苏州街" },
    ];
    const result = await new GetNextSceneQuestion({ execute }).execute({
      accountId: "account",
      commandId: "command",
      operationId: "operation",
      start: { kind: "DIRECT_DESCRIPTION", description: "赴约时手机没电" },
      contentType: "DIALOGUE",
      confirmedAnswers: answers,
      remainingQuestions: 7,
      remainingContentBudget: 6,
      stepIndex: 3,
    });
    expect(result).toEqual({
      action: "GENERATE",
      collectedFacts: ["手机没电", "联系朋友", "我在苏州街"],
      missingNonBlockingFacts: ["充电地点的店名"],
    });
    expect(execute).toHaveBeenCalledWith(
      "SCENE_NEXT_QUESTION_V1",
      expect.objectContaining({
        minimumQuestions: 3,
        maximumQuestions: 10,
        preferredMaximumQuestions: 3,
        preferredConcreteSceneMoments: 1,
        maximumConcreteSceneMoments: 2,
        missingOutsideChosenMomentIsNonBlocking: true,
      }),
    );
  });

  it("recovers from a false insufficiency decision when ten answers contain a usable concrete scene", async () => {
    const execute = vi
      .fn()
      .mockResolvedValue({ action: "INSUFFICIENT_INFORMATION" });
    const answerTexts = [
      "我们逛完街以后去吃饭",
      "在一家西式小酒馆",
      "和朋友一起",
      "我很开心，也比较放松",
      "我终于没有被蚊子咬",
      "吃饭时会先点饮料",
      "我想喝果汁",
      "不知道店名，但我知道位置",
      "就是普通朋友聚餐",
      "只需要围绕吃饭生成一段短对话",
    ];
    const result = await new GetNextSceneQuestion({ execute }).execute({
      accountId: "account",
      commandId: "command",
      operationId: "operation",
      start: { kind: "DIRECT_DESCRIPTION", description: "和朋友逛街吃饭" },
      contentType: "DIALOGUE",
      confirmedAnswers: answerTexts.map((answerZh, index) => ({
        questionId: `q${index + 1}`,
        questionZh: `问题${index + 1}`,
        answerZh,
      })),
      remainingQuestions: 0,
      remainingContentBudget: 6,
      stepIndex: 10,
    });
    expect(result.action).toBe("GENERATE");
    if (result.action === "GENERATE") {
      expect(result.collectedFacts).toContain("和朋友逛街吃饭");
      expect(result.collectedFacts).toContain("在一家西式小酒馆");
      expect(result.collectedFacts).toContain("只需要围绕吃饭生成一段短对话");
    }
  });

  it("rejects an eleventh question and returns explicit insufficiency after ten answers", async () => {
    const execute = vi
      .fn()
      .mockResolvedValueOnce({
        action: "ASK",
        questionId: "q11",
        questionZh: "更多？",
        options: [],
      })
      .mockResolvedValueOnce({ action: "INSUFFICIENT_INFORMATION" });
    const app = new GetNextSceneQuestion({ execute });
    const answers = Array.from({ length: 10 }, (_, index) => ({
      questionId: `q${index + 1}`,
      questionZh: `问题${index + 1}`,
      answerZh: "回答",
    }));
    const base = {
      accountId: "account",
      commandId: "command",
      operationId: "operation",
      start: { kind: "DIRECT_DESCRIPTION" as const, description: "练习沟通" },
      contentType: "DIALOGUE" as const,
      confirmedAnswers: answers,
      remainingQuestions: 0,
      remainingContentBudget: 10,
      stepIndex: 10,
    };
    await expect(app.execute(base)).rejects.toThrow(
      "Invalid next-question output",
    );
    await expect(app.execute(base)).resolves.toEqual({
      action: "INSUFFICIENT_INFORMATION",
    });
  });

  it("does not expose recommendation history to questioning or draft generation", async () => {
    const execute = vi
      .fn()
      .mockResolvedValueOnce({
        action: "ASK",
        questionId: "q1",
        questionZh: "你希望讨论哪一件具体事情？",
        options: [],
      })
      .mockResolvedValueOnce({
        draftId: "draft",
        contentType: "ARTICLE",
        units: [
          {
            unitId: "u1",
            speaker: null,
            textZh: "第一句。",
            factReferences: ["具体事情"],
          },
          {
            unitId: "u2",
            speaker: null,
            textZh: "第二句。",
            factReferences: ["具体事情"],
          },
          {
            unitId: "u3",
            speaker: null,
            textZh: "第三句。",
            factReferences: ["具体事情"],
          },
        ],
      });
    const start = {
      kind: "RECOMMENDATION" as const,
      recommendationId: "r1",
      shortTopicZh: "确认项目进度",
      whyRelevantZh: "来自旧对话",
      sourceRefs: ["secret-source"],
    };
    await new GetNextSceneQuestion({ execute }).execute({
      accountId: "a",
      commandId: "c1",
      operationId: "o",
      start,
      contentType: "ARTICLE",
      confirmedAnswers: [],
      remainingQuestions: 10,
      remainingContentBudget: 10,
      stepIndex: 0,
    });
    await generationWithIsolatedFidelityPass({ execute }).execute({
      accountId: "a",
      commandId: "c2",
      task: "SCENE_ARTICLE_DRAFT_V1",
      session: {
        operationId: "o",
        start,
        contentType: "ARTICLE",
        answers: [
          { questionId: "q1", questionZh: "具体事情？", answerZh: "具体事情" },
        ],
        collectedFacts: ["具体事情"],
        missingNonBlockingFacts: [],
      },
      remainingContentBudget: 10,
    });
    for (const call of execute.mock.calls) {
      const serialized = JSON.stringify(call[1]);
      expect(serialized).not.toContain("来自旧对话");
      expect(serialized).not.toContain("secret-source");
    }
  });

  it("omits duplicate choices and model-supplied custom input", async () => {
    const app = new GetNextSceneQuestion({ execute: async () => ({
      action: "ASK", questionId: "goal", questionZh: "你想练哪种表达？",
      options: [" 办理入住 ", "办理入住！", "", "其他（请填写）", "请前台换房", "问退房时间"],
    }) });
    await expect(app.execute({
      accountId: "a", commandId: "c", operationId: "o",
      start: { kind: "TEMPLATE", templateId: "hotel", titleZh: "住酒店", scopeZh: "住宿" },
      contentType: "DIALOGUE", confirmedAnswers: [],
      remainingQuestions: 10, remainingContentBudget: 10, stepIndex: 0,
    })).resolves.toMatchObject({ options: ["办理入住", "请前台换房", "问退房时间"] });
  });

  it("rejects an exactly repeated question", async () => {
    const app = new GetNextSceneQuestion({
      execute: vi.fn().mockResolvedValue({
        action: "ASK",
        questionId: "new-id",
        questionZh: "在什么场景下？",
        options: [],
      }),
    });
    await expect(
      app.execute({
        accountId: "a",
        commandId: "c",
        operationId: "o",
        start: {
          kind: "TEMPLATE",
          templateId: "work",
          titleZh: "工作沟通",
          scopeZh: "沟通",
        },
        contentType: "DIALOGUE",
        confirmedAnswers: [
          {
            questionId: "old-id",
            questionZh: "在什么场景下?",
            answerZh: "办公室",
          },
        ],
        remainingQuestions: 9,
        remainingContentBudget: 10,
        stepIndex: 1,
      }),
    ).rejects.toThrow("Invalid next-question output");
  });

  it("advances a confirmed goal when the next question repeats an optional detail", async () => {
    const question = { action: "ASK", questionId: "name-again", questionZh: "邻居的名字是？（例如：李薇）", options: [] };
    const app = new GetNextSceneQuestion({ execute: vi.fn().mockResolvedValue(question) });
    const answer = "我想记录第一次见邻居。我邀请她周六一起去二手书市，但我自己周日上午有钢琴课。";
    const command = {
      accountId: "a", commandId: "c", operationId: "o",
      start: { kind: "TEMPLATE" as const, templateId: "social", titleZh: "社交", scopeZh: "见面、闲聊、邀请" },
      contentType: "ARTICLE" as const,
      confirmedAnswers: [
        { questionId: "goal", questionZh: "你想记录什么？", answerZh: answer },
        { questionId: "name", questionZh: "邻居的名字是？", answerZh: "不知道" },
      ],
      remainingQuestions: 8, remainingContentBudget: 6, stepIndex: 2,
      allowEarlyGeneration: true as const, practiceGoalRef: "answer:goal",
    };
    await expect(app.execute(command)).resolves.toEqual({
      action: "GENERATE", collectedFacts: [answer], missingNonBlockingFacts: [],
      practiceGoalRef: "answer:goal",
    });
    await expect(app.execute({
      ...command, practiceGoalRef: undefined,
      confirmedAnswers: [{ ...command.confirmedAnswers[0]!, answerZh: "不确定" }, command.confirmedAnswers[1]!],
    })).resolves.toEqual({
      action: "ASK", questionId: "clarify-scene-2", questionZh: "这段内容里，你最想写清楚哪一件事？",
      options: [],
    });
  });

  it("enforces article/dialogue shape and bounded edit reasons", async () => {
    const provider = {
      execute: vi.fn().mockResolvedValue({
        draftId: "draft",
        contentType: "ARTICLE",
        units: [
          {
            unitId: "u1",
            speaker: null,
            textZh: "一段文字。",
            factReferences: ["事实"],
          },
          {
            unitId: "u2",
            speaker: null,
            textZh: "第二句。",
            factReferences: ["事实"],
          },
          {
            unitId: "u3",
            speaker: null,
            textZh: "第三句。",
            factReferences: ["事实"],
          },
        ],
      }),
    };
    await expect(
      generationWithIsolatedFidelityPass(provider).execute({
        accountId: "account",
        commandId: "command",
        task: "SCENE_ARTICLE_DRAFT_V1",
        session: {
          operationId: "operation",
          start: { kind: "DIRECT_DESCRIPTION", description: "写文章" },
          contentType: "ARTICLE",
          answers: [{ questionId: "q1", answerZh: "回答" }],
          collectedFacts: ["事实"],
          missingNonBlockingFacts: [],
        },
        remainingContentBudget: 10,
      }),
    ).resolves.toMatchObject({ contentType: "ARTICLE" });

    const reviewProvider = {
      execute: vi.fn().mockResolvedValue({
        decision: "NEEDS_USER_EDIT",
        issues: [
          {
            unitId: "u1",
            startOffset: 0,
            endOffset: 1,
            reason: "STYLE",
            explanationZh: "问题",
          },
        ],
      }),
    };
    await expect(
      new ReviewSceneEdit(reviewProvider).execute({
        accountId: "account",
        commandId: "command",
        contentType: "ARTICLE",
        changedUnitIds: ["u1"],
        originalUnits: [
          { unitId: "u1", speaker: null, textZh: "原文", factReferences: [] },
        ],
        editedUnits: [
          { unitId: "u1", speaker: null, textZh: "修改", factReferences: [] },
        ],
      }),
    ).rejects.toThrow("Invalid scene edit review output");
  });
});
