import { describe, expect, it, vi } from "vitest";
import { HttpsError } from "firebase-functions/v2/https";
import {
  handleAnalyzeMealPhoto,
  handleDeleteUserAccount,
  type AnalyzeDeps,
  type DeleteAccountDeps,
} from "./index";
import type { AnalyzeMealRequest, DetectedDish } from "./types";

function makeRequest(overrides: Partial<AnalyzeMealRequest> = {}): AnalyzeMealRequest {
  return {
    mealId: "meal-123",
    storagePath: "users/u1/meals/photo.jpg",
    mealSlot: "lunch",
    dietaryPref: "veg",
    ...overrides,
  };
}

function makeDish(overrides: Partial<DetectedDish> = {}): DetectedDish {
  return {
    name: "Dal Tadka",
    regionalAliases: ["yellow dal", "arhar dal"],
    estimatedUnit: "katori",
    estimatedQty: 1,
    estimatedGrams: 150,
    cookingStyle: "tempered",
    estimatedOilOrGheeTbsp: 0.5,
    confidence: 0.92,
    isNonFood: false,
    fallbackMacros: {
      calories: 180,
      proteinG: 8,
      carbsG: 21,
      fatG: 6,
      fiberG: 5,
    },
    ...overrides,
  };
}

function makeDeps(overrides: Partial<AnalyzeDeps> = {}): AnalyzeDeps {
  return {
    checkQuota: vi.fn(async () => ({ allowed: true, used: 1, limit: 20 })),
    readImageBytes: vi.fn(async () => Buffer.from("fake-image-bytes")),
    detectDishes: vi.fn(async () => [makeDish()]),
    now: () => new Date("2026-12-31T08:00:00Z"),
    ...overrides,
  };
}

