import { describe, expect, it, vi } from "vitest";
import { handleWorkerRequest, type Env } from "./index";

const baseEnv: Env = {
  GEMINI_API_KEY: "test-key",
  FIREBASE_PROJECT_ID: "desikcal-test",
  DAILY_SCAN_LIMIT: "2",
};

function makeRequest(body: unknown, token?: string): Request {
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  return new Request("https://worker.example/analyzeMealPhoto", {
    method: "POST",
    headers,
    body: JSON.stringify(body),
  });
}

describe("Cloudflare Worker proxy", () => {
  it("returns ok on GET /health", async () => {
    const res = await handleWorkerRequest(
      new Request("https://worker.example/health"),
      baseEnv
    );
    expect(res.status).toBe(200);
    expect(await res.json()).toEqual({
      status: "ok",
      service: "desikcal-worker",
    });
  });

  it("rejects missing bearer token with 401", async () => {
    const res = await handleWorkerRequest(
      makeRequest({
        mealId: "m1",
        imageBase64: "abc",
        mealSlot: "lunch",
        dietaryPref: "veg",
      }),
      baseEnv
    );
    expect(res.status).toBe(401);
  });

  it("matches IFCT food and returns ai_estimated fallback for unknown dish", async () => {
    const verifyToken = vi.fn().mockResolvedValue("user_worker_1");
    const detectDishes = vi.fn().mockResolvedValue([
      {
        name: "Dal Tadka",
        regionalAliases: ["yellow dal"],
        estimatedUnit: "katori",
        estimatedQty: 1,
        estimatedGrams: 150,
        cookingStyle: "tadka",
        estimatedOilOrGheeTbsp: 1,
        confidence: 0.92,
        isNonFood: false,
        fallbackMacros: {
          calories: 180,
          proteinG: 8,
          carbsG: 20,
          fatG: 7,
          fiberG: 4,
        },
      },
      {
        name: "Grandma Secret Space Halwa",
        regionalAliases: [],
        estimatedUnit: "katori",
        estimatedQty: 1,
        estimatedGrams: 100,
        cookingStyle: "sweet",
        estimatedOilOrGheeTbsp: 0,
        confidence: 0.65,
        isNonFood: false,
        fallbackMacros: {
          calories: 320,
          proteinG: 5,
          carbsG: 45,
          fatG: 14,
          fiberG: 2,
        },
      },
    ]);

    const res = await handleWorkerRequest(
      makeRequest(
        {
          mealId: "m_hybrid",
          imageBase64: "aGVsbG8=",
          mealSlot: "lunch",
          dietaryPref: "veg",
        },
        "valid-token"
      ),
      baseEnv,
      { verifyToken, detectDishes }
    );

    expect(res.status).toBe(200);
    const json = (await res.json()) as {
      isNonFood: boolean;
      items: Array<{ source: string; foodId: string | null }>;
      totals: { calories: number };
    };
    expect(json.isNonFood).toBe(false);
    expect(json.items[0].source).toBe("ifct_verified");
    expect(json.items[0].foodId).toBe("dal_tadka");
    expect(json.items[1].source).toBe("ai_estimated");
    expect(json.items[1].foodId).toBeNull();
    expect(json.totals.calories).toBeGreaterThan(320);
  });

  it("returns isNonFood cleanly", async () => {
    const verifyToken = vi.fn().mockResolvedValue("user_nonfood");
    const detectDishes = vi.fn().mockResolvedValue([
      {
        name: "Laptop keyboard",
        regionalAliases: [],
        estimatedUnit: "piece",
        estimatedQty: 1,
        estimatedGrams: 100,
        cookingStyle: "raw",
        estimatedOilOrGheeTbsp: 0,
        confidence: 0.99,
        isNonFood: true,
        fallbackMacros: {
          calories: 0,
          proteinG: 0,
          carbsG: 0,
          fatG: 0,
          fiberG: 0,
        },
      },
    ]);

    const res = await handleWorkerRequest(
      makeRequest(
        {
          mealId: "m_nonfood",
          imageBase64: "aGVsbG8=",
          mealSlot: "snack",
          dietaryPref: "veg",
        },
        "valid-token"
      ),
      baseEnv,
      { verifyToken, detectDishes }
    );

    expect(res.status).toBe(200);
    const json = (await res.json()) as { isNonFood: boolean; items: unknown[] };
    expect(json.isNonFood).toBe(true);
    expect(json.items).toEqual([]);
  });

  it("enforces daily scan quota with 429", async () => {
    const verifyToken = vi.fn().mockResolvedValue("user_quota_test");
    const detectDishes = vi.fn().mockResolvedValue([]);

    const r1 = await handleWorkerRequest(
      makeRequest(
        { mealId: "q1", imageBase64: "a", mealSlot: "lunch", dietaryPref: "veg" },
        "tok"
      ),
      baseEnv,
      { verifyToken, detectDishes }
    );
    const r2 = await handleWorkerRequest(
      makeRequest(
        { mealId: "q2", imageBase64: "a", mealSlot: "lunch", dietaryPref: "veg" },
        "tok"
      ),
      baseEnv,
      { verifyToken, detectDishes }
    );
    const r3 = await handleWorkerRequest(
      makeRequest(
        { mealId: "q3", imageBase64: "a", mealSlot: "lunch", dietaryPref: "veg" },
        "tok"
      ),
      baseEnv,
      { verifyToken, detectDishes }
    );

    expect(r1.status).toBe(200);
    expect(r2.status).toBe(200);
    expect(r3.status).toBe(429);
  });
});
