import { X509Certificate } from "node:crypto";
import {
  createLocalJWKSet,
  decodeJwt,
  decodeProtectedHeader,
  errors,
  jwtVerify,
  type JSONWebKeySet,
  type JWTPayload,
} from "jose";
import type { BotRunnerLogger, BotRunnerOptions } from "../botRunner.js";
import { certificateKey, veloquixAuthority } from "./signingCertificate.js";

const defaultAuthority = "https://auth.veloquix.com/";
const alternateAuthority = "https://auth.live.veloquix.com/";
const accountIdClaim = "AccountId";
const applicationIdClaim = "ApplicationId";
const clockSkewSeconds = 300;
const minimumKeyRefreshIntervalMilliseconds = 30_000;
const keyFetchTimeoutMilliseconds = 10_000;
const verifyOptions = { algorithms: ["RS256"], clockTolerance: clockSkewSeconds, requiredClaims: ["exp"] };

/** Who a verified webhook call is for. */
export interface Caller {
  accountId: string;
  applicationId: string;
}

/** Fetches the signing keys from a URL as JSON text. */
export type FetchKeys = (url: URL) => Promise<string>;

type KeySet = ReturnType<typeof createLocalJWKSet>;

/**
 * Checks that a webhook call really comes from BotRunner and is meant for this bot: a signed, unexpired
 * bearer token from the expected issuer whose account and application ids are accepted.
 */
export class TokenValidator {
  readonly #options: BotRunnerOptions;
  readonly #logger: BotRunnerLogger;
  readonly #fetchKeys: FetchKeys;
  readonly #keysUrl: URL;
  readonly #issuers: string[];
  readonly #certificateAuthority: X509Certificate | undefined;
  #keys: KeySet | undefined;
  #keysFetched = 0;
  #fetching: Promise<KeySet> | undefined;

  constructor(
    options: BotRunnerOptions,
    logger: BotRunnerLogger,
    fetchKeys: FetchKeys = fetchKeysOverHttp,
    certificateAuthority: string = veloquixAuthority,
  ) {
    this.#options = options;
    this.#logger = logger;
    this.#fetchKeys = fetchKeys;

    const authority = (options.authority ?? defaultAuthority).replace(/\/+$/, "") + "/";
    this.#keysUrl = new URL(".well-known/jwks", authority);

    // The default issuer is known by two names; any other authority only trusts itself.
    const isVeloquix = authority === defaultAuthority || authority === alternateAuthority;
    const issuers = isVeloquix ? [defaultAuthority, alternateAuthority] : [authority];
    this.#issuers = issuers.flatMap((issuer) => [issuer, issuer.replace(/\/+$/, "")]);
    this.#certificateAuthority = isVeloquix ? new X509Certificate(certificateAuthority) : undefined;
  }

  /** Returns who the call is for, or `undefined` when it must be refused. */
  async validate(authorizationHeader: string | null | undefined): Promise<Caller | undefined> {
    const token = readBearer(authorizationHeader);
    if (token === undefined) {
      this.#logger.warn("BotRunner webhook refused: no bearer token on the request.");
      return undefined;
    }

    let claims: JWTPayload;
    try {
      claims = await this.verify(token);
    } catch (error) {
      if (error instanceof errors.JOSEError) {
        this.#logger.warn(`BotRunner webhook refused: ${error.message}`);
      } else {
        this.#logger.warn("BotRunner webhook refused: the token could not be checked.", error);
      }

      return undefined;
    }

    const accountId = claim(claims, accountIdClaim);
    const applicationId = claim(claims, applicationIdClaim);
    if (accountId === undefined || applicationId === undefined || !this.accepts(accountId, applicationId)) {
      this.#logger.warn(
        `BotRunner webhook refused: the call is for account '${accountId}', application '${applicationId}', which this bot does not serve.`,
      );
      return undefined;
    }

    return { accountId, applicationId };
  }

  private async verify(token: string): Promise<JWTPayload> {
    const { iss } = decodeJwt(token);
    const carried =
      this.#certificateAuthority &&
      certificateKey(decodeProtectedHeader(token).x5c, iss, this.#certificateAuthority);
    if (carried) {
      const { payload } = await jwtVerify(token, carried, verifyOptions);
      return payload;
    }

    // The published keys only speak for the authority they came from.
    if (iss === undefined || !this.#issuers.includes(iss)) {
      throw new errors.JWTClaimValidationFailed("the token's issuer is not trusted", {}, "iss", "check_failed");
    }

    try {
      return await this.verifyWith(token, await this.keys(false));
    } catch (error) {
      if (!(error instanceof errors.JWKSNoMatchingKey)) {
        throw error;
      }

      // The signing key may have been rotated since the keys were fetched.
      return await this.verifyWith(token, await this.keys(true));
    }
  }

  private async verifyWith(token: string, keys: KeySet): Promise<JWTPayload> {
    const { payload } = await jwtVerify(token, keys, verifyOptions);
    return payload;
  }

  private async keys(refresh: boolean): Promise<KeySet> {
    const cached = this.#keys;
    if (cached && !(refresh && Date.now() - this.#keysFetched > minimumKeyRefreshIntervalMilliseconds)) {
      return cached;
    }

    // Calls that arrive while a fetch is under way share it.
    this.#fetching ??= this.fetchKeySet().finally(() => {
      this.#fetching = undefined;
    });
    return this.#fetching;
  }

  private async fetchKeySet(): Promise<KeySet> {
    const json = await this.#fetchKeys(this.#keysUrl);
    const keys = createLocalJWKSet(JSON.parse(json) as JSONWebKeySet);
    this.#keys = keys;
    this.#keysFetched = Date.now();
    return keys;
  }

  private accepts(accountId: string, applicationId: string): boolean {
    const options = this.#options;
    return options.authorize
      ? options.authorize(accountId, applicationId)
      : sameText(options.accountId, accountId) && sameText(options.applicationId, applicationId);
  }
}

async function fetchKeysOverHttp(url: URL): Promise<string> {
  const response = await fetch(url, { signal: AbortSignal.timeout(keyFetchTimeoutMilliseconds) });
  if (!response.ok) {
    throw new Error(`The signing keys could not be fetched: ${response.status} ${response.statusText}.`);
  }

  return response.text();
}

function readBearer(authorizationHeader: string | null | undefined): string | undefined {
  const parts = (authorizationHeader ?? "").split(" ").filter((part) => part !== "");
  const [scheme, token] = parts;
  return parts.length === 2 && scheme?.toLowerCase() === "bearer" ? token : undefined;
}

function claim(claims: JWTPayload, name: string): string | undefined {
  const value = claims[name];
  const text = typeof value === "string" || typeof value === "number" ? String(value) : "";
  return text.trim() === "" ? undefined : text;
}

function sameText(expected: string | undefined, actual: string): boolean {
  return expected !== undefined && expected.toUpperCase() === actual.toUpperCase();
}
