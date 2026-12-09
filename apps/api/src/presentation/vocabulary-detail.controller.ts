import {
  BadGatewayException,
  BadRequestException,
  Body,
  Controller,
  Headers,
  HttpCode,
  Inject,
  Post,
  UnauthorizedException,
} from "@nestjs/common";
import { vocabularyDetailRequestSchema } from "@reallanguage/contracts";
import {
  InvalidVocabularyDetailError,
  validateVocabularyDetail,
  type VocabularyDetailInput,
} from "../vocabulary-detail.js";
import {
  AUTHENTICATE_ACCESS_TOKEN,
  type AccessTokenAuthenticator,
} from "./initial-settings.controller.js";

export const GENERATE_VOCABULARY_DETAIL = Symbol("GENERATE_VOCABULARY_DETAIL");

export type VocabularyDetailApplication = (
  accountId: string,
  commandId: string,
  input: VocabularyDetailInput,
) => Promise<unknown>;

@Controller("knowledge")
export class VocabularyDetailController {
  public constructor(
    @Inject(AUTHENTICATE_ACCESS_TOKEN)
    private readonly accessTokens: AccessTokenAuthenticator,
    @Inject(GENERATE_VOCABULARY_DETAIL)
    private readonly generate: VocabularyDetailApplication,
  ) {}

  @Post("vocabulary-detail")
  @HttpCode(200)
  public async render(
    @Body() body: unknown,
    @Headers("authorization") authorization: string | undefined,
    @Headers("x-request-id") requestId: string,
  ) {
    const token = authorization?.startsWith("Bearer ")
      ? authorization.slice(7).trim()
      : "";
    const accountId = token && (await this.accessTokens.authenticate(token));
    if (!accountId) throw new UnauthorizedException();
    const parsed = vocabularyDetailRequestSchema.safeParse(body);
    if (!parsed.success) throw new BadRequestException();
    const { commandId, ...input } = parsed.data;
    try {
      return validateVocabularyDetail(
        input,
        await this.generate(accountId, commandId, input),
      );
    } catch (error) {
      if (!(error instanceof InvalidVocabularyDetailError)) throw error;
      throw new BadGatewayException({
        error: {
          code: "AI_OUTPUT_BUSINESS_INVALID",
          message: "暂时无法整理这个词的讲解。",
          retryable: false,
          requestId,
          details: {},
        },
      });
    }
  }
}
