CREATE TABLE "login_attempts" (
    "username" VARCHAR(50) NOT NULL,
    "failed_count" INTEGER NOT NULL,
    "locked_until" TIMESTAMPTZ(3),
    "updated_at" TIMESTAMPTZ(3) NOT NULL,

    CONSTRAINT "login_attempts_pkey" PRIMARY KEY ("username")
);
