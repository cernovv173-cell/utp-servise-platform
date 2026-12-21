import { Link } from "@tanstack/react-router";
import {
  ArrowRight,
  BookOpen,
  Info,
  LogIn,
  Menu,
  Newspaper,
  ShoppingBag,
  Star,
  Wrench,
  X,
} from "lucide-react";
import {
  type ReactNode,
  createContext,
  useContext,
  useEffect,
  useLayoutEffect,
  useState,
} from "react";

import { AppInstallButton } from "@/components/app-install-button";
import { BrandLogo } from "@/components/brand-logo";
import { Modal, ModalClose, ModalContent, ModalTitle } from "@/components/modal";

import { LoginExperience } from "@/features/auth/login-experience";
import {
  type PublicAuthIntent,
  type PublicAuthRequest,
  createPublicAuthHref,
  getPublicAuthRequestFromSearch,
} from "@/features/auth/public-auth-entry";
import { CookieConsentNotice } from "@/features/legal/cookie-consent-notice";

type OpenPublicAuthDialog = (intent: PublicAuthIntent, nextPath?: string) => void;

const PublicAuthDialogContext = createContext<OpenPublicAuthDialog | null>(null);

const mobileNavigationLinkClass =
  "inline-flex min-h-11 items-center gap-2.5 rounded-xl border border-slate-200/80 bg-white/75 px-3 text-sm font-semibold text-slate-700 transition hover:border-blue-200 hover:bg-blue-50 dark:border-[#304373] dark:bg-[#0c142b]/85 dark:text-slate-200 dark:hover:border-cyan-400/30 dark:hover:bg-[#122244]";

export const PublicAuthTrigger = ({
  children,
  className,
  intent = "login",
  nextPath,
}: {
  children: ReactNode;
  className?: string;
  intent?: PublicAuthIntent;
  nextPath?: string;
}) => {
  const openAuthDialog = useContext(PublicAuthDialogContext);
  const returnPath =
    nextPath ??
    (typeof window === "undefined" ? "/" : `${window.location.pathname}${window.location.search}`);
  const href = createPublicAuthHref(intent, returnPath);

  if (!openAuthDialog) {
    return (
      <a href={href} className={className}>
        {children}
      </a>
    );
  }

  return (
    <button type="button" onClick={() => openAuthDialog(intent, returnPath)} className={className}>
      {children}
    </button>
  );
};

