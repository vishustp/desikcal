import rawIndianFoods from "./data/indianFoods.json";
import type { IndianFoodRecord } from "../types";

const INDIAN_FOODS = rawIndianFoods as IndianFoodRecord[];

type TokenizedPhrase = {
  tokens: Set<string>;
};

type IndexedFood = {
  record: IndianFoodRecord;
  phrases: TokenizedPhrase[];
};

const EXACT_INDEX = new Map<string, IndianFoodRecord>();
const INDEXED_FOODS: IndexedFood[] = [];

const TOKEN_OVERLAP_THRESHOLD = 0.75;

/**
 * Normalizes a food name or alias for deterministic matching:
 * strips diacritics, lowercases, replaces punctuation with spaces,
 * and collapses whitespace.
 */
export function normalizeFoodName(input: string): string {
  return input
    .normalize("NFKD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9\s]+/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

function tokenize(normalized: string): Set<string> {
  if (!normalized) {
    return new Set();
  }
  return new Set(normalized.split(" ").filter(Boolean));
}

function jaccardSimilarity(a: Set<string>, b: Set<string>): number {
  if (a.size === 0 || b.size === 0) {
    return 0;
  }
  let intersection = 0;
  for (const token of a) {
    if (b.has(token)) {
      intersection += 1;
    }
  }
  const union = a.size + b.size - intersection;
  return union === 0 ? 0 : intersection / union;
}

// First register primary names and foodIds so they take precedence over aliases.
for (const record of INDIAN_FOODS) {
  const normalizedName = normalizeFoodName(record.name);
  if (normalizedName && !EXACT_INDEX.has(normalizedName)) {
    EXACT_INDEX.set(normalizedName, record);
  }
  const normalizedId = normalizeFoodName(record.foodId.replace(/_/g, " "));
  if (normalizedId && !EXACT_INDEX.has(normalizedId)) {
    EXACT_INDEX.set(normalizedId, record);
  }
}

// Then register aliases and precompute tokenized phrases for fuzzy fallback.
for (const record of INDIAN_FOODS) {
  const uniquePhrases = new Set<string>();

  const normalizedName = normalizeFoodName(record.name);
  if (normalizedName) {
    uniquePhrases.add(normalizedName);
  }

  for (const alias of record.aliases) {
    const normalizedAlias = normalizeFoodName(alias);
    if (!normalizedAlias) {
      continue;
    }
    uniquePhrases.add(normalizedAlias);
    if (!EXACT_INDEX.has(normalizedAlias)) {
      EXACT_INDEX.set(normalizedAlias, record);
    }
  }

  INDEXED_FOODS.push({
    record,
    phrases: Array.from(uniquePhrases, (phrase) => ({
      tokens: tokenize(phrase),
    })),
  });
}

/**
 * Matches a detected dish name (and optional Hinglish/regional aliases)
 * against the curated IFCT 2017 Indian food index.
 */
export function matchIndianFood(
  name: string,
  regionalAliases: string[]
): IndianFoodRecord | null {
  const queries = [name, ...regionalAliases]
    .map(normalizeFoodName)
    .filter(Boolean);

  if (queries.length === 0) {
    return null;
  }

  // 1. Exact normalized match (primary name first, then aliases)
  for (const query of queries) {
    const exactMatch = EXACT_INDEX.get(query);
    if (exactMatch) {
      return exactMatch;
    }
  }

  // 2. High-precision token overlap (Jaccard) fallback for minor rewording
  let bestRecord: IndianFoodRecord | null = null;
  let bestScore = 0;

  for (const query of queries) {
    const queryTokens = tokenize(query);
    if (queryTokens.size === 0) {
      continue;
    }

    for (const entry of INDEXED_FOODS) {
      for (const phrase of entry.phrases) {
        const score = jaccardSimilarity(queryTokens, phrase.tokens);
        if (score >= TOKEN_OVERLAP_THRESHOLD && score > bestScore) {
          bestScore = score;
          bestRecord = entry.record;
        }
      }
    }
  }

  return bestRecord;
}
