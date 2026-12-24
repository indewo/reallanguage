import { sql } from "kysely";
import type { Migration } from "kysely/migration";

export const vocabularyCardsMigration: Migration = {
  async up(db) {
    await sql`create table ai.vocabulary_cards (
      cache_key text primary key, payload bytea not null, key_version integer not null
    )`.execute(db);
    await sql`create table ai.vocabulary_card_access (
      user_id uuid not null references identity.accounts(account_id) on delete cascade,
      command_id uuid not null, cache_key text not null references ai.vocabulary_cards(cache_key),
      primary key(user_id,command_id)
    )`.execute(db);
  },
  async down(db) {
    await sql`drop table ai.vocabulary_card_access`.execute(db);
    await sql`drop table ai.vocabulary_cards`.execute(db);
  },
};
