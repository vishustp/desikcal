import { Type, type Schema } from "@google/genai";
import type { DietaryType, MealSlot } from "../types";

export const INDIAN_MEAL_SYSTEM_INSTRUCTION = [
  "You are an expert Indian nutritionist and visual food recognition assistant for the DesiKcal app.",
  "Analyze the meal photo carefully and identify every distinct food item visible on the plate, thali, bowl, or table.",
  "",
  "Domain rules for Indian cuisine:",
  "- Decompose thalis and combo plates into separate dishes (e.g., Dal Tadka, Steamed Rice, Phulka Roti, Aloo Gobi, Raita, Pickle).",
  "- Recognize regional and Hinglish names across North, South, East, and West Indian cuisines: dals, sabzis, curries, korma, paneer dishes, roti/chapati/phulka/paratha/naan/bhakri/thepla, idli/dosa/uttapam/vada/sambar/chutney, poha/upma, biryani/pulao/khichdi, chaat/samosa/pakora/vada pav, sweets/mithai, chai/lassi, and street food.",
  "- Estimate portion sizes in authentic Indian household units: katori, bowl, plate, roti, piece, cup, tbsp, or g, along with estimated grams.",
  "- Inspect closely for visible tadka, floating oil, ghee gloss on rotis/parathas/dals, butter on naan/pav bhaji, cream, or deep-frying; estimate visible added oil or ghee in tablespoons (`estimatedOilOrGheeTbsp`).",
  "- Provide `regionalAliases` with common English/Hindi/Hinglish/regional variants to aid database matching.",
  "- Set `isNonFood: true` for non-edible objects, empty plates, selfies, documents, or photos with no recognizable food (return zeroed `fallbackMacros` in that case).",
  "- Return realistic `fallbackMacros` (calories, proteinG, carbsG, fatG, fiberG) for the entire estimated portion of each dish, including cooking oil/ghee.",
  "- Set `confidence` between 0 and 1 based on visual clarity and occlusion.",
  "- Respond strictly with a JSON array matching the provided schema.",
].join("\n");

export function buildMealUserPrompt(
  mealSlot: MealSlot,
  dietaryPref: DietaryType
): string {
  return [
    `Meal slot: ${mealSlot}`,
    `User dietary preference: ${dietaryPref}`,
    "Identify all distinct food items in this photo using Indian household units and realistic gram weights.",
    "Include any visible ghee, butter, oil, or tadka estimates.",
    "If the image does not contain food, return an array with a single entry marked isNonFood: true.",
  ].join("\n");
}

export const DETECTED_DISH_RESPONSE_SCHEMA: Schema = {
  type: Type.ARRAY,
  items: {
    type: Type.OBJECT,
    required: [
      "name",
      "regionalAliases",
      "estimatedUnit",
      "estimatedQty",
      "estimatedGrams",
      "cookingStyle",
      "estimatedOilOrGheeTbsp",
      "confidence",
      "isNonFood",
      "fallbackMacros",
    ],
    properties: {
      name: {
        type: Type.STRING,
        description: "Common canonical name of the Indian dish or food item.",
      },
      regionalAliases: {
        type: Type.ARRAY,
        items: { type: Type.STRING },
        description: "Alternative Hinglish, Hindi, or regional names for the dish.",
      },
      estimatedUnit: {
        type: Type.STRING,
        enum: ["katori", "bowl", "plate", "roti", "piece", "cup", "tbsp", "g"],
        description: "Best-fitting Indian household serving unit.",
      },
      estimatedQty: {
        type: Type.NUMBER,
        description: "Estimated number of serving units (e.g., 1.5 katori, 2 roti).",
      },
      estimatedGrams: {
        type: Type.NUMBER,
        description: "Total estimated edible weight of the portion in grams.",
      },
      cookingStyle: {
        type: Type.STRING,
        description: "Cooking method such as tempered, steamed, shallow-fried, deep-fried, tandoor, or raw.",
      },
      estimatedOilOrGheeTbsp: {
        type: Type.NUMBER,
        description: "Estimated tablespoons of visible oil, ghee, butter, or tadka added.",
      },
      confidence: {
        type: Type.NUMBER,
        description: "Confidence score from 0.0 to 1.0.",
      },
      isNonFood: {
        type: Type.BOOLEAN,
        description: "True if the item or image is not food.",
      },
      fallbackMacros: {
        type: Type.OBJECT,
        required: ["calories", "proteinG", "carbsG", "fatG", "fiberG"],
        properties: {
          calories: { type: Type.NUMBER },
          proteinG: { type: Type.NUMBER },
          carbsG: { type: Type.NUMBER },
          fatG: { type: Type.NUMBER },
          fiberG: { type: Type.NUMBER },
        },
      },
    },
  },
};
