import { randomUUID } from "node:crypto";
import type {
  DetectedDish,
  IndianFoodRecord,
  MacroTotals,
  MealItemDraft,
} from "../types";

export const OIL_KCAL_PER_TBSP = 120;
export const OIL_FAT_G_PER_TBSP = 13.5;

function roundInt(value: number): number {
  return Math.round(value);
}

function roundOneDecimal(value: number): number {
  return Math.round(value * 10) / 10;
}

export function scaleMatchedDish(
  dish: DetectedDish,
  record: IndianFoodRecord,
  itemId: string = randomUUID()
): MealItemDraft {
  const factor = dish.estimatedGrams / 100;
  const shouldAddOil =
    record.includesOilOrTadka === false && dish.estimatedOilOrGheeTbsp > 0;
  const addedOilGheeTbsp = shouldAddOil ? dish.estimatedOilOrGheeTbsp : 0;

  const calories =
    record.caloriesPer100g * factor + addedOilGheeTbsp * OIL_KCAL_PER_TBSP;
  const proteinG = record.proteinPer100g * factor;
  const carbsG = record.carbsPer100g * factor;
  const fatG =
    record.fatPer100g * factor + addedOilGheeTbsp * OIL_FAT_G_PER_TBSP;
  const fiberG = record.fiberPer100g * factor;

  return {
    itemId,
    foodId: record.foodId,
    name: record.name,
    unit: dish.estimatedUnit,
    quantity: dish.estimatedQty,
    grams: dish.estimatedGrams,
    addedOilGheeTbsp,
    calories: roundInt(calories),
    proteinG: roundOneDecimal(proteinG),
    carbsG: roundOneDecimal(carbsG),
    fatG: roundOneDecimal(fatG),
    fiberG: roundOneDecimal(fiberG),
    source: "ifct_verified",
    confidence: dish.confidence,
    includesOilOrTadka: record.includesOilOrTadka,
  };
}

export function buildFallbackDraft(
  dish: DetectedDish,
  itemId: string = randomUUID()
): MealItemDraft {
  return {
    itemId,
    foodId: null,
    name: dish.name,
    unit: dish.estimatedUnit,
    quantity: dish.estimatedQty,
    grams: dish.estimatedGrams,
    addedOilGheeTbsp: dish.estimatedOilOrGheeTbsp,
    calories: roundInt(dish.fallbackMacros.calories),
    proteinG: roundOneDecimal(dish.fallbackMacros.proteinG),
    carbsG: roundOneDecimal(dish.fallbackMacros.carbsG),
    fatG: roundOneDecimal(dish.fallbackMacros.fatG),
    fiberG: roundOneDecimal(dish.fallbackMacros.fiberG),
    source: "ai_estimated",
    confidence: dish.confidence,
    includesOilOrTadka: false,
  };
}

export function sumMacros(items: MealItemDraft[]): MacroTotals {
  let calories = 0;
  let proteinG = 0;
  let carbsG = 0;
  let fatG = 0;
  let fiberG = 0;

  for (const item of items) {
    calories += item.calories;
    proteinG += item.proteinG;
    carbsG += item.carbsG;
    fatG += item.fatG;
    fiberG += item.fiberG;
  }

  return {
    calories: roundInt(calories),
    proteinG: roundOneDecimal(proteinG),
    carbsG: roundOneDecimal(carbsG),
    fatG: roundOneDecimal(fatG),
    fiberG: roundOneDecimal(fiberG),
  };
}
