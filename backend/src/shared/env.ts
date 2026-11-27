function required(name: string): string {
  const value = process.env[name];
  if (!value) throw new Error(`Missing environment variable ${name}`);
  return value;
}

function positiveInteger(name: string, fallback: number): number {
  const value = Number(process.env[name]);
  return Number.isInteger(value) && value > 0 ? value : fallback;
}

export const env = {
  get jwtSecret(): Uint8Array {
    return new TextEncoder().encode(required("JWT_SECRET"));
  },
  get accessTokenTtlSeconds(): number {
    return Number(process.env.ACCESS_TOKEN_TTL_SECONDS ?? 300);
  },
  get refreshTokenTtlDays(): number {
    return Number(process.env.REFRESH_TOKEN_TTL_DAYS ?? 30);
  },
  get loginMaxFailedAttempts(): number {
    return positiveInteger("LOGIN_MAX_FAILED_ATTEMPTS", 5);
  },
  get loginLockoutSeconds(): number {
    return positiveInteger("LOGIN_LOCKOUT_SECONDS", 900);
  },
  get uploadDir(): string {
    return process.env.UPLOAD_DIR ?? "uploads";
  },
};
