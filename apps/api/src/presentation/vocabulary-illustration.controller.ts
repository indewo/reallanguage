import { BadRequestException, Body, Controller, Headers, HttpCode, Inject, Post, UnauthorizedException } from "@nestjs/common";
import type { GenerateVocabularyIllustration } from "../production/vocabulary-illustration.js";
import { AUTHENTICATE_ACCESS_TOKEN, type AccessTokenAuthenticator } from "./initial-settings.controller.js";

export const VOCABULARY_ILLUSTRATION_APPLICATION = Symbol("VOCABULARY_ILLUSTRATION_APPLICATION");

@Controller("vocabulary/word-detail")
export class VocabularyIllustrationController {
  constructor(
    @Inject(AUTHENTICATE_ACCESS_TOKEN) private readonly accessTokens: AccessTokenAuthenticator,
    @Inject(VOCABULARY_ILLUSTRATION_APPLICATION) private readonly application: Pick<GenerateVocabularyIllustration, "execute">,
  ) {}

  @Post("image")
  @HttpCode(200)
  async getOrGenerate(@Body() body: unknown, @Headers("authorization") authorization: string | undefined) {
    const bearer = authorization?.startsWith("Bearer ") ? authorization.slice(7).trim() : "";
    const accountId = bearer ? await this.accessTokens.authenticate(bearer) : null;
    if (!accountId) throw new UnauthorizedException();
    const request = body as { detailCommandId?: unknown } | undefined;
    const detailCommandId = request?.detailCommandId;
    if (!request || Object.keys(request).length !== 1 || typeof detailCommandId !== "string" ||
        !/^[a-f0-9]{8}-[a-f0-9]{4}-[1-8][a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/iu.test(detailCommandId)) {
      throw new BadRequestException();
    }
    return this.application.execute(accountId, detailCommandId);
  }
}
