import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { POST as login } from "@/app/api/v1/auth/login/route";
import { POST as logout } from "@/app/api/v1/auth/logout/route";
import { POST as refresh } from "@/app/api/v1/auth/refresh/route";
import { GET as myReports } from "@/app/api/v1/me/reports/route";
import { prisma } from "@/shared/db";
import { PASSWORD, createUser, jsonRequest, signIn } from "./helpers";

function refreshWith(refreshToken: string, deviceId = "device-1") {
  return refresh(jsonRequest("POST", "/api/v1/auth/refresh", { refreshToken, deviceId }), undefined);
}

function loginWith(password: string) {
  return login(jsonRequest("POST", "/api/v1/auth/login", { username: "rina", password, deviceId: "device-1" }), undefined);
}

describe("authentication", () => {
  it("signs in with the right password and rejects a wrong one", async () => {
    await createUser("rina", "FIELD_OFFICER");
    const session = await signIn("rina");
    expect(session.accessToken).toBeTruthy();
    const response = await loginWith("wrong-password");
    expect(response.status).toBe(401);
    expect((await response.json()).code).toBe("INVALID_CREDENTIALS");
  });

  it("rotates the refresh token and rejects one that was already used", async () => {
    await createUser("rina", "FIELD_OFFICER");
    const session = await signIn("rina");
    const first = await refreshWith(session.refreshToken);
    expect(first.status).toBe(200);
    const rotated = await first.json();
    expect(rotated.refreshToken).not.toBe(session.refreshToken);
    expect((await refreshWith(session.refreshToken)).status).toBe(401);
    expect((await refreshWith(rotated.refreshToken)).status).toBe(200);
  });

  it("lets only one of two concurrent refreshes with the same token succeed", async () => {
    await createUser("rina", "FIELD_OFFICER");
    const session = await signIn("rina");
    const responses = await Promise.all([refreshWith(session.refreshToken), refreshWith(session.refreshToken)]);
    expect(responses.map((response) => response.status).sort()).toEqual([200, 401]);
  });

  it("rejects a refresh token presented by another device", async () => {
    await createUser("rina", "FIELD_OFFICER");
    const session = await signIn("rina", "device-1");
    expect((await refreshWith(session.refreshToken, "device-2")).status).toBe(401);
  });

  it("blocks a revoked account from refreshing and signing in", async () => {
    const user = await createUser("rina", "FIELD_OFFICER");
    const session = await signIn("rina");
    await prisma.user.update({ where: { id: user.id }, data: { status: "REVOKED" } });
    expect((await refreshWith(session.refreshToken)).status).toBe(401);
    expect((await loginWith(PASSWORD)).status).toBe(403);
  });

  it("revokes the refresh token on logout", async () => {
    await createUser("rina", "FIELD_OFFICER");
    const session = await signIn("rina");
    const response = await logout(
      jsonRequest("POST", "/api/v1/auth/logout", { refreshToken: session.refreshToken }),
      undefined,
    );
    expect(response.status).toBe(204);
    expect((await refreshWith(session.refreshToken)).status).toBe(401);
  });

  it("rejects requests without a valid access token", async () => {
    expect((await myReports(jsonRequest("GET", "/api/v1/me/reports"), undefined)).status).toBe(401);
    expect((await myReports(jsonRequest("GET", "/api/v1/me/reports", undefined, "not-a-token"), undefined)).status).toBe(401);
  });
});

const START = new Date("2026-11-27T03:00:00Z");

async function attempt(username: string, password: string) {
  const response = await login(
    jsonRequest("POST", "/api/v1/auth/login", { username, password, deviceId: "device-1" }),
    undefined,
  );
  const body = await response.json();
  return { status: response.status, retryAfter: response.headers.get("retry-after"), code: body.code, message: body.message };
}

function advanceSeconds(seconds: number) {
  vi.setSystemTime(new Date(Date.now() + seconds * 1000));
}

