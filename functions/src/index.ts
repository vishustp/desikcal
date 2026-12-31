import { getApps, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { detectDishesWithGemini, GEMINI_API_KEY } from "./gemini/client";
import { validateGeminiPayload } from "./gemini/validate";
import { matchIndianFood } from "./nutrition/ifctIndex";
import {
  buildFallbackDraft,
  scaleMatchedDish,
  sumMacros,
} from "./nutrition/scaler";
import {
  checkAndIncrementQuota,
  DEFAULT_DAILY_SCAN_LIMIT,
  type QuotaResult,
} from "./quota/checkQuota";
import type {
  AnalyzeMealRequest,
  AnalyzeMealResponse,
  DietaryType,
  MacroTotals,
  MealSlot,
} from "./types";

const REGION = "asia-south1";
const IST_TIMEZONE = "Asia/Kolkata";

const EMPTY_TOTALS: MacroTotals = {
  calories: 0,
  proteinG: 0,
  carbsG: 0,
  fatG: 0,
  fiberG: 0,
};

export type AnalyzeDeps = {
  checkQuota: (uid: string, dateKey: string) => Promise<QuotaResult>;
  readImageBytes: (storagePath: string) => Promise<Buffer>;
  detectDishes: (
    imageBytes: Buffer,
    mealSlot: MealSlot,
    dietaryPref: DietaryType
  ) => Promise<unknown>;
  now?: () => Date;
};

export type DeleteAccountDeps = {
  deleteFirestoreData: (uid: string) => Promise<void>;
  deleteStoragePrefix: (uid: string) => Promise<void>;
  deleteAuthUser: (uid: string) => Promise<void>;
};

export function formatDateKeyIST(date: Date): string {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: IST_TIMEZONE,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(date);

  const year = parts.find((p) => p.type === "year")?.value;
  const month = parts.find((p) => p.type === "month")?.value;
  const day = parts.find((p) => p.type === "day")?.value;

  return `${year}-${month}-${day}`;
}

function isValidMealStoragePath(authUid: string, storagePath: unknown): storagePath is string {
  if (typeof storagePath !== "string") {
    return false;
  }
  const expectedPrefix = `users/${authUid}/meals/`;
  if (!storagePath.startsWith(expectedPrefix)) {
    return false;
  }
  if (storagePath.includes("..") || storagePath.includes("\\")) {
    return false;
  }
  if (storagePath.length <= expectedPrefix.length) {
    return false;
  }
  return true;
}

async function detectWithRetry(
  detectDishes: AnalyzeDeps["detectDishes"],
  imageBytes: Buffer,
  mealSlot: MealSlot,
  dietaryPref: DietaryType
): Promise<unknown> {
  try {
    return await detectDishes(imageBytes, mealSlot, dietaryPref);
  } catch {
    try {
      return await detectDishes(imageBytes, mealSlot, dietaryPref);
    } catch {
      throw new HttpsError(
        "internal",
        "Could not analyze photo right now. Please retry or log manually."
      );
    }
  }
}

export async function handleAnalyzeMealPhoto(input: {
  authUid: string | null;
  data: AnalyzeMealRequest;
  deps: AnalyzeDeps;
}): Promise<AnalyzeMealResponse> {
  const { authUid, data, deps } = input;

  if (!authUid) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }

  if (!isValidMealStoragePath(authUid, data?.storagePath)) {
    throw new HttpsError("permission-denied", "Invalid storage path.");
  }

  const now = deps.now ? deps.now() : new Date();
  const dateKey = formatDateKeyIST(now);
  const quota = await deps.checkQuota(authUid, dateKey);

  if (!quota.allowed) {
    throw new HttpsError(
      "resource-exhausted",
      "Daily AI scan limit reached. Try again tomorrow or log manually."
    );
  }

  const imageBytes = await deps.readImageBytes(data.storagePath);
  const rawDishes = await detectWithRetry(
    deps.detectDishes,
    imageBytes,
    data.mealSlot,
    data.dietaryPref
  );

  const dishes = validateGeminiPayload(rawDishes);
  const foodDishes = dishes.filter((dish) => !dish.isNonFood);

  if (dishes.length === 0 || foodDishes.length === 0) {
    return {
      mealId: data.mealId,
      isNonFood: true,
      items: [],
      totals: { ...EMPTY_TOTALS },
      quotaUsed: quota.used,
      quotaLimit: quota.limit,
    };
  }

  const items = foodDishes.map((dish) => {
    const matched = matchIndianFood(dish.name, dish.regionalAliases);
    if (matched) {
      return scaleMatchedDish(dish, matched);
    }
    return buildFallbackDraft(dish);
  });

  const totals = sumMacros(items);

  return {
    mealId: data.mealId,
    isNonFood: false,
    items,
    totals,
    quotaUsed: quota.used,
    quotaLimit: quota.limit,
  };
}

export async function handleDeleteUserAccount(input: {
  authUid: string | null;
  deps: DeleteAccountDeps;
}): Promise<{ deleted: true }> {
  const { authUid, deps } = input;

  if (!authUid) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }

  await deps.deleteFirestoreData(authUid);
  await deps.deleteStoragePrefix(authUid);
  await deps.deleteAuthUser(authUid);

  return { deleted: true };
}

function ensureAdminApp() {
  if (getApps().length === 0) {
    initializeApp();
  }
}

export const analyzeMealPhoto = onCall(
  {
    enforceAppCheck: true,
    secrets: [GEMINI_API_KEY],
    region: REGION,
  },
  async (request) => {
    ensureAdminApp();
    const db = getFirestore();
    const bucket = getStorage().bucket();

    return handleAnalyzeMealPhoto({
      authUid: request.auth?.uid ?? null,
      data: request.data as AnalyzeMealRequest,
      deps: {
        checkQuota: (uid, dateKey) =>
          checkAndIncrementQuota(db, uid, dateKey, DEFAULT_DAILY_SCAN_LIMIT),
        readImageBytes: async (storagePath) => {
          const [buffer] = await bucket.file(storagePath).download();
          return buffer;
        },
        detectDishes: (imageBytes, mealSlot, dietaryPref) =>
          detectDishesWithGemini(imageBytes, mealSlot, dietaryPref),
      },
    });
  }
);

export const deleteUserAccount = onCall(
  {
    enforceAppCheck: true,
    region: REGION,
  },
  async (request) => {
    ensureAdminApp();
    const db = getFirestore();
    const bucket = getStorage().bucket();
    const auth = getAuth();

    return handleDeleteUserAccount({
      authUid: request.auth?.uid ?? null,
      deps: {
        deleteFirestoreData: async (uid) => {
          await db.recursiveDelete(db.doc(`users/${uid}`));
          await db.recursiveDelete(db.doc(`usage/${uid}`));
        },
        deleteStoragePrefix: async (uid) => {
          await bucket.deleteFiles({ prefix: `users/${uid}/` });
        },
        deleteAuthUser: async (uid) => {
          await auth.deleteUser(uid);
        },
      },
    });
  }
);
