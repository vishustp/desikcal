import { describe, expect, it } from "vitest";
import { matchIndianFood, normalizeFoodName } from "./ifctIndex";

describe("normalizeFoodName", () => {
  it("lowercases, trims, strips punctuation, and collapses whitespace", () => {
    expect(normalizeFoodName("  Dal Tadka! ")).toBe("dal tadka");
    expect(normalizeFoodName("Dahi (Plain-Curd)...")).toBe("dahi plain curd");
    expect(normalizeFoodName("Paneer   Butter   Masala")).toBe(
      "paneer butter masala"
    );
  });
});

describe("matchIndianFood", () => {
  it("matches exact name case-insensitively and ignoring punctuation", () => {
    const match = matchIndianFood("  Dal Tadka! ", []);
    expect(match).not.toBeNull();
    expect(match?.foodId).toBe("dal_tadka");
  });

  it("resolves Hinglish and regional aliases", () => {
    expect(matchIndianFood("chana masala", [])?.foodId).toBe("chole");
    expect(matchIndianFood("okra fry", ["bhindi masala"])?.foodId).toBe(
      "bhindi_masala"
    );
    expect(matchIndianFood("plain curd", ["dahi"])?.foodId).toBe("dahi_plain");
    expect(matchIndianFood("wheat chapati", [])?.foodId).toBe("roti");
  });

  it("returns null for completely unknown dishes", () => {
    expect(matchIndianFood("dragonfruit molecular foam", [])).toBeNull();
    expect(matchIndianFood("quantum sushi soufflé", ["alien bento"])).toBeNull();
    expect(matchIndianFood("   ", [])).toBeNull();
  });

  it("matches minor rewording via token overlap without false positives", () => {
    expect(matchIndianFood("tadka dal", [])?.foodId).toBe("dal_tadka");
    expect(matchIndianFood("butter paneer masala", [])?.foodId).toBe(
      "paneer_butter_masala"
    );
    expect(matchIndianFood("dragonfruit dal", [])).toBeNull();
    expect(matchIndianFood("molecular paneer", [])).toBeNull();
  });
});