describe("sign-in lockout", () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ["Date"] });
    vi.setSystemTime(START);
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it("locks the username on the third consecutive failure", async () => {
    await createUser("rina", "FIELD_OFFICER");
    expect(await attempt("rina", "wrong-1")).toMatchObject({ status: 401, retryAfter: null, code: "INVALID_CREDENTIALS" });
    expect(await attempt("rina", "wrong-2")).toMatchObject({ status: 401, retryAfter: null });
    expect(await attempt("rina", "wrong-3")).toEqual({
      status: 429,
      retryAfter: "900",
      code: "TOO_MANY_ATTEMPTS",
      message: "Too many sign-in attempts. Try again later",
    });
  });

  it("refuses the right password while locked and counts the wait down", async () => {
    await createUser("rina", "FIELD_OFFICER");
    for (const password of ["wrong-1", "wrong-2", "wrong-3"]) await attempt("rina", password);
    expect(await attempt("rina", PASSWORD)).toMatchObject({ status: 429, retryAfter: "900" });
    advanceSeconds(300);
    expect(await attempt("rina", PASSWORD)).toMatchObject({ status: 429, retryAfter: "600" });
  });

  it("answers an unknown username exactly like an existing one", async () => {
    await createUser("rina", "FIELD_OFFICER");
    const existing = [];
    const unknown = [];
    for (const password of ["wrong-1", "wrong-2", "wrong-3", "wrong-4"]) {
      existing.push(await attempt("rina", password));
      unknown.push(await attempt("ghost", password));
    }
    existing.push(await attempt("rina", PASSWORD));
    unknown.push(await attempt("ghost", PASSWORD));
    expect(unknown).toEqual(existing);
    expect(existing.map((result) => result.status)).toEqual([401, 401, 429, 429, 429]);
  });

  it("starts counting again after a successful sign-in", async () => {
    await createUser("rina", "FIELD_OFFICER");
    await attempt("rina", "wrong-1");
    await attempt("rina", "wrong-2");
    expect((await attempt("rina", PASSWORD)).status).toBe(200);
    expect((await attempt("rina", "wrong-3")).status).toBe(401);
    expect((await attempt("rina", "wrong-4")).status).toBe(401);
    expect((await attempt("rina", "wrong-5")).status).toBe(429);
  });

  it("unlocks after the lockout and gives a fresh set of attempts", async () => {
    await createUser("rina", "FIELD_OFFICER");
    for (const password of ["wrong-1", "wrong-2", "wrong-3"]) await attempt("rina", password);
    advanceSeconds(901);
    expect((await attempt("rina", "wrong-4")).status).toBe(401);
    expect((await attempt("rina", "wrong-5")).status).toBe(401);
    expect((await attempt("rina", PASSWORD)).status).toBe(200);
  });

  it("does not lock other usernames", async () => {
    await createUser("rina", "FIELD_OFFICER");
    await createUser("dedi", "FIELD_OFFICER");
    for (const password of ["wrong-1", "wrong-2", "wrong-3"]) await attempt("rina", password);
    expect((await attempt("dedi", PASSWORD)).status).toBe(200);
  });

  it("counts every one of several concurrent failures", async () => {
    await createUser("rina", "FIELD_OFFICER");
    const results = await Promise.all([1, 2, 3, 4, 5].map((index) => attempt("rina", `wrong-${index}`)));
    expect(results.every((result) => result.status === 401 || result.status === 429)).toBe(true);
    const row = await prisma.loginAttempt.findUnique({ where: { username: "rina" } });
    expect(row?.failedCount).toBe(5);
    expect(row?.lockedUntil).toEqual(new Date(START.getTime() + 900_000));
    expect((await attempt("rina", PASSWORD)).status).toBe(429);
  });

  it("refuses a right password that arrives behind a burst of wrong ones", async () => {
    await createUser("rina", "FIELD_OFFICER");
    const passwords = [...Array.from({ length: 30 }, (_, index) => `wrong-${index}`), PASSWORD];
    const results = await Promise.all(passwords.map((password) => attempt("rina", password)));
    expect(results.at(-1)).toMatchObject({ status: 429, retryAfter: "900" });
    expect(results.filter((result) => result.status === 401)).toHaveLength(2);
  });

  it("does not count a revoked account signing in with the right password", async () => {
    const user = await createUser("rina", "FIELD_OFFICER");
    await prisma.user.update({ where: { id: user.id }, data: { status: "REVOKED" } });
    for (let index = 0; index < 4; index++) expect((await attempt("rina", PASSWORD)).status).toBe(403);
  });
});
