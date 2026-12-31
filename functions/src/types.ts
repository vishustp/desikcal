export type IndianUnit =
  | "katori"
  | "bowl"
  | "plate"
  | "roti"
  | "piece"
  | "cup"
  | "tbsp"
  | "g";

export type DietaryType =
  | "veg"
  | "eggetarian"
  | "non_veg"
  | "vegan"
  | "jain";

export type MealSlot = "breakfast" | "lunch" | "dinner" | "snack";

export type NutritionSource = "ifct_verified" | "ai_estimated";

export type MacroTotals = {
  calories: number;
  proteinG: number;
  carbsG: number;
  fatG: number;
  fiberG: number;
};

export type IndianFoodRecord = {
  foodId: string;
  name: string;
  aliases: string[];
  category: string;
  dietaryType: DietaryType;
  caloriesPer100g: number;
  proteinPer100g: number;
  carbsPer100g: number;
  fatPer100g: number;
  fiberPer100g: number;
  defaultUnit: IndianUnit;
  defaultUnitGrams: number;
  includesOilOrTadka: boolean;
};

export type DetectedDish = {
  name: string;
  regionalAliases: string[];
  estimatedUnit: IndianUnit;
  estimatedQty: number;
  estimatedGrams: number;
  cookingStyle: string;
  estimatedOilOrGheeTbsp: number;
  confidence: number;
  isNonFood: boolean;
  fallbackMacros: MacroTotals;
};

export type MealItemDraft = {
  itemId: string;
  foodId: string | null;
  name: string;
  unit: IndianUnit;
  quantity: number;
  grams: number;
  addedOilGheeTbsp: number;
  calories: number;
  proteinG: number;
  carbsG: number;
  fatG: number;
  fiberG: number;
  source: NutritionSource;
  confidence: number;
  includesOilOrTadka: boolean;
};

export type AnalyzeMealRequest = {
  mealId: string;
  storagePath: string;
  mealSlot: MealSlot;
  dietaryPref: DietaryType;
};

export type AnalyzeMealResponse = {
  mealId: string;
  isNonFood: boolean;
  items: MealItemDraft[];
  totals: MacroTotals;
  quotaUsed: number;
  quotaLimit: number;
};
