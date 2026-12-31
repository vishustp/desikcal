import { describe, expect, it } from "vitest";
import type { DetectedDish, IndianFoodRecord } from "../types";
import {
  OIL_FAT_G_PER_TBSP,
  OIL_KCAL_PER_TBSP,
  buildFallbackDraft,
  scaleMatchedDish,
  sumMacros,
} from "./scaler";

const baseDish: DetectedDish = {
  name: "Dal Tadka",
  regionalAliases: ["Tadka Dal"],
  estimatedUnit: "katori",
  estimatedQty: 1.5,
  estimatedGrams: 225,
  cookingStyle: "tempered",
  estimatedOilOrGheeTbsp: 1,
  confidence: 0.92,
  isNonFood: false,
  fallbackMacros: {
    calories: 300,
    proteinG: 12,
    carbsG: 35,
    fatG: 12,
    fiberG: 6,
  },
};

const baseRecord: IndianFoodRecord = {
  foodId: "ifct-dal-plain",
  name: "Moong Dal (Boiled)",
  aliases: ["dal"],
  category: "lentils",
  dietaryType: "vegan",
  caloriesPer100g: 100,
  proteinPer100g: 6.2,
  carbsPer100g: 16.4,
  fatPer100g: 1.2,
  fiberPer100g: 3.1,
  defaultUnit: "katori",
  defaultUnitGrams: 150,
  includesOilOrTadka: false,
};

describe("scaler", () => {
  it("exports expected oil constants", () => {
    expect(OIL_KCAL_PER_TBSP).toBe(120);
    expect(OIL_FAT_G_PER_TBSP).toBe(13.5);
  });

  it("scales per-100g macros accurately to 225g with no oil", () => {
    const dish: DetectedDish = { ...baseDish, estimatedOilOrGheeTbsp: 0 };
    const draft = scaleMatchedDish(dish, baseRecord, "item-1");

    expect(draft).toEqual({
      itemId: "item-1",
      foodId: "ifct-dal-plain",
      name: "Moong Dal (Boiled)",
      unit: "katori",
      quantity: 1.5,
      grams: 225,
      addedOilGheeTbsp: 0,
      calories: 225,
      proteinG: 14,
      carbsG: 36.9,
      fatG: 2.7,
      fiberG: 7,
      source: "ifct_verified",
      confidence: 0.92,
      includesOilOrTadka: false,
    });
  });

  it("adds 120 kcal and 13.5g fat per tbsp oil when record does not include oil/tadka", () => {
    const dish: DetectedDish = { ...baseDish, estimatedOilOrGheeTbsp: 1.5 };
    const draft = scaleMatchedDish(dish, baseRecord, "item-2");

    // 225 + 1.5 * 120 = 405 kcal; 2.7 + 1.5 * 13.5 = 22.95 -> 23.0 g fat
    expect(draft.addedOilGheeTbsp).toBe(1.5);
    expect(draft.calories).toBe(405);
    expect(draft.fatG).toBe(23);
    expect(draft.proteinG).toBe(14);
    expect(draft.carbsG).toBe(36.9);
    expect(draft.fiberG).toBe(7);
    expect(draft.source).toBe("ifct_verified");
    expect(draft.includesOilOrTadka).toBe(false);
  });

  it("does NOT double-count oil/ghee when record.includesOilOrTadka is true", () => {
    const recordWithTadka: IndianFoodRecord = {
      ...baseRecord,
      foodId: "ifct-dal-tadka",
      includesOilOrTadka: true,
    };
    const dish: DetectedDish = { ...baseDish, estimatedOilOrGheeTbsp: 2 };
    const draft = scaleMatchedDish(dish, recordWithTadka, "item-3");

    expect(draft.addedOilGheeTbsp).toBe(0);
    expect(draft.calories).toBe(225);
    expect(draft.fatG).toBe(2.7);
    expect(draft.includesOilOrTadka).toBe(true);
    expect(draft.source).toBe("ifct_verified");
  });

  it("generates an itemId when not provided", () => {
    const draft = scaleMatchedDish(baseDish, baseRecord);
    expect(draft.itemId.length).toBeGreaterThan(0);
  });

  it("buildFallbackDraft tags source ai_estimated and foodId null", () => {
    const draft = buildFallbackDraft(baseDish, "fb-1");

    expect(draft).toEqual({
      itemId: "fb-1",
      foodId: null,
      name: "Dal Tadka",
      unit: "katori",
      quantity: 1.5,
      grams: 225,
      addedOilGheeTbsp: 1,
      calories: 300,
      proteinG: 12,
      carbsG: 35,
      fatG: 12,
      fiberG: 6,
      source: "ai_estimated",
      confidence: 0.92,
      includesOilOrTadka: false,
    });
  });

  it("sumMacros aggregates totals accurately", () => {
    const a = scaleMatchedDish(
      { ...baseDish, estimatedOilOrGheeTbsp: 0 },
      baseRecord,
      "a"
    );
    const b = buildFallbackDraft(baseDish, "b");

    expect(sumMacros([a, b])).toEqual({
      calories: 525,
      proteinG: 26,
      carbsG: 71.9,
      fatG: 14.7,
      fiberG: 13,
    });
  });

  it("sumMacros returns zeroes for empty array", () => {
    expect(sumMacros([])).toEqual({
      calories: 0,
      proteinG: 0,
      carbsG: 0,
      fatG: 0,
      fiberG: 0,
    });
  });
});
