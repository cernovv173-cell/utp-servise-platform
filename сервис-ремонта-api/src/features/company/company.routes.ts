import { Router } from "express";
import { z } from "zod";

import { Prisma } from "../../generated/prisma/client.js";
import type { DatabaseClient } from "../../lib/database/database.js";
import { validateRequest } from "../../lib/http/validate-request.js";
import {
  createRequireAuth,
  requireStaffPermission,
} from "../auth/auth.middleware.js";
import {
  catalogVisibilitySchema,
  readCatalogVisibility,
  saveCatalogVisibility,
} from "./catalog-visibility-settings.js";
import {
  closureAnnouncementSchema,
  readClosureAnnouncement,
  saveClosureAnnouncement,
} from "./closure-announcement-settings.js";
import {
  flowingFireSettingsSchema,
  readFlowingFireSettings,
  saveFlowingFireSettings,
} from "./flowing-fire-settings.js";
import {
  readRepairOrderIntake,
  repairOrderIntakeSchema,
  saveRepairOrderIntake,
} from "./repair-order-intake.js";

const companyInfoSchema = z
  .object({
    name: z.string().trim().min(2).max(120),
    description: z.string().trim().max(4000),
    history: z.string().trim().max(4000),
    services: z.array(z.string().trim().min(2).max(160)).max(30),
    phone: z.string().trim().max(32),
    email: z.string().trim().max(320),
    address: z.string().trim().max(500),
    hours: z.string().trim().max(500),
    socials: z
      .array(
        z
          .object({
            label: z.string().trim().min(2).max(80),
            url: z.string().url().max(1000),
          })
          .strict(),
      )
      .max(20),
    requisites: z.string().trim().max(2000),
    mediaUrls: z.array(z.string().url().max(1000)).max(30),
  })
  .strict();

const COMPANY_REQUISITES_SETTING_KEY = "company_requisites";
const companyRequisitesSchema = z.string().trim().max(2000);
const companyRequisitesUpdateSchema = z
  .object({ requisites: companyRequisitesSchema })
  .strict();

const defaultCompanyInfo: z.infer<typeof companyInfoSchema> = {
  name: "ЕНОТ СЕРВИС",
  description: "Ремонт компьютеров и ноутбуков.",
  history: "",
  services: ["Диагностика", "Ремонт компьютеров и ноутбуков"],
  phone: "",
  email: "",
  address: "",
  hours: "",
  socials: [],
  requisites: "",
  mediaUrls: [],
};

export const createCompanyRouter = (database: DatabaseClient): Router => {
  const router = Router();
  const requireAuth = createRequireAuth(database);

  router.get("/about", async (_request, response) => {
    const [setting, requisitesSetting] = await Promise.all([
      database.appSetting.findUnique({ where: { key: "company_info" } }),
      database.appSetting.findUnique({
        where: { key: COMPANY_REQUISITES_SETTING_KEY },
      }),
    ]);
    const parsed = companyInfoSchema.safeParse(setting?.value);
    const requisites = companyRequisitesSchema.safeParse(
      requisitesSetting?.value,
    );
    const company = parsed.success ? parsed.data : defaultCompanyInfo;
    response.json({
      company: {
        ...company,
        requisites: requisites.success ? requisites.data : company.requisites,
      },
    });
  });

  router.put(
    "/admin/company/requisites",
    requireAuth,
    requireStaffPermission("company_settings"),
    validateRequest({ body: companyRequisitesUpdateSchema }),
    async (_request, response) => {
      const { requisites } = (
        response.locals.input as {
          readonly body: z.infer<typeof companyRequisitesUpdateSchema>;
        }
      ).body;
      await database.appSetting.upsert({
        where: { key: COMPANY_REQUISITES_SETTING_KEY },
        create: {
          key: COMPANY_REQUISITES_SETTING_KEY,
          value: requisites as Prisma.InputJsonValue,
        },
        update: { value: requisites as Prisma.InputJsonValue },
      });
      response.set("Cache-Control", "no-store");
      response.json({ requisites });
    },
  );

  router.get("/company/order-intake", async (_request, response) => {
    response.set("Cache-Control", "no-store");
    response.json(await readRepairOrderIntake(database));
  });

  router.get("/company/catalog-visibility", async (_request, response) => {
    response.set("Cache-Control", "no-store");
    response.json(await readCatalogVisibility(database));
  });

  router.put(
    "/admin/company/catalog-visibility",
    requireAuth,
    requireStaffPermission("company_settings"),
    validateRequest({ body: catalogVisibilitySchema }),
    async (_request, response) => {
      const settings = (
        response.locals.input as {
          readonly body: z.infer<typeof catalogVisibilitySchema>;
        }
      ).body;
      await saveCatalogVisibility(database, settings);
      response.set("Cache-Control", "no-store");
      response.json(settings);
    },
  );

  router.get("/company/closure-announcement", async (_request, response) => {
    response.set("Cache-Control", "no-store");
    response.json(await readClosureAnnouncement(database));
  });

  router.get("/company/flowing-fire-settings", async (_request, response) => {
    response.set("Cache-Control", "no-store");
    response.json(await readFlowingFireSettings(database));
  });

  router.put(
    "/admin/company/flowing-fire-settings",
    requireAuth,
    requireStaffPermission("company_settings"),
    validateRequest({ body: flowingFireSettingsSchema }),
    async (_request, response) => {
      const settings = (
        response.locals.input as {
          readonly body: z.infer<typeof flowingFireSettingsSchema>;
        }
      ).body;
      await saveFlowingFireSettings(database, settings);
      response.set("Cache-Control", "no-store");
      response.json(settings);
    },
  );

  router.put(
    "/admin/company/closure-announcement",
    requireAuth,
    requireStaffPermission("company_settings"),
    validateRequest({ body: closureAnnouncementSchema }),
    async (_request, response) => {
      const settings = (
        response.locals.input as {
          readonly body: z.infer<typeof closureAnnouncementSchema>;
        }
      ).body;
      await saveClosureAnnouncement(database, settings);
      response.set("Cache-Control", "no-store");
      response.json(settings);
    },
  );

  router.put(
    "/admin/company/order-intake",
    requireAuth,
    requireStaffPermission("company_settings"),
    validateRequest({ body: repairOrderIntakeSchema }),
    async (_request, response) => {
      const setting = (
        response.locals.input as {
          readonly body: z.infer<typeof repairOrderIntakeSchema>;
        }
      ).body;
      await saveRepairOrderIntake(database, setting);
      response.set("Cache-Control", "no-store");
      response.json(setting);
    },
  );

  router.put(
    "/about",
    requireAuth,
    requireStaffPermission("company_settings"),
    validateRequest({ body: companyInfoSchema }),
    async (_request, response) => {
      const company = (
        response.locals.input as {
          readonly body: z.infer<typeof companyInfoSchema>;
        }
      ).body;
      await database.appSetting.upsert({
        where: { key: "company_info" },
        create: {
          key: "company_info",
          value: company as Prisma.InputJsonValue,
        },
        update: { value: company as Prisma.InputJsonValue },
      });
      response.json({ company });
    },
  );

  return router;
};
