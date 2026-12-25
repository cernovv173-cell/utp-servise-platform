import { describe, expect, it } from "vitest";

import type { SamuraiWorkspaceProject } from "@/lib/api";

import { getSamuraiProjectsWithoutNextAction } from "./samurai-workspace-focus";

const project = (
  id: string,
  overrides: Partial<SamuraiWorkspaceProject> = {},
): SamuraiWorkspaceProject => ({
  id,
  clientId: `client-${id}`,
  clientName: `Клиент ${id}`,
  title: `Проект ${id}`,
  totalKopecks: "10000",
  status: "ACCEPTED",
  createdAt: "2026-12-01T00:00:00.000Z",
  deadlineAt: null,
  nextAction: "",
  nextActionAt: null,
  notes: "",
  plannedMinutes: 0,
  estimateStage: "DRAFT",
  websiteMonitoringEnabled: false,
  updatedAt: "2026-12-01T00:00:00.000Z",
  revision: 1,
  details: {
    payments: [],
    expenses: [],
    tasks: [],
    links: [],
    timeEntries: [],
    estimateItems: [],
  },
  detailsRevision: 1,
  ...overrides,
});

describe("getSamuraiProjectsWithoutNextAction", () => {
  it("keeps active projects without a step and prioritizes the nearest deadline", () => {
    const projects = [
      project("no-date"),
      project("later", { deadlineAt: "2027-01-10T00:00:00.000Z" }),
      project("earlier", { deadlineAt: "2027-01-02T00:00:00.000Z" }),
      project("planned", { nextAction: "Позвонить клиенту" }),
      project("done", { status: "COMPLETED" }),
    ];

    expect(getSamuraiProjectsWithoutNextAction(projects).map(({ id }) => id)).toEqual([
      "earlier",
      "later",
      "no-date",
    ]);
  });

  it("trims empty actions and respects the requested limit", () => {
    const projects = [project("b", { nextAction: "   " }), project("a")];

    expect(getSamuraiProjectsWithoutNextAction(projects, 1).map(({ id }) => id)).toEqual(["a"]);
    expect(getSamuraiProjectsWithoutNextAction(projects, 0)).toEqual([]);
  });
});
