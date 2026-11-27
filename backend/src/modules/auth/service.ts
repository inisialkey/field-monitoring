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

async function assertNotLocked(username: string, now: Date) {
  const attempt = await prisma.loginAttempt.findUnique({ where: { username } });
  if (!attempt?.lockedUntil) return;
  if (attempt.lockedUntil > now) throw tooManyAttempts(attempt.lockedUntil, now);
  await prisma.loginAttempt.deleteMany({ where: { username, lockedUntil: attempt.lockedUntil } });
}

async function recordFailure(username: string, now: Date): Promise<AppError> {
  const attempt = await prisma.loginAttempt.upsert({
    where: { username },
    create: { username, failedCount: 1 },
    update: { failedCount: { increment: 1 } },
  });
  if (attempt.failedCount < env.loginMaxFailedAttempts) {
    return new AppError("INVALID_CREDENTIALS", "Wrong username or password");
  }
  const lockedUntil = new Date(now.getTime() + env.loginLockoutSeconds * 1000);
  await prisma.loginAttempt.updateMany({ where: { username, lockedUntil: null }, data: { lockedUntil } });
  return tooManyAttempts(lockedUntil, now);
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
  await assertNotLocked(username, now);
  const user = await prisma.user.findUnique({ where: { username } });
  const passwordMatches = await bcrypt.compare(password, user?.passwordHash ?? dummyHash);
  if (!user || !passwordMatches) throw await recordFailure(username, now);
  if (user.status !== "ACTIVE") throw new AppError("ACCOUNT_REVOKED", "This account has been revoked");
  await prisma.loginAttempt.deleteMany({ where: { username } });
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
