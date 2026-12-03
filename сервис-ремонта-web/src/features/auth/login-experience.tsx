import { Link, useNavigate } from "@tanstack/react-router";
import { type FormEvent, useState } from "react";
import { toast } from "sonner";

import { BrandLogo } from "@/components/brand-logo";

import { useAuth } from "@/features/auth/auth-context";
import { loginPortalOptions } from "@/features/auth/login-role-options";
import { MaxLogin } from "@/features/auth/max-login";
import { legalDocumentVersions } from "@/features/legal/legal-document-versions";

import {
  type AuthResponse,
  type LoginPortal,
  loginRequest,
  registerRequest,
  requestPasswordReset,
} from "@/lib/api";
import { getPhoneNumberError, phoneNumberPlaceholder } from "@/lib/phone";

export type LoginExperienceProps = {
  readonly initialRegister?: boolean;
  readonly nextPath?: string | null;
  readonly onClose: () => void;
};

export const LoginExperience = ({
  initialRegister = false,
  nextPath: suppliedNextPath,
  onClose,
}: LoginExperienceProps) => {
  const { setSession } = useAuth();
  const navigate = useNavigate();
  const referralFromLink =
    typeof window === "undefined"
      ? ""
      : (new URLSearchParams(window.location.search).get("ref")?.trim().toUpperCase() ?? "");
  const queryParams =
    typeof window === "undefined"
      ? new URLSearchParams()
      : new URLSearchParams(window.location.search);
  const nextPath = suppliedNextPath ?? queryParams.get("next");
  const safeNextPath = nextPath?.startsWith("/") && !nextPath.startsWith("//") ? nextPath : "/";
  const [registering, setRegistering] = useState(
    Boolean(referralFromLink) || initialRegister || queryParams.get("register") === "1",
  );
  const [referralCode, setReferralCode] = useState(referralFromLink);
  const [recovering, setRecovering] = useState(false);
  const [recoverySent, setRecoverySent] = useState(false);
  const [portal, setPortal] = useState<LoginPortal>("CUSTOMER");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [password, setPassword] = useState("");
  const [privacyAccepted, setPrivacyAccepted] = useState(false);

  const completeMaxLogin = (session: AuthResponse) => {
    setSession(session);
    onClose();
    void navigate({ to: session.user.mustChangePassword ? "/account" : safeNextPath });
  };

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const values = new FormData(event.currentTarget);
    setBusy(true);
    setError("");
    try {
      if (recovering) {
        await requestPasswordReset(String(values.get("email")));
        setRecoverySent(true);
        toast.success("Инструкция по восстановлению отправлена.");
        return;
      }
      const enteredReferralCode = String(values.get("referralCode") ?? "").trim();
      const enteredPhone = String(values.get("phone") ?? "").trim();
      if (registering) {
        const phoneError = getPhoneNumberError(enteredPhone, { required: true });
        if (phoneError) {
          setError(phoneError);
          return;
        }
        if (!privacyAccepted) {
          setError("Подтвердите согласие на обработку и распространение персональных данных.");
          return;
        }
      }
      const session = registering
        ? await registerRequest(
            String(values.get("name")),
            String(values.get("email")),
            enteredPhone,
            String(values.get("password")),
            enteredReferralCode,
            {
              privacyPolicyVersion: legalDocumentVersions.privacyPolicy,
              personalDataConsentVersion: legalDocumentVersions.personalDataConsent,
              distributionConsentVersion:
                legalDocumentVersions.personalDataDistributionConsent,
              source: "WEB",
            },
          )
        : await loginRequest(String(values.get("email")), String(values.get("password")), portal);
      if (registering) {
        setSession(session);
        onClose();
        await navigate({ to: safeNextPath });
        return;
      }
      setSession(session);
      onClose();
      await navigate({ to: session.user.mustChangePassword ? "/account" : safeNextPath });
    } catch (failure) {
      const message = failure instanceof Error ? failure.message : "Не удалось выполнить вход.";
      setError(message);
      toast.error(message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="w-full max-w-md">
      <div className="flex items-center gap-3 text-xl font-extrabold">
        <BrandLogo className="size-12 rounded-xl border border-slate-200" />
        ЕНОТ СЕРВИС
      </div>
      <h1 className="mt-5 text-3xl font-semibold">
        {recovering
          ? "Восстановление пароля"
          : registering
            ? "Создать аккаунт"
            : "Добро пожаловать!"}
      </h1>
      <p className="mt-2 text-sm leading-6 text-slate-500">
        {recovering
          ? "Укажите почту или логин. Код придёт на привязанную почту и/или в МАКС."
          : "Войдите, чтобы управлять заявками, получать новости и видеть историю ремонта."}
      </p>
      {!registering && !recovering && (
        <fieldset className="mt-6 grid gap-2">
          <legend className="mb-1 text-sm font-medium">Войти как</legend>
          {loginPortalOptions.map((option) => {
            const selected = portal === option.value;

            return (
              <button
                key={option.value}
                aria-pressed={selected}
                className={`flex min-h-16 w-full items-center justify-between gap-3 rounded-xl border px-3 py-2.5 text-left transition focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-600 ${selected ? "border-blue-600 bg-blue-50 dark:border-blue-400 dark:bg-blue-950/60" : "border-slate-200 bg-white dark:border-slate-700 dark:bg-slate-900"}`}
                onClick={() => setPortal(option.value)}
                type="button"
              >
                <span className="grid gap-0.5">
                  <span className="text-sm font-semibold">{option.label}</span>
                  <span className="text-xs font-normal text-slate-500 dark:text-slate-400">
                    {option.description}
                  </span>
                </span>
                <span
                  aria-hidden="true"
                  className={`grid size-5 shrink-0 place-items-center rounded-full border text-xs ${selected ? "border-blue-600 bg-blue-600 text-white" : "border-slate-300 text-transparent dark:border-slate-600"}`}
                >
                  ✓
                </span>
              </button>
            );
          })}
        </fieldset>
      )}
      {!recovering && (
        <div className="mt-6">
          <MaxLogin
            referralCode={referralCode}
            expectedRole={registering ? "CUSTOMER" : portal}
            compact={!registering}
            disabled={busy}
            onError={() => setError("")}
            onSuccess={completeMaxLogin}
          />
          <div className="my-4 flex items-center gap-3 text-xs font-semibold tracking-wide text-slate-400 uppercase">
            <span className="h-px flex-1 bg-slate-200 dark:bg-slate-700" />
            {registering ? "или по почте" : "или по почте/логину"}
            <span className="h-px flex-1 bg-slate-200 dark:bg-slate-700" />
          </div>
        </div>
      )}
      <form onSubmit={submit} className={`${!recovering ? "" : "mt-8"} grid gap-4`}>
        {registering && !recovering && (
          <label className="grid gap-1.5 text-sm font-medium">
            Имя
            <input
              required
              name="name"
              minLength={2}
              maxLength={120}
              autoComplete="name"
              className="h-11 rounded-xl border border-slate-200 bg-white px-3 font-normal outline-none focus:border-blue-500 dark:border-slate-700 dark:bg-slate-900"
            />
          </label>
        )}
        <label className="grid gap-1.5 text-sm font-medium">
          {registering ? "Электронная почта" : "Электронная почта или логин"}
          <input
            required
            type={registering ? "email" : "text"}
            name="email"
            autoComplete={registering ? "email" : "username"}
            maxLength={320}
            className="h-11 rounded-xl border border-slate-200 bg-white px-3 font-normal outline-none focus:border-blue-500 dark:border-slate-700 dark:bg-slate-900"
          />
        </label>
        {registering && !recovering && (
          <label className="grid gap-1.5 text-sm font-medium">
            Телефон
            <input
              required
              type="tel"
              name="phone"
              autoComplete="tel"
              inputMode="tel"
              maxLength={32}
              placeholder={phoneNumberPlaceholder}
              className="h-11 rounded-xl border border-slate-200 bg-white px-3 font-normal outline-none focus:border-blue-500 dark:border-slate-700 dark:bg-slate-900"
            />
          </label>
        )}
        {registering && !recovering && (
          <label className="grid gap-1.5 text-sm font-medium">
            Код приглашения, если есть
            <input
              name="referralCode"
              value={referralCode}
              onChange={(event) => setReferralCode(event.target.value.toUpperCase())}
              maxLength={16}
              autoCapitalize="characters"
              autoComplete="off"
              aria-describedby="referral-help"
              className="h-11 rounded-xl border border-slate-200 bg-white px-3 font-normal uppercase outline-none focus:border-blue-500 dark:border-slate-700 dark:bg-slate-900"
            />
            <span id="referral-help" className="text-xs leading-5 text-slate-500">
              Если вы пришли по ссылке, код уже заполнен. После завершения первого ремонта и
              подтверждения оплаты сервисом вы и ваш друг получите по 250 бонусных баллов.
            </span>
          </label>
        )}
        {!recovering && (
          <label className="grid gap-1.5 text-sm font-medium">
            Пароль
            <input
              required
              type="password"
              name="password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              minLength={registering ? 8 : 1}
              maxLength={128}
              autoComplete={registering ? "new-password" : "current-password"}
              className="h-11 rounded-xl border border-slate-200 bg-white px-3 font-normal outline-none focus:border-blue-500 dark:border-slate-700 dark:bg-slate-900"
            />
          </label>
        )}
        {recoverySent && recovering && (
          <div
            role="status"
            className="rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800 dark:bg-emerald-950 dark:text-emerald-200"
          >
            <p>
              Если аккаунт с такой почтой или логином существует и у него привязан канал связи, код
              отправлен на почту и/или в МАКС.
            </p>
            <Link
              to="/reset-password"
              className="mt-2 inline-flex font-semibold underline underline-offset-4"
            >
              Перейти к вводу кода
            </Link>
          </div>
        )}
        {registering && !recovering && (
          <div className="rounded-xl border border-slate-200 bg-slate-50 p-3 dark:border-slate-700 dark:bg-slate-900/60">
            <label
              className="flex cursor-pointer items-start gap-2.5 text-xs leading-5 text-slate-600 dark:text-slate-300"
              htmlFor="legal-consent"
            >
              <input
                checked={privacyAccepted}
                className="mt-0.5 size-4 shrink-0 accent-blue-600"
                id="legal-consent"
                name="legalConsent"
                onChange={(event) => setPrivacyAccepted(event.target.checked)}
                required
                type="checkbox"
              />
              <span>
                Я ознакомлен(а) с{" "}
                <a
                  className="font-medium text-blue-700 underline underline-offset-2 dark:text-cyan-300"
                  href="/privacy-policy.html"
                  onClick={(event) => event.stopPropagation()}
                >
                  Политикой обработки персональных данных
                </a>{" "}
                и даю{" "}
                <a
                  className="font-medium text-blue-700 underline underline-offset-2 dark:text-cyan-300"
                  href="/personal-data-consent.html"
                  onClick={(event) => event.stopPropagation()}
                >
                  согласие на обработку
                </a>{" "}
                и{" "}
                <a
                  className="font-medium text-blue-700 underline underline-offset-2 dark:text-cyan-300"
                  href="/personal-data-consent.html#distribution"
                  onClick={(event) => event.stopPropagation()}
                >
                  распространение
                </a>{" "}
                персональных данных.
              </span>
            </label>
          </div>
        )}
        {error && (
          <p role="alert" className="text-sm text-rose-600">
            {error}
          </p>
        )}
        <button
          disabled={busy || (registering && !recovering && !privacyAccepted)}
          className="mt-1 min-h-11 rounded-xl bg-blue-600 px-4 font-semibold text-white hover:bg-blue-700 disabled:opacity-60"
        >
          {busy
            ? "Подождите…"
            : recovering
              ? "Отправить код"
              : registering
                ? "Зарегистрироваться"
                : "Войти"}
        </button>
      </form>
      {!registering && !recovering && (
        <p className="mt-4 text-xs leading-5 text-slate-500 dark:text-slate-400">
          Аккаунт, созданный через МАКС, не имеет почты — входите через бота выше.
        </p>
      )}
      {recovering ? (
        <button
          type="button"
          onClick={() => {
            setRecovering(false);
            setRecoverySent(false);
            setError("");
          }}
          className="mt-5 w-full text-sm text-slate-600 hover:text-blue-700 dark:text-slate-300"
        >
          Вернуться ко входу
        </button>
      ) : (
        <>
          <button
            onClick={() => {
              setRegistering((value) => !value);
              setError("");
              setPrivacyAccepted(false);
            }}
            className="mt-5 w-full text-sm text-slate-600 hover:text-blue-700 dark:text-slate-300"
          >
            {registering ? "Уже есть аккаунт? Войти" : "Нет аккаунта? Зарегистрироваться"}
          </button>
          {!registering && (
            <button
              type="button"
              onClick={() => {
                setRecovering(true);
                setRecoverySent(false);
                setError("");
              }}
              className="mt-3 w-full text-sm font-medium text-blue-700 hover:text-blue-800 dark:text-blue-300"
            >
              Забыли пароль?
            </button>
          )}
        </>
      )}
      <a
        href="/privacy-policy.html"
        className="mt-5 block text-center text-xs text-slate-500 underline underline-offset-4 hover:text-blue-700 dark:text-slate-400 dark:hover:text-cyan-300"
      >
        Политика обработки персональных данных
      </a>
    </div>
  );
};
