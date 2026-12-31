import { matchIndianFood } from "../../functions/src/nutrition/ifctIndex";
import {
  buildFallbackDraft,
  scaleMatchedDish,
  sumMacros,
} from "../../functions/src/nutrition/scaler";
import { validateGeminiPayload } from "../../functions/src/gemini/validate";
import type {
  AnalyzeMealResponse,
  DietaryType,
  MealItemDraft,
  MealSlot,
} from "../../functions/src/types";
import { verifyFirebaseIdToken } from "./auth";

export interface Env {
  GEMINI_API_KEY: string;
  FIREBASE_PROJECT_ID: string;
  GEMINI_MODEL?: string;
  DAILY_SCAN_LIMIT?: string;
  QUOTA_KV?: KVNamespace;
}

export interface AnalyzeWorkerRequest {
  mealId: string;
  imageBase64: string;
  mimeType?: string;
  mealSlot: MealSlot;
  dietaryPref: DietaryType;
}

const DEFAULT_MODEL = "gemini-flash-latest";
const FALLBACK_MODELS = ["gemini-3.5-flash-lite", "gemini-2.0-flash"];
const DEFAULT_QUOTA_LIMIT = 20;
const EMPTY_MACROS = { calories: 0, proteinG: 0, carbsG: 0, fatG: 0, fiberG: 0 };

const SYSTEM_INSTRUCTION = [
  "You are an expert Indian nutritionist and visual food recognition assistant for the DesiKcal app.",
  "Analyze the meal photo carefully and identify every distinct food item visible on the plate, thali, bowl, or table.",
  "Decompose thalis and combo plates into separate dishes (e.g., Dal Tadka, Steamed Rice, Roti, Aloo Gobi, Raita).",
  "Estimate portions in Indian household units: katori, bowl, plate, roti, piece, cup, tbsp, or g, along with estimated grams.",
  "Inspect closely for visible tadka, floating oil, ghee gloss, butter, cream, or deep-frying and estimate visible added oil/ghee in tablespoons.",
  "Provide Hinglish/regional aliases to aid database matching.",
  "Set isNonFood: true for non-edible objects, empty plates, selfies, documents, or photos with no food.",
  "Respond strictly with a JSON array matching the provided schema.",
].join("\n");

const RESPONSE_SCHEMA = {
  type: "ARRAY",
  items: {
    type: "OBJECT",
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
      name: { type: "STRING" },
      regionalAliases: { type: "ARRAY", items: { type: "STRING" } },
      estimatedUnit: {
        type: "STRING",
        enum: ["katori", "bowl", "plate", "roti", "piece", "cup", "tbsp", "g"],
      },
      estimatedQty: { type: "NUMBER" },
      estimatedGrams: { type: "NUMBER" },
      cookingStyle: { type: "STRING" },
      estimatedOilOrGheeTbsp: { type: "NUMBER" },
      confidence: { type: "NUMBER" },
      isNonFood: { type: "BOOLEAN" },
      fallbackMacros: {
        type: "OBJECT",
        required: ["calories", "proteinG", "carbsG", "fatG", "fiberG"],
        properties: {
          calories: { type: "NUMBER" },
          proteinG: { type: "NUMBER" },
          carbsG: { type: "NUMBER" },
          fatG: { type: "NUMBER" },
          fiberG: { type: "NUMBER" },
        },
      },
    },
  },
};

function getIstDateKey(now = new Date()): string {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Kolkata",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(now);
}

const memoryQuota = new Map<string, number>();

async function checkAndIncrementWorkerQuota(
  env: Env,
  uid: string,
  dateKey: string,
  limit: number
): Promise<{ allowed: boolean; used: number; limit: number }> {
  const key = `quota:${uid}:${dateKey}`;
  if (env.QUOTA_KV) {
    const raw = await env.QUOTA_KV.get(key);
    const current = raw ? Number(raw) : 0;
    const safeCurrent = Number.isFinite(current) && current >= 0 ? current : 0;
    if (safeCurrent >= limit) {
      return { allowed: false, used: safeCurrent, limit };
    }
    const next = safeCurrent + 1;
    await env.QUOTA_KV.put(key, String(next), { expirationTtl: 60 * 60 * 48 });
    return { allowed: true, used: next, limit };
  }

  const current = memoryQuota.get(key) ?? 0;
  if (current >= limit) {
    return { allowed: false, used: current, limit };
  }
  const next = current + 1;
  memoryQuota.set(key, next);
  return { allowed: true, used: next, limit };
}