export const PublicSiteShell = ({
  children,
  appearance = "default",
}: {
  children: ReactNode;
  appearance?: "default" | "natural";
}) => {
  const natural = appearance === "natural";
  const [authRequest, setAuthRequest] = useState<PublicAuthRequest | null>(() =>
    typeof window === "undefined" ? null : getPublicAuthRequestFromSearch(window.location.search),
  );
  const [mobileNavigationOpen, setMobileNavigationOpen] = useState(false);

  useLayoutEffect(() => {
    if (!natural) return;

    const root = document.documentElement;
    const previousTheme = root.getAttribute("data-theme");
    const previousColorScheme = root.style.colorScheme;
    root.dataset.theme = "light";
    root.style.colorScheme = "light";

    return () => {
      if (previousTheme === null) root.removeAttribute("data-theme");
      else root.setAttribute("data-theme", previousTheme);
      root.style.colorScheme = previousColorScheme;
    };
  }, [natural]);

  useEffect(() => {
    if (!authRequest) return;
    const url = new URL(window.location.href);
    for (const key of ["auth", "login", "register", "next", "ref"]) {
      url.searchParams.delete(key);
    }
    window.history.replaceState(
      window.history.state,
      "",
      `${url.pathname}${url.search}${url.hash}`,
    );
  }, [authRequest]);

  const openAuthDialog: OpenPublicAuthDialog = (intent, nextPath = "/") => {
    const safeNextPath = nextPath.startsWith("/") && !nextPath.startsWith("//") ? nextPath : "/";
    setAuthRequest({ intent, nextPath: safeNextPath });
  };

  return (
    <PublicAuthDialogContext.Provider value={openAuthDialog}>
      <div
        data-appearance={natural ? "natural" : undefined}
        className={`public-site min-h-dvh text-slate-900 print:bg-white print:text-black ${natural ? "bg-white" : "bg-slate-50/55 dark:bg-transparent dark:text-[#edf2ff]"}`}
      >
        <header
          className={`sticky top-0 z-20 border-b print:hidden ${natural ? "border-slate-200 bg-white" : "border-slate-200/80 bg-white/90 shadow-sm backdrop-blur dark:border-[#26365f]/80 dark:bg-[#080e20]/85"}`}
        >
          <div className="mx-auto flex min-h-16 max-w-7xl items-center justify-between gap-2 px-3 sm:gap-4 sm:px-4 md:px-8">
            <Link
              to="/"
              aria-label="ЕНОТ СЕРВИС — главная"
              className="flex shrink-0 items-center gap-2 text-lg font-extrabold tracking-tight sm:gap-3 sm:text-2xl"
            >
              <BrandLogo
                className={`size-10 rounded-lg border border-slate-200 sm:size-12 dark:border-[#304373] ${natural ? "" : "shadow-[0_0_22px_rgba(37,99,235,0.18)]"}`}
              />
              <span className="hidden min-[360px]:inline sm:hidden">ЕНОТ</span>
              <span className="hidden sm:inline">ЕНОТ СЕРВИС</span>
            </Link>
            <nav className="hidden items-center gap-1 xl:flex" aria-label="Основная навигация">
              <Link
                to="/uslugi"
                className="rounded-xl px-3 py-2 text-sm font-medium text-slate-600 hover:bg-slate-100 dark:text-[#a8b5d4] dark:hover:bg-[#101a34]"
              >
                Услуги
              </Link>
              <Link
                to="/shop"
                className="inline-flex items-center gap-1.5 rounded-xl px-3 py-2 text-sm font-medium text-slate-600 hover:bg-slate-100 dark:text-[#a8b5d4] dark:hover:bg-[#101a34]"
              >
                <ShoppingBag size={15} aria-hidden="true" /> Магазин
              </Link>
              <a
                href="/#reviews"
                className="rounded-xl px-3 py-2 text-sm font-medium text-slate-600 hover:bg-slate-100 dark:text-[#a8b5d4] dark:hover:bg-[#101a34]"
              >
                Отзывы
              </a>
              <Link
                to="/work-stories"
                className="rounded-xl px-3 py-2 text-sm font-medium text-slate-600 hover:bg-slate-100 dark:text-[#a8b5d4] dark:hover:bg-[#101a34]"
              >
                Примеры работ
              </Link>
              <Link
                to="/guides"
                className="rounded-xl px-3 py-2 text-sm font-medium text-slate-600 hover:bg-slate-100 dark:text-[#a8b5d4] dark:hover:bg-[#101a34]"
              >
                Полезное
              </Link>
              <Link
                to="/about"
                className="rounded-xl px-3 py-2 text-sm font-medium text-slate-600 hover:bg-slate-100 dark:text-[#a8b5d4] dark:hover:bg-[#101a34]"
              >
                О компании
              </Link>
            </nav>
            <div className="flex shrink-0 items-center gap-1.5 sm:gap-2">
              <PublicAuthTrigger
                intent="login"
                className={`grid size-10 place-items-center border border-slate-200 text-slate-700 transition hover:bg-slate-100 sm:hidden dark:border-[#304373] dark:text-[#d5def6] dark:hover:bg-[#152449] ${natural ? "rounded-md" : "rounded-xl"}`}
              >
                <LogIn size={17} aria-hidden="true" />
                <span className="sr-only">Войти</span>
              </PublicAuthTrigger>
              <PublicAuthTrigger
                intent="login"
                className={`hidden min-h-10 items-center gap-2 border border-slate-200 px-3 text-sm font-semibold text-slate-700 hover:bg-slate-100 sm:inline-flex dark:border-[#304373] dark:text-[#d5def6] dark:hover:bg-[#152449] ${natural ? "rounded-md" : "rounded-xl"}`}
              >
                <LogIn size={16} aria-hidden="true" />
                Войти
              </PublicAuthTrigger>
              <PublicAuthTrigger
                intent="register"
                nextPath="/orders"
                className={`inline-flex min-h-10 items-center gap-1.5 bg-blue-600 px-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-blue-700 sm:gap-2 sm:px-3 ${natural ? "rounded-md" : "rounded-xl"}`}
              >
                Заявка <ArrowRight size={16} aria-hidden="true" />
              </PublicAuthTrigger>
              <button
                type="button"
                aria-controls="public-mobile-navigation"
                aria-expanded={mobileNavigationOpen}
                aria-label={mobileNavigationOpen ? "Закрыть меню" : "Открыть меню"}
                onClick={() => setMobileNavigationOpen((open) => !open)}
                className={`inline-flex size-10 items-center justify-center border border-slate-200 text-slate-700 transition hover:bg-slate-100 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-600 xl:hidden dark:border-[#304373] dark:text-[#d5def6] dark:hover:bg-[#152449] ${natural ? "rounded-md" : "rounded-xl"}`}
              >
                {mobileNavigationOpen ? (
                  <X size={18} aria-hidden="true" />
                ) : (
                  <Menu size={18} aria-hidden="true" />
                )}
              </button>
            </div>
          </div>
          <nav
            id="public-mobile-navigation"
            aria-label="Мобильная навигация"
            className={`${mobileNavigationOpen ? "grid" : "hidden"} grid-cols-2 gap-2 border-t px-3 py-3 sm:px-4 xl:hidden ${natural ? "border-slate-200 bg-white" : "border-slate-200/80 bg-white/95 dark:border-[#26365f]/80 dark:bg-[#080e20]/95"}`}
          >
            <Link
              to="/uslugi"
              onClick={() => setMobileNavigationOpen(false)}
              className={mobileNavigationLinkClass}
            >
              <Wrench size={16} className="text-blue-600 dark:text-cyan-300" aria-hidden="true" />
              Услуги
            </Link>
            <Link
              to="/shop"
              onClick={() => setMobileNavigationOpen(false)}
              className={mobileNavigationLinkClass}
            >
              <ShoppingBag
                size={16}
                className="text-blue-600 dark:text-cyan-300"
                aria-hidden="true"
              />
              Магазин
            </Link>
            <a
              href="/#reviews"
              onClick={() => setMobileNavigationOpen(false)}
              className={mobileNavigationLinkClass}
            >
              <Star size={16} className="text-blue-600 dark:text-cyan-300" aria-hidden="true" />
              Отзывы
            </a>
            <Link
              to="/work-stories"
              onClick={() => setMobileNavigationOpen(false)}
              className={mobileNavigationLinkClass}
            >
              <Newspaper
                size={16}
                className="text-blue-600 dark:text-cyan-300"
                aria-hidden="true"
              />
              Примеры работ
            </Link>
            <Link
              to="/guides"
              onClick={() => setMobileNavigationOpen(false)}
              className={mobileNavigationLinkClass}
            >
              <BookOpen size={16} className="text-blue-600 dark:text-cyan-300" aria-hidden="true" />
              Памятки
            </Link>
            <Link
              to="/about"
              onClick={() => setMobileNavigationOpen(false)}
              className={mobileNavigationLinkClass}
            >
              <Info size={16} className="text-blue-600 dark:text-cyan-300" aria-hidden="true" />
              <span>О компании</span>
            </Link>
            <Link
              to="/vk-news"
              onClick={() => setMobileNavigationOpen(false)}
              className={mobileNavigationLinkClass}
            >
              <Newspaper
                size={16}
                className="text-blue-600 dark:text-cyan-300"
                aria-hidden="true"
              />
              Новости VK
            </Link>
          </nav>
        </header>
        <main>{children}</main>
        <footer
          className={`border-t print:hidden ${natural ? "border-slate-200 bg-white" : "border-slate-200/80 bg-white/70 dark:border-[#26365f]/80 dark:bg-[#080e20]/70"}`}
        >
          <div className="mx-auto max-w-7xl px-4 py-8 md:px-8">
            <div className="flex flex-col gap-4 text-sm text-slate-500 sm:flex-row sm:items-center sm:justify-between">
              <div className="flex items-center gap-3">
                <BrandLogo className="size-12 rounded-xl border border-slate-200 dark:border-[#304373]" />
                <div>
                  <p className="text-lg font-semibold text-slate-800 dark:text-slate-200">
                    ЕНОТ СЕРВИС
                  </p>
                  <p className="mt-1">Открытая информация о сервисе — без регистрации.</p>
                </div>
              </div>
              <nav
                className="flex flex-wrap items-center gap-3"
                aria-label="Дополнительная навигация"
              >
                <Link
                  to="/reviews"
                  className="font-medium hover:text-blue-700 dark:hover:text-cyan-300"
                >
                  Отзывы
                </Link>
                <Link
                  to="/work-stories"
                  className="font-medium hover:text-blue-700 dark:hover:text-cyan-300"
                >
                  Примеры работ
                </Link>
                <Link
                  to="/guides"
                  className="font-medium hover:text-blue-700 dark:hover:text-cyan-300"
                >
                  Памятки
                </Link>
                <Link
                  to="/about"
                  className="font-medium hover:text-blue-700 dark:hover:text-cyan-300"
                >
                  О компании
                </Link>
                <Link
                  to="/vk-news"
                  className="font-medium hover:text-blue-700 dark:hover:text-cyan-300"
                >
                  Новости VK
                </Link>
                <AppInstallButton />
                <PublicAuthTrigger
                  intent="register"
                  nextPath="/orders"
                  className="font-semibold text-blue-700 hover:underline dark:text-cyan-300"
                >
                  Оформить заявку
                </PublicAuthTrigger>
              </nav>
            </div>
            <div className="mt-6 border-t border-slate-200/80 pt-4 text-xs leading-6 text-slate-500 dark:border-[#26365f]/80 dark:text-[#8b9ac0]">
              <p>© 2026 ЕНОТ СЕРВИС. Информация на сайте не является публичной офертой.</p>
              <nav
                aria-label="Документы по персональным данным"
                className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1"
              >
                <a
                  href="/privacy-policy.html"
                  className="font-medium underline decoration-slate-300 underline-offset-2 hover:text-blue-700 dark:decoration-[#3b4d78] dark:hover:text-cyan-300"
                >
                  Политика обработки персональных данных
                </a>
                <span aria-hidden="true">·</span>
                <a
                  href="/personal-data-consent.html"
                  className="font-medium underline decoration-slate-300 underline-offset-2 hover:text-blue-700 dark:decoration-[#3b4d78] dark:hover:text-cyan-300"
                >
                  Согласие на обработку
                </a>
                <span aria-hidden="true">·</span>
                <a
                  href="/cookie-policy.html"
                  className="font-medium underline decoration-slate-300 underline-offset-2 hover:text-blue-700 dark:decoration-[#3b4d78] dark:hover:text-cyan-300"
                >
                  Cookie и рекомендательные технологии
                </a>
              </nav>
            </div>
          </div>
        </footer>
        {!authRequest && <CookieConsentNotice natural={natural} />}
      </div>
      <Modal
        open={Boolean(authRequest)}
        onOpenChange={(open) => {
          if (!open) setAuthRequest(null);
        }}
      >
        {authRequest && (
          <ModalContent
            className={
              natural
                ? "!border-slate-200 !bg-white !text-slate-900 shadow-xl [&_*:not(svg)]:!text-slate-900 [&_input]:!bg-white [&_input]:!text-slate-900 [&_input::placeholder]:!text-slate-400 [&_select]:!bg-white [&_select]:!text-slate-900 [&_textarea]:!bg-white [&_textarea]:!text-slate-900 [&_textarea::placeholder]:!text-slate-400"
                : "dark:border-slate-800 dark:bg-slate-950"
            }
          >
            <div className="mb-3 flex items-center justify-between gap-3">
              <ModalTitle className="sr-only">
                {authRequest.intent === "register"
                  ? "Регистрация в ЕНОТ СЕРВИС"
                  : "Вход в ЕНОТ СЕРВИС"}
              </ModalTitle>
              <ModalClose asChild>
                <button
                  type="button"
                  aria-label="Закрыть окно входа"
                  className="ml-auto grid size-9 place-items-center rounded-lg text-slate-500 hover:bg-slate-100 hover:text-slate-900 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-600 dark:text-slate-300 dark:hover:bg-slate-800 dark:hover:text-white"
                >
                  <X size={18} aria-hidden="true" />
                </button>
              </ModalClose>
            </div>
            <LoginExperience
              key={authRequest.intent}
              initialRegister={authRequest.intent === "register"}
              nextPath={authRequest.nextPath}
              onClose={() => setAuthRequest(null)}
            />
          </ModalContent>
        )}
      </Modal>
    </PublicAuthDialogContext.Provider>
  );
};
