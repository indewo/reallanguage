import { createCipheriv, createDecipheriv, createHash, createHmac, randomBytes, randomUUID } from "node:crypto";
import { mkdir, readFile, writeFile, unlink, rm, readdir, rename } from "node:fs/promises";
import { join } from "node:path";
import { measureSentenceWav } from "./synthesized-sentence-audio.js";

// Existing clients require a positive date. Account deletion, not the temporary TTL,
// governs the lifetime of these settled examples.
const retainedUntil = Date.UTC(9999, 11, 31);

/** Private, account-scoped cache; HTTP callers must authenticate before passing accountId. */
export class SentenceAudioStore {
  constructor(private readonly root: string, private readonly key: Buffer, private readonly now = () => Date.now()) {
    if (key.length !== 32) throw new Error("Sentence audio encryption requires a 32-byte key");
  }
  private folder(accountId: string) {
    if (!accountId.trim()) throw new Error("Missing audio owner");
    return join(this.root, createHash("sha256").update(accountId).digest("hex"));
  }
  private ownerKey(accountId: string) { return createHash("sha256").update(accountId).digest("hex"); }
  private decode(stored: Buffer, ownerKey: string, objectRef: string) {
    if (stored.length < 28) throw new Error("Invalid encrypted sentence audio");
    const cipher = createDecipheriv("aes-256-gcm", this.key, stored.subarray(0, 12));
    cipher.setAAD(Buffer.from(`${ownerKey}:${objectRef}`));
    cipher.setAuthTag(stored.subarray(12, 28));
    const payload = JSON.parse(Buffer.concat([cipher.update(stored.subarray(28)), cipher.final()]).toString("utf8")) as { accountId: string; expiresAtMs: number; wav: string };
    if (typeof payload.accountId !== "string" || this.ownerKey(payload.accountId) !== ownerKey) throw new Error("Sentence audio owner mismatch");
    return payload;
  }
  private path(accountId: string, objectRef: string) {
    if (!/^tts_[0-9a-f-]{36}$/u.test(objectRef)) throw new Error("Invalid sentence audio reference");
    return join(this.folder(accountId), `${objectRef}.bin`);
  }
  async put(accountId: string, bytes: Buffer, retentionMs: number) {
    if (!Number.isSafeInteger(retentionMs) || retentionMs <= 0 || retentionMs > 86_400_000 || bytes.length > 16 * 1024 * 1024) {
      throw new Error("Invalid sentence audio retention or size");
    }
    return this.write(accountId, bytes, `tts_${randomUUID()}`, this.now() + retentionMs);
  }
  private savedRef(accountId: string, variant: string) {
    const digest = createHmac("sha256", this.key).update(JSON.stringify(["speech-v1", accountId, variant])).digest("hex");
    // UUIDv8 distinguishes saved examples from random v4 temporary files.
    return `tts_${digest.slice(0,8)}-${digest.slice(8,12)}-8${digest.slice(13,16)}-8${digest.slice(17,20)}-${digest.slice(20,32)}`;
  }
  async findSaved(accountId: string, variant: string) {
    const audioObjectRef = this.savedRef(accountId, variant);
    const bytes = await this.get(accountId, audioObjectRef);
    return bytes && { audioObjectRef, durationMs: measureSentenceWav(bytes), expiresAtMs: retainedUntil };
  }
  async retain(accountId: string, variant: string, reference: string) {
    const bytes = await this.get(accountId, reference);
    if (!bytes) return null;
    return this.write(accountId, bytes, this.savedRef(accountId, variant), retainedUntil);
  }
  private async write(accountId: string, bytes: Buffer, objectRef: string, expiresAtMs: number) {
    const durationMs = measureSentenceWav(bytes);
    const iv = randomBytes(12);
    const cipher = createCipheriv("aes-256-gcm", this.key, iv);
    cipher.setAAD(Buffer.from(`${this.ownerKey(accountId)}:${objectRef}`));
    const payload = Buffer.from(JSON.stringify({ accountId, expiresAtMs, wav: bytes.toString("base64") }));
    const encrypted = Buffer.concat([cipher.update(payload), cipher.final()]);
    await mkdir(this.folder(accountId), { recursive: true, mode: 0o700 });
    const target = this.path(accountId, objectRef);
    const pending = target + "." + randomUUID() + ".tmp";
    try {
      await writeFile(pending, Buffer.concat([iv, cipher.getAuthTag(), encrypted]), { flag: "wx", mode: 0o600 });
      await rename(pending, target);
    } finally { await rm(pending, { force: true }); }
    return { audioObjectRef: objectRef, durationMs, expiresAtMs };
  }
  async get(accountId: string, objectRef: string): Promise<Buffer | null> {
    const path = this.path(accountId, objectRef);
    let stored: Buffer;
    try { stored = await readFile(path); }
    catch (error) { if ((error as NodeJS.ErrnoException).code === "ENOENT") return null; throw error; }
    const payload = this.decode(stored, this.ownerKey(accountId), objectRef);
    if (!Number.isFinite(payload.expiresAtMs) || payload.expiresAtMs <= this.now()) { await unlink(path); return null; }
    const bytes = Buffer.from(payload.wav, "base64");
    measureSentenceWav(bytes);
    return bytes;
  }
  async deleteAccount(accountId: string) { await rm(this.folder(accountId), { recursive: true, force: true }); }
  async purgeExpired(isOwnerActive?: (accountId: string) => Promise<boolean>) {
    let owners;
    try { owners = await readdir(this.root, { withFileTypes: true }); }
    catch (error) { if ((error as NodeJS.ErrnoException).code === "ENOENT") return; throw error; }
    for (const owner of owners) {
      if (!owner.isDirectory() || !/^[0-9a-f]{64}$/u.test(owner.name)) continue;
      const folder = join(this.root, owner.name);
      let verified = false;
      for (const file of await readdir(folder, { withFileTypes: true })) {
        if (!file.isFile() || !/^tts_[0-9a-f-]{36}\.bin$/u.test(file.name)) continue;
        const path = join(folder, file.name);
        // Only one owner check per folder. Avoid loading every long-lived WAV on each sweep.
        if (/^tts_[0-9a-f]{8}-[0-9a-f]{4}-8/u.test(file.name) && (verified || !isOwnerActive)) continue;
        try {
          const payload = this.decode(await readFile(path), owner.name, file.name.slice(0, -4));
          if (!verified && isOwnerActive) {
            if (!(await isOwnerActive(payload.accountId))) {
              await this.deleteAccount(payload.accountId);
              break;
            }
            verified = true;
          }
          if (!Number.isFinite(payload.expiresAtMs) || payload.expiresAtMs <= this.now()) await unlink(path);
        } catch (error) { if ((error as NodeJS.ErrnoException).code !== "ENOENT") throw error; }
      }
    }
  }
}
