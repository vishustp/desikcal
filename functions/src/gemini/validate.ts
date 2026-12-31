import { z } from "zod";
import type { DetectedDish } from "../types";

function clampedNumber(min: number, max: number) {
  return z
    .number()
    .finite()
    .transform((value) => Math.min(max, Math.max(min, value)));
}

const indianUnitSchema = z.enum([
  "katori",
  "bowl",
  "plate",
  "roti",
  "piece",
  "cup",
  "tbsp",
  "g",
]);

const macroTotalsSchema = z.object({
  calories: clampedNumber(0, 5000),
  proteinG: clampedNumber(0, 500),
  carbsG: clampedNumber(0, 500),
  fatG: clampedNumber(0, 500),
  fiberG: clampedNumber(0, 500),
});

const detectedDishSchema = z.object({
  name: z.string().trim().min(1),
  regionalAliases: z.array(z.string()),
  estimatedUnit: indianUnitSchema,
  estimatedQty: clampedNumber(0.1, 50),
  estimatedGrams: clampedNumber(1, 2000),
  cookingStyle: z.string(),
  estimatedOilOrGheeTbsp: clampedNumber(0, 10),
  confidence: clampedNumber(0, 1),
  isNonFood: z.boolean(),
  fallbackMacros: macroTotalsSchema,
});

const geminiPayloadSchema = z.array(detectedDishSchema);

export function validateGeminiPayload(raw: unknown): DetectedDish[] {
  return geminiPayloadSchema.parse(raw);
}
