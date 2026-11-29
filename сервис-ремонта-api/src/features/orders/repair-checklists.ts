import { z } from "zod";

export const repairIntakeChecklistSchema = z
  .object({
    devicePowersOn: z.boolean().nullable(),
    screenDamage: z.boolean().nullable(),
    caseDamage: z.boolean().nullable(),
    moistureSigns: z.boolean().nullable(),
    chargerIncluded: z.boolean().nullable(),
    powerCableIncluded: z.boolean().nullable(),
    carryingCaseIncluded: z.boolean().nullable(),
    otherAccessoriesIncluded: z.boolean().nullable(),
  })
  .strict();

export const isRepairIntakeChecklistComplete = (value: unknown): boolean => {
  const parsed = repairIntakeChecklistSchema.safeParse(value);
  return (
    parsed.success && Object.values(parsed.data).every((item) => item !== null)
  );
};

export const isRepairDeliveryChecklistComplete = (value: unknown): boolean => {
  const parsed = repairDeliveryChecklistSchema.safeParse(value);
  return (
    parsed.success && Object.values(parsed.data).every((item) => item !== null)
  );
};

export const repairDeliveryChecklistSchema = z
  .object({
    devicePowersOn: z.boolean().nullable(),
    basicFunctionsChecked: z.boolean().nullable(),
    accessoriesMatched: z.boolean().nullable(),
    appearanceReviewed: z.boolean().nullable(),
    warrantyCardIssued: z.boolean().nullable(),
  })
  .strict();

export const repairCompletionChecklistSchema = z
  .array(
    z
      .object({
        orderItemId: z.string().uuid(),
        completed: z.boolean(),
      })
      .strict(),
  )
  .min(1)
  .max(100)
  .superRefine((items, context) => {
    const ids = items.map(({ orderItemId }) => orderItemId);
    if (new Set(ids).size !== ids.length) {
      context.addIssue({
        code: "custom",
        message: "Каждую строку ремонта можно отметить только один раз.",
        path: ["items"],
      });
    }
  });

export const isRepairCompletionChecklistComplete = (
  value: unknown,
  orderItemIds: readonly string[],
): boolean => {
  if (orderItemIds.length === 0) return true;
  const parsed = repairCompletionChecklistSchema.safeParse(value);
  if (!parsed.success || parsed.data.length !== orderItemIds.length)
    return false;
  const completedIds = new Set(
    parsed.data.map(({ orderItemId }) => orderItemId),
  );
  return orderItemIds.every((id) => completedIds.has(id));
};

export type RepairIntakeChecklist = z.infer<typeof repairIntakeChecklistSchema>;
export type RepairDeliveryChecklist = z.infer<
  typeof repairDeliveryChecklistSchema
>;
export type RepairCompletionChecklist = z.infer<
  typeof repairCompletionChecklistSchema
>;
