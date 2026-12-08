import { Buffer } from "node:buffer";
import { createDecipheriv } from "node:crypto";
import { BotRunnerError } from "../errors.js";

const keySize = 32;
const nonceSize = 12;
const tagSize = 16;
const base64Pattern = /^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?$/;

/**
 * Opens a secret value BotRunner sealed for one conversation: AES-256-GCM, laid out as base64 of
 * nonce (12 bytes) + ciphertext + tag (16 bytes), bound to the secret's name.
 */
export function openSecret(key: string | undefined, name: string, sealedValue: string | undefined): string {
  try {
    const keyBytes = fromBase64(key);
    const sealedBytes = fromBase64(sealedValue);
    if (keyBytes.length !== keySize || sealedBytes.length < nonceSize + tagSize) {
      throw new Error("Unexpected key or value length.");
    }

    const tagStart = sealedBytes.length - tagSize;
    const decipher = createDecipheriv("aes-256-gcm", keyBytes, sealedBytes.subarray(0, nonceSize), {
      authTagLength: tagSize,
    });
    decipher.setAAD(Buffer.from(name, "utf8"));
    decipher.setAuthTag(sealedBytes.subarray(tagStart));

    return Buffer.concat([decipher.update(sealedBytes.subarray(nonceSize, tagStart)), decipher.final()]).toString("utf8");
  } catch (error) {
    throw new BotRunnerError(`The secret '${name}' could not be read.`, { cause: error });
  }
}

function fromBase64(text: string | undefined): Buffer {
  const trimmed = (text ?? "").trim();
  if (!base64Pattern.test(trimmed)) {
    throw new Error("Not base64.");
  }

  return Buffer.from(trimmed, "base64");
}
