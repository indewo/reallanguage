import { sql } from "kysely";
import type { Migration } from "kysely/migration";

export const vocabularyIllustrationAliasesMigration: Migration = {
  async up(database) {
    await sql`create table ai.vocabulary_illustration_aliases (
      alias_key text primary key check (length(alias_key) = 64),
      cache_key text not null check (length(cache_key) = 64)
    )`.execute(database);
  },
  async down(database) {
    await sql`drop table ai.vocabulary_illustration_aliases`.execute(database);
  },
};