describe("handleAnalyzeMealPhoto", () => {
  it("throws unauthenticated when authUid is null", async () => {
    const deps = makeDeps();

    await expect(
      handleAnalyzeMealPhoto({
        authUid: null,
        data: makeRequest(),
        deps,
      })
    ).rejects.toMatchObject({
      code: "unauthenticated",
    } satisfies Partial<HttpsError>);

    expect(deps.checkQuota).not.toHaveBeenCalled();
    expect(deps.readImageBytes).not.toHaveBeenCalled();
    expect(deps.detectDishes).not.toHaveBeenCalled();
  });

  it("throws permission-denied for cross-user storagePath before side effects", async () => {
    const deps = makeDeps();

    await expect(
      handleAnalyzeMealPhoto({
        authUid: "u1",
        data: makeRequest({ storagePath: "users/other/meals/1.jpg" }),
        deps,
      })
    ).rejects.toMatchObject({
      code: "permission-denied",
    } satisfies Partial<HttpsError>);

    expect(deps.checkQuota).not.toHaveBeenCalled();
    expect(deps.readImageBytes).not.toHaveBeenCalled();
    expect(deps.detectDishes).not.toHaveBeenCalled();
  });

  it("throws permission-denied for path traversal storagePath before side effects", async () => {
    const deps = makeDeps();

    await expect(
      handleAnalyzeMealPhoto({
        authUid: "u1",
        data: makeRequest({ storagePath: "users/u1/meals/../other/1.jpg" }),
        deps,
      })
    ).rejects.toMatchObject({
      code: "permission-denied",
    } satisfies Partial<HttpsError>);

    expect(deps.checkQuota).not.toHaveBeenCalled();
    expect(deps.readImageBytes).not.toHaveBeenCalled();
    expect(deps.detectDishes).not.toHaveBeenCalled();
  });

  it("throws resource-exhausted when quota is exceeded before calling detectDishes", async () => {
    const deps = makeDeps({
      checkQuota: vi.fn(async () => ({ allowed: false, used: 20, limit: 20 })),
    });

    await expect(
      handleAnalyzeMealPhoto({
        authUid: "u1",
        data: makeRequest(),
        deps,
      })
    ).rejects.toMatchObject({
      code: "resource-exhausted",
    } satisfies Partial<HttpsError>);

    expect(deps.readImageBytes).not.toHaveBeenCalled();
    expect(deps.detectDishes).not.toHaveBeenCalled();
  });

  it("returns isNonFood: true and empty items when all detections are non-food", async () => {
    const deps = makeDeps({
      detectDishes: vi.fn(async () => [
        makeDish({
          name: "Coffee Mug",
          isNonFood: true,
          fallbackMacros: {
            calories: 0,
            proteinG: 0,
            carbsG: 0,
            fatG: 0,
            fiberG: 0,
          },
        }),
      ]),
    });

    const result = await handleAnalyzeMealPhoto({
      authUid: "u1",
      data: makeRequest(),
      deps,
    });

    expect(result).toEqual({
      mealId: "meal-123",
      isNonFood: true,
      items: [],
      totals: {
        calories: 0,
        proteinG: 0,
        carbsG: 0,
        fatG: 0,
        fiberG: 0,
      },
      quotaUsed: 1,
      quotaLimit: 20,
    });
  });

  it("maps mixed IFCT match and unknown dish with accurate totals", async () => {
    const deps = makeDeps({
      detectDishes: vi.fn(async () => [
        // Exact IFCT match: dal_tadka (118 kcal, 5.4P, 14.2C, 4.2F, 3.5Fi per 100g, includesOilOrTadka: true)
        // 150g => 177 kcal, 8.1P, 21.3C, 6.3F, 5.3Fi
        makeDish({
          name: "Dal Tadka",
          regionalAliases: ["yellow dal"],
          estimatedGrams: 150,
          estimatedOilOrGheeTbsp: 0.5,
        }),
        // Unknown dish => fallbackMacros
        makeDish({
          name: "Mystery Fusion Bowl XYZ",
          regionalAliases: ["chef special fusion zzz"],
          estimatedUnit: "bowl",
          estimatedQty: 1,
          estimatedGrams: 200,
          estimatedOilOrGheeTbsp: 0,
          confidence: 0.65,
          fallbackMacros: {
            calories: 320,
            proteinG: 12.5,
            carbsG: 40,
            fatG: 10.2,
            fiberG: 4.1,
          },
        }),
      ]),
    });

    const result = await handleAnalyzeMealPhoto({
      authUid: "u1",
      data: makeRequest(),
      deps,
    });

    expect(result.isNonFood).toBe(false);
    expect(result.mealId).toBe("meal-123");
    expect(result.quotaUsed).toBe(1);
    expect(result.quotaLimit).toBe(20);
    expect(result.items).toHaveLength(2);

    const [matched, fallback] = result.items;
    expect(matched.source).toBe("ifct_verified");
    expect(matched.foodId).toBe("dal_tadka");
    expect(matched.calories).toBe(177);
    expect(matched.proteinG).toBe(8.1);
    expect(matched.carbsG).toBe(21.3);
    expect(matched.fatG).toBe(6.3);
    expect(matched.fiberG).toBe(5.3);

    expect(fallback.source).toBe("ai_estimated");
    expect(fallback.foodId).toBeNull();
    expect(fallback.name).toBe("Mystery Fusion Bowl XYZ");
    expect(fallback.calories).toBe(320);

    expect(result.totals).toEqual({
      calories: 497,
      proteinG: 20.6,
      carbsG: 61.3,
      fatG: 16.5,
      fiberG: 9.4,
    });
  });

  it("retries once on transient Gemini error and succeeds on attempt 2", async () => {
    const detectDishes = vi
      .fn<AnalyzeDeps["detectDishes"]>()
      .mockRejectedValueOnce(new Error("503 Service Unavailable"))
      .mockResolvedValueOnce([makeDish()]);

    const deps = makeDeps({ detectDishes });

    const result = await handleAnalyzeMealPhoto({
      authUid: "u1",
      data: makeRequest(),
      deps,
    });

    expect(detectDishes).toHaveBeenCalledTimes(2);
    expect(result.isNonFood).toBe(false);
    expect(result.items).toHaveLength(1);
    expect(result.items[0].foodId).toBe("dal_tadka");
  });

  it("uses IST (Asia/Kolkata) dateKey when checking quota", async () => {
    const checkQuota = vi.fn(async () => ({ allowed: true, used: 1, limit: 20 }));
    // 2026-12-31T20:00:00Z is 2027-01-01T01:30:00+05:30 in IST
    const deps = makeDeps({
      checkQuota,
      now: () => new Date("2026-12-31T20:00:00Z"),
    });

    await handleAnalyzeMealPhoto({
      authUid: "u1",
      data: makeRequest(),
      deps,
    });

    expect(checkQuota).toHaveBeenCalledWith("u1", "2027-01-01");
  });
});

describe("handleDeleteUserAccount", () => {
  it("throws unauthenticated when authUid is null", async () => {
    const deps: DeleteAccountDeps = {
      deleteFirestoreData: vi.fn(async () => undefined),
      deleteStoragePrefix: vi.fn(async () => undefined),
      deleteAuthUser: vi.fn(async () => undefined),
    };

    await expect(
      handleDeleteUserAccount({ authUid: null, deps })
    ).rejects.toMatchObject({
      code: "unauthenticated",
    } satisfies Partial<HttpsError>);

    expect(deps.deleteFirestoreData).not.toHaveBeenCalled();
    expect(deps.deleteStoragePrefix).not.toHaveBeenCalled();
    expect(deps.deleteAuthUser).not.toHaveBeenCalled();
  });

  it("invokes all cleanup callbacks for authenticated user", async () => {
    const deps: DeleteAccountDeps = {
      deleteFirestoreData: vi.fn(async () => undefined),
      deleteStoragePrefix: vi.fn(async () => undefined),
      deleteAuthUser: vi.fn(async () => undefined),
    };

    const result = await handleDeleteUserAccount({ authUid: "u1", deps });

    expect(result).toEqual({ deleted: true });
    expect(deps.deleteFirestoreData).toHaveBeenCalledWith("u1");
    expect(deps.deleteStoragePrefix).toHaveBeenCalledWith("u1");
    expect(deps.deleteAuthUser).toHaveBeenCalledWith("u1");
  });
});
