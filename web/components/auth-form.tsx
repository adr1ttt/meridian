"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { ApiError, api } from "@/lib/api";
import { TextField } from "./text-field";

export function AuthForm({ mode, next }: { mode: "login" | "register"; next: string }) {
  const [sending, setSending] = useState(false);
  const [error, setError] = useState("");
  const [fields, setFields] = useState<Record<string, string>>({});
  const registering = mode === "register";

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSending(true);
    setError("");
    setFields({});
    try {
      await api("/session", { method: "POST", body: Object.fromEntries(new FormData(event.currentTarget)) });
      window.location.assign(next);
    } catch (failure) {
      setSending(false);
      setFields((failure instanceof ApiError && failure.problem.fields) || {});
      setError((failure as Error).message);
    }
  }

  return (
    <div className="page max-w-md pt-14 sm:pt-20">
      <h1 className="text-4xl sm:text-5xl">{registering ? "Create an account" : "Sign in"}</h1>
      <form method="post" onSubmit={submit} className="mt-8 space-y-5">
        {registering && <TextField label="Name" name="name" autoComplete="name" error={fields.name} />}
        <TextField label="Email" name="email" type="email" autoComplete="email" error={fields.email} />
        <TextField
          label={registering ? "Password, at least 8 characters" : "Password"}
          name="password"
          type="password"
          minLength={registering ? 8 : undefined}
          maxLength={72}
          autoComplete={registering ? "new-password" : "current-password"}
          error={fields.password}
        />
        <p role="alert" className="text-danger empty:hidden">
          {error}
        </p>
        <button type="submit" className="button w-full" disabled={sending}>
          {sending ? "One moment…" : registering ? "Create account" : "Sign in"}
        </button>
      </form>
      <p className="mt-6">
        {registering ? "Already have an account?" : "New here?"}{" "}
        <Link href={`/${registering ? "login" : "register"}?next=${encodeURIComponent(next)}`} className="link">
          {registering ? "Sign in" : "Create an account"}
        </Link>
      </p>
    </div>
  );
}