async function callGeminiRest(
  env: Env,
  imageBase64: string,
  mimeType: string,
  mealSlot: MealSlot,
  dietaryPref: DietaryType,
  modelOverride?: string
): Promise<unknown> {
  const model = modelOverride || env.GEMINI_MODEL || DEFAULT_MODEL;
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
    model
  )}:generateContent?key=${encodeURIComponent(env.GEMINI_API_KEY)}`;

  const prompt = [
    `Meal slot: ${mealSlot}`,
    `User dietary preference: ${dietaryPref}`,
    "Identify all distinct food items in this photo using Indian household units and realistic gram weights.",
    "Include any visible ghee, butter, oil, or tadka estimates.",
    "If the image does not contain food, return an array with a single entry marked isNonFood: true.",
  ].join("\n");

  const response = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      systemInstruction: { parts: [{ text: SYSTEM_INSTRUCTION }] },
      contents: [
        {
          parts: [
            { text: prompt },
            { inlineData: { mimeType, data: imageBase64 } },
          ],
        },
      ],
      generationConfig: {
        responseMimeType: "application/json",
        responseSchema: RESPONSE_SCHEMA,
        temperature: 0.2,
      },
    }),
  });

  if (!response.ok) {
    const errText = await response.text();
    throw new Error(`Gemini API error (${response.status}): ${errText}`);
  }

  const data = (await response.json()) as {
    candidates?: Array<{
      content?: { parts?: Array<{ text?: string }> };
    }>;
  };
  const text = data.candidates?.[0]?.content?.parts?.[0]?.text;
  if (!text) {
    throw new Error("Empty response from Gemini API");
  }
  return JSON.parse(text);
}

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json",
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Headers": "Authorization, Content-Type",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    },
  });
}

export interface WorkerDeps {
  verifyToken?: (token: string, projectId: string) => Promise<string>;
  detectDishes?: (
    env: Env,
    imageBase64: string,
    mimeType: string,
    mealSlot: MealSlot,
    dietaryPref: DietaryType,
    modelOverride?: string
  ) => Promise<unknown>;
}

export async function handleWorkerRequest(
  request: Request,
  env: Env,
  deps: WorkerDeps = {}
): Promise<Response> {
  if (request.method === "OPTIONS") {
    return new Response(null, {
      status: 204,
      headers: {
        "Access-Control-Allow-Origin": "*",
        "Access-Control-Allow-Headers": "Authorization, Content-Type",
        "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
      },
    });
  }

  const url = new URL(request.url);
  if (url.pathname === "/health" && request.method === "GET") {
    return jsonResponse({ status: "ok", service: "desikcal-worker" });
  }

  if (url.pathname !== "/analyzeMealPhoto" || request.method !== "POST") {
    return jsonResponse({ error: "Not found" }, 404);
  }

  const authHeader = request.headers.get("Authorization") ?? "";
  if (!authHeader.startsWith("Bearer ")) {
    return jsonResponse({ error: "Authentication required." }, 401);
  }
  const idToken = authHeader.slice("Bearer ".length).trim();

  let uid: string;
  try {
    const verify = deps.verifyToken ?? verifyFirebaseIdToken;
    uid = await verify(idToken, env.FIREBASE_PROJECT_ID);
  } catch {
    return jsonResponse({ error: "Invalid or expired auth token." }, 401);
  }

  let body: AnalyzeWorkerRequest;
  try {
    body = (await request.json()) as AnalyzeWorkerRequest;
  } catch {
    return jsonResponse({ error: "Invalid JSON body." }, 400);
  }

  if (!body.mealId || !body.imageBase64 || !body.mealSlot || !body.dietaryPref) {
    return jsonResponse({ error: "Missing required request fields." }, 400);
  }

  const parsedLimit = Number(env.DAILY_SCAN_LIMIT);
  const quotaLimit =
    Number.isFinite(parsedLimit) && parsedLimit > 0
      ? Math.floor(parsedLimit)
      : DEFAULT_QUOTA_LIMIT;

  const quota = await checkAndIncrementWorkerQuota(
    env,
    uid,
    getIstDateKey(),
    quotaLimit
  );
  if (!quota.allowed) {
    return jsonResponse(
      {
        error: "Daily AI scan limit reached. Try again tomorrow or log manually.",
        code: "resource-exhausted",
      },
      429
    );
  }

  const detect = deps.detectDishes ?? callGeminiRest;
  const mimeType = body.mimeType || "image/jpeg";
  const primaryModel = env.GEMINI_MODEL || DEFAULT_MODEL;
  const modelCandidates = deps.detectDishes
    ? [primaryModel, primaryModel]
    : [primaryModel, ...FALLBACK_MODELS.filter((m) => m !== primaryModel)];

  let rawDishes: unknown;
  let lastErr: unknown;
  let succeeded = false;
  for (const modelCandidate of modelCandidates) {
    try {
      rawDishes = await detect(
        env,
        body.imageBase64,
        mimeType,
        body.mealSlot,
        body.dietaryPref,
        modelCandidate
      );
      succeeded = true;
      break;
    } catch (err) {
      lastErr = err;
      const msg = err instanceof Error ? err.message : String(err);
      console.error(`analyzeMealPhoto Gemini attempt failed (${modelCandidate}):`, msg.slice(0, 200));
    }
  }

  if (!succeeded) {
    const detail =
      lastErr instanceof Error
        ? lastErr.message.slice(0, 300)
        : String(lastErr).slice(0, 300);
    return jsonResponse(
      {
        error: "Could not analyze photo right now. Please retry or log manually.",
        code: "internal",
        detail,
      },
      502
    );
  }

  let dishes;
  try {
    dishes = validateGeminiPayload(rawDishes);
  } catch {
    return jsonResponse(
      { error: "Invalid nutrition response from AI.", code: "internal" },
      502
    );
  }

  if (dishes.length === 0 || dishes.every((d) => d.isNonFood)) {
    const nonFood: AnalyzeMealResponse = {
      mealId: body.mealId,
      isNonFood: true,
      items: [],
      totals: { ...EMPTY_MACROS },
      quotaUsed: quota.used,
      quotaLimit: quota.limit,
    };
    return jsonResponse(nonFood);
  }

  const items: MealItemDraft[] = dishes
    .filter((d) => !d.isNonFood)
    .map((dish, idx) => {
      const matched = matchIndianFood(dish.name, dish.regionalAliases);
      const itemId = `${body.mealId}_${idx}`;
      return matched
        ? scaleMatchedDish(dish, matched, itemId)
        : buildFallbackDraft(dish, itemId);
    });

  const payload: AnalyzeMealResponse = {
    mealId: body.mealId,
    isNonFood: false,
    items,
    totals: sumMacros(items),
    quotaUsed: quota.used,
    quotaLimit: quota.limit,
  };

  return jsonResponse(payload);
}

export default {
  fetch(request: Request, env: Env): Promise<Response> {
    return handleWorkerRequest(request, env);
  },
};
