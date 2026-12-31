import { GoogleGenAI } from "@google/genai";
import { defineSecret } from "firebase-functions/params";
import type { DietaryType, MealSlot } from "../types";
import {
  buildMealUserPrompt,
  DETECTED_DISH_RESPONSE_SCHEMA,
  INDIAN_MEAL_SYSTEM_INSTRUCTION,
} from "./prompt";

export const GEMINI_API_KEY = defineSecret("GEMINI_API_KEY");

export const DEFAULT_GEMINI_MODEL = "gemini-flash-latest";

export async function detectDishesWithGemini(
  imageBytes: Buffer,
  mealSlot: MealSlot,
  dietaryPref: DietaryType,
  mimeType: string = "image/jpeg"
): Promise<unknown> {
  const apiKey = GEMINI_API_KEY.value();
  const model = process.env.GEMINI_MODEL || DEFAULT_GEMINI_MODEL;

  const ai = new GoogleGenAI({ apiKey });

  const response = await ai.models.generateContent({
    model,
    contents: [
      {
        role: "user",
        parts: [
          {
            inlineData: {
              data: imageBytes.toString("base64"),
              mimeType,
            },
          },
          {
            text: buildMealUserPrompt(mealSlot, dietaryPref),
          },
        ],
      },
    ],
    config: {
      systemInstruction: INDIAN_MEAL_SYSTEM_INSTRUCTION,
      responseMimeType: "application/json",
      responseSchema: DETECTED_DISH_RESPONSE_SCHEMA,
      temperature: 0.2,
    },
  });

  const text = response.text?.trim();
  if (!text) {
    throw new Error("Gemini returned an empty response.");
  }

  return JSON.parse(text) as unknown;
}
