import bcrypt from "bcryptjs";
import { prisma } from "@/shared/db";
import { env } from "@/shared/env";
import { AppError } from "@/shared/errors";
import { hashToken, newRefreshToken, signAccessToken, type Role } from "./tokens";

type SessionUser = { id: string; username: string; displayName: string; role: Role };

const dummyHash = bcrypt.hashSync("unused-password", 10);

function refreshExpiry(): Date {
  return new Date(Date.now() + env.refreshTokenTtlDays * 24 * 60 * 60 * 1000);
}

function tooManyAttempts(lockedUntil: Date, now: Date): AppError {
  const seconds = Math.max(1, Math.ceil((lockedUntil.getTime() - now.getTime()) / 1000));
  return new AppError("TOO_MANY_ATTEMPTS", "Too many sign-in attempts. Try again later", [], {
    "Retry-After": String(seconds),
  });
}

async function lock(username: string, now: Date): Promise<AppError> {
  const lockedUntil = new Date(now.getTime() + env.loginLockoutSeconds * 1000);
  await prisma.loginAttempt.updateMany({ where: { username, lockedUntil: null }, data: { lockedUntil } });
  const attempt = await prisma.loginAttempt.findUnique({ where: { username } });
  return tooManyAttempts(attempt?.lockedUntil ?? lockedUntil, now);
}

async function reserveAttempt(username: string, now: Date): Promise<number> {
  const [reservation] = await prisma.$queryRaw<{ failed_count: number; locked_until: Date | null }[]>`
    INSERT INTO "login_attempts" ("username", "failed_count", "updated_at")
    VALUES (${username}, 1, ${now})
    ON CONFLICT ("username") DO UPDATE SET
      "failed_count" = CASE
        WHEN "login_attempts"."locked_until" <= ${now} THEN 1
        ELSE "login_attempts"."failed_count" + 1
      END,
      "locked_until" = CASE
        WHEN "login_attempts"."locked_until" <= ${now} THEN NULL
        ELSE "login_attempts"."locked_until"
      END,
      "updated_at" = ${now}
    RETURNING "failed_count", "locked_until"`;
  if (reservation.locked_until && reservation.locked_until > now) throw tooManyAttempts(reservation.locked_until, now);
  if (reservation.failed_count > env.loginMaxFailedAttempts) throw await lock(username, now);
  return reservation.failed_count;
}

async function releaseAttempt(username: string) {
  await prisma.loginAttempt.updateMany({
    where: { username, failedCount: { gt: 0 } },
    data: { failedCount: { decrement: 1 } },
  });
}

async function session(user: SessionUser, refreshToken: string) {
  return {
    accessToken: await signAccessToken(user.id, user.role),
    accessTokenExpiresIn: env.accessTokenTtlSeconds,
    refreshToken,
    user: { id: user.id, username: user.username, displayName: user.displayName, role: user.role },
  };
}

export async function login(username: string, password: string, deviceId: string) {
  const now = new Date();
  const attempt = await reserveAttempt(username, now);
  const user = await prisma.user.findUnique({ where: { username } });
  const passwordMatches = await bcrypt.compare(password, user?.passwordHash ?? dummyHash);
  if (!user || !passwordMatches) {
    if (attempt >= env.loginMaxFailedAttempts) throw await lock(username, now);
    throw new AppError("INVALID_CREDENTIALS", "Wrong username or password");
  }
  if (user.status !== "ACTIVE") {
    await releaseAttempt(username);
    throw new AppError("ACCOUNT_REVOKED", "This account has been revoked");
  }
  await prisma.loginAttempt.deleteMany({ where: { username, lockedUntil: null } });
  const refreshToken = newRefreshToken();
  await prisma.refreshToken.create({
    data: { userId: user.id, deviceId, tokenHash: hashToken(refreshToken), expiresAt: refreshExpiry() },
  });
  return session(user, refreshToken);
}

export async function refresh(refreshToken: string, deviceId: string) {
  const invalid = new AppError("INVALID_REFRESH_TOKEN", "Refresh token is not valid");
  const nextToken = newRefreshToken();
  const user = await prisma.$transaction(async (tx) => {
    const stored = await tx.refreshToken.findUnique({
      where: { tokenHash: hashToken(refreshToken) },
      include: { user: true },
    });
    if (
      !stored ||
      stored.revokedAt ||
      stored.expiresAt <= new Date() ||
      stored.deviceId !== deviceId ||
      stored.user.status !== "ACTIVE"
    ) {
      throw invalid;
    }
    const revoked = await tx.refreshToken.updateMany({
      where: { id: stored.id, revokedAt: null },
      data: { revokedAt: new Date() },
    });
    if (revoked.count !== 1) throw invalid;
    await tx.refreshToken.create({
      data: { userId: stored.userId, deviceId, tokenHash: hashToken(nextToken), expiresAt: refreshExpiry() },
    });
    return stored.user;
  });
  return session(user, nextToken);
}

export async function logout(refreshToken: string) {
  await prisma.refreshToken.updateMany({
    where: { tokenHash: hashToken(refreshToken), revokedAt: null },
    data: { revokedAt: new Date() },
  });
}
