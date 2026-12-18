import { createHash } from "node:crypto";
import {
  BadGatewayException,
  BadRequestException,
  Body,
  Controller,
  Header,
  Headers,
  HttpCode,
  Inject,
  Post,
  UnauthorizedException,
  UnprocessableEntityException,
} from "@nestjs/common";
import type { CheckContentSafety } from "@reallanguage/backend-modules/safety";
import {
  translationInsightRequestSchema,
  type TranslationInsightInput,
} from "@reallanguage/contracts";
import {
  InvalidTranslationInsightError,
  validateInsight,
  validTerm,
} from "../translation-insight.js";
import {
  AUTHENTICATE_ACCESS_TOKEN,
  type AccessTokenAuthenticator,
} from "./initial-settings.controller.js";
import { CHECK_CONTENT_SAFETY_APPLICATION } from "./safety-check.controller.js";

export const GENERATE_TRANSLATION_INSIGHT = Symbol(
  "GENERATE_TRANSLATION_INSIGHT",
);
export type TranslationInsightApplication = (
  accountId: string,
  commandId: string,
  input: TranslationInsightInput,
) => Promise<unknown>;

@Controller("knowledge")
export class TranslationInsightController {
  public constructor(
    @Inject(AUTHENTICATE_ACCESS_TOKEN)
    private readonly auth: AccessTokenAuthenticator,
    @Inject(CHECK_CONTENT_SAFETY_APPLICATION)
    private readonly safety: Pick<CheckContentSafety, "execute">,
    @Inject(GENERATE_TRANSLATION_INSIGHT)
    private readonly generate: TranslationInsightApplication,
  ) {}

  @Post("translation-insight")
  @HttpCode(200)
  @Header("Cache-Control", "no-store")
  public async explain(
    @Body() body: unknown,
    @Headers("authorization") authorization: string | undefined,
    @Headers("x-request-id") requestId: string,
  ) {
    const token = authorization?.startsWith("Bearer ")
      ? authorization.slice(7).trim()
      : "";
    const accountId = token && (await this.auth.authenticate(token));
    if (!accountId) throw new UnauthorizedException();
    const parsed = translationInsightRequestSchema.safeParse(body);
    if (!parsed.success || !validTerm(parsed.data))
      throw new BadRequestException();
    const { commandId, ...input } = parsed.data;
    // Tapping multiple terms in the same pair can reuse its account-scoped
    // safety check. The explanation itself has a separate replay identity.
    const pair = [input.textEn, input.textZh];
    const check = await this.safety.execute({
      accountId,
      commandId:
        "ti-safe-" +
        createHash("sha256").update(JSON.stringify(pair)).digest("hex"),
      sourceType: "DIARY",
      contentShape: "ARTICLE",
      text: pair.join("\n"),
    });
    if (check.status === "BLOCKED")
      throw new UnprocessableEntityException({
        error: {
          code: "CONTENT_BLOCKED",
          message: "这段内容无法用于生成学习材料。",
          requestId,
          retryable: false,
          details: { safetyCaseId: check.safetyCaseId },
        },
      });
    const key = "ti-" + createHash("sha256").update(commandId).digest("hex");
    try {
      return validateInsight(input, await this.generate(accountId, key, input));
    } catch (error) {
      if (!(error instanceof InvalidTranslationInsightError)) throw error;
      const failure = new BadGatewayException({
        error: {
          code: "AI_OUTPUT_BUSINESS_INVALID",
          message: "暂时无法生成讲解，请重试。",
          retryable: true,
          requestId,
          details: {},
        },
      });
      // The exception filter logs .message but sends only the response above.
      failure.message = `Translation insight rejected (${input.kind}/${error.reason})`;
      throw failure;
    }
  }
}
