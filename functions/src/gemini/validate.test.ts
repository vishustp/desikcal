import { describe, expect, it } from "vitest";
import { validateGeminiPayload } from "./validate";

function makeValidDish(overrides: Record<string, unknown> = {}) {
  return {
    name: "Paneer Butter Masala",
    regionalAliases: ["PBM", "Shahi Paneer"],
    estimatedUnit: "katori",
    estimatedQty: 1,
    estimatedGrams: 180,
    cookingStyle: "rich gravy",
    estimatedOilOrGheeTbsp: 1.5,
    confidence: 0.88,
    isNonFood: false,
    fallbackMacros: {
      calories: 360,
      proteinG: 14,
      carbsG: 16,
      fatG: 26,
      fiberG: 2.5,
    },
    ...overrides,
  };
}

describe("validateGeminiPayload", () => {
  it("parses a valid array of detected dishes", () => {
    const result = validateGeminiPayload([makeValidDish()]);
    expect(result).toHaveLength(1);
    expect(result[0].name).toBe("Paneer Butter Masala");
    expect(result[0].estimatedUnit).toBe("katori");
    expect(result[0].estimatedGrams).toBe(180);
  });

  it("rejects non-array payloads", () => {
    expect(() => validateGeminiPayload({ dishes: [makeValidDish()] })).toThrow();
    expect(() => validateGeminiPayload("not-an-array")).toThrow();
    expect(() => validateGeminiPayload(null)).toThrow();
    expect(() => validateGeminiPayload(123)).toThrow();
  });

  it("rejects entries missing required fields or with invalid unit", () => {
    expect(() => validateGeminiPayload([{}])).toThrow();
    expect(() =>
      validateGeminiPayload([makeValidDish({ estimatedUnit: "bucket" })])
    ).toThrow();
    expect(() =>
      validateGeminiPayload([makeValidDish({ name: "" })])
    ).toThrow();
  });

  it("clamps estimatedGrams to [1, 2000]", () => {
    const low = validateGeminiPayload([makeValidDish({ estimatedGrams: -50 })]);
    const high = validateGeminiPayload([
      makeValidDish({ estimatedGrams: 99999 }),
    ]);

    expect(low[0].estimatedGrams).toBe(1);
    expect(high[0].estimatedGrams).toBe(2000);
  });

  it("clamps estimatedQty to [0.1, 50]", () => {
    const low = validateGeminiPayload([makeValidDish({ estimatedQty: 0 })]);
    const high = validateGeminiPayload([makeValidDish({ estimatedQty: 120 })]);

    expect(low[0].estimatedQty).toBe(0.1);
    expect(high[0].estimatedQty).toBe(50);
  });

  it("clamps estimatedOilOrGheeTbsp to [0, 10] and confidence to [0, 1]", () => {
    const result = validateGeminiPayload([
      makeValidDish({
        estimatedOilOrGheeTbsp: 25,
        confidence: 1.8,
      }),
      makeValidDish({
        estimatedOilOrGheeTbsp: -3,
        confidence: -0.4,
      }),
    ]);

    expect(result[0].estimatedOilOrGheeTbsp).toBe(10);
    expect(result[0].confidence).toBe(1);
    expect(result[1].estimatedOilOrGheeTbsp).toBe(0);
    expect(result[1].confidence).toBe(0);
  });

  it("clamps fallbackMacros calories to [0, 5000] and grams to [0, 500]", () => {
    const result = validateGeminiPayload([
      makeValidDish({
        fallbackMacros: {
          calories: 999999,
          proteinG: -10,
          carbsG: 1200,
          fatG: -5,
          fiberG: 900,
        },
      }),
    ]);

    expect(result[0].fallbackMacros).toEqual({
      calories: 5000,
      proteinG: 0,
      carbsG: 500,
      fatG: 0,
      fiberG: 500,
    });
  });

  it("preserves isNonFood: true", () => {
    const result = validateGeminiPayload([
      makeValidDish({ name: "Receipt", isNonFood: true }),
    ]);

    expect(result[0].isNonFood).toBe(true);
  });
});
