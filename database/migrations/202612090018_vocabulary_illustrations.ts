import { sql } from "kysely";
import type { Migration } from "kysely/migration";

export const vocabularyIllustrationsMigration: Migration = {
  async up(database) {
    await sql`create table ai.vocabulary_illustrations (
      cache_key text primary key check (length(cache_key) = 64),
      claim_token uuid,
      claim_until timestamptz,
      claim_account_id uuid,
      claim_command_id uuid,
      result_ciphertext bytea,
      key_version integer,
      check (
        (claim_token is not null and claim_until is not null and claim_account_id is not null and claim_command_id is not null
          and result_ciphertext is null and key_version is null)
        or
        (claim_token is null and claim_until is null and claim_account_id is null and claim_command_id is null
          and result_ciphertext is not null and key_version is not null)
      )
    )`.execute(database);
  },
  async down(database) {
    await sql`drop table ai.vocabulary_illustrations`.execute(database);
  },
};
