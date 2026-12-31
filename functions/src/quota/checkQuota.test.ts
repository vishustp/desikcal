import { describe, expect, it } from "vitest";
import type { Firestore } from "firebase-admin/firestore";
import { DEFAULT_DAILY_SCAN_LIMIT, checkAndIncrementQuota } from "./checkQuota";

function createFakeFirestore() {
  const store = new Map<string, Record<string, unknown>>();

  const makeDocRef = (path: string) => ({ path });

  const db = {
    doc(path: string) {
      return makeDocRef(path);
    },
    async runTransaction<T>(
      fn: (tx: {
        get: (ref: { path: string }) => Promise<{
          exists: boolean;
          data: () => Record<string, unknown> | undefined;
        }>;
        set: (
          ref: { path: string },
          data: Record<string, unknown>,
          options?: { merge?: boolean }
        ) => void;
      }) => Promise<T>
    ): Promise<T> {
      const tx = {
        async get(ref: { path: string }) {
          const val = store.get(ref.path);
          return {
            exists: val !== undefined,
            data: () => (val ? { ...val } : undefined),
          };
        },
        set(
          ref: { path: string },
          data: Record<string, unknown>,
          options?: { merge?: boolean }
        ) {
          if (options?.merge && store.has(ref.path)) {
            store.set(ref.path, { ...store.get(ref.path), ...data });
          } else {
            store.set(ref.path, { ...data });
          }
        },
      };
      return fn(tx);
    },
  };

  return {
    db: db as unknown as Firestore,
    store,
  };
}

describe("checkAndIncrementQuota", () => {
  it("has DEFAULT_DAILY_SCAN_LIMIT of 20", () => {
    expect(DEFAULT_DAILY_SCAN_LIMIT).toBe(20);
  });

  it("allows calls 1..20 and rejects call 21", async () => {
    const { db, store } = createFakeFirestore();

    for (let i = 1; i <= 20; i++) {
      const res = await checkAndIncrementQuota(db, "user-123", "2026-12-31");
      expect(res).toEqual({ allowed: true, used: i, limit: 20 });
    }

    const rejected = await checkAndIncrementQuota(db, "user-123", "2026-12-31");
    expect(rejected).toEqual({ allowed: false, used: 20, limit: 20 });

    const doc = store.get("usage/user-123/daily/2026-12-31");
    expect(doc?.scanCount).toBe(20);
    expect(typeof doc?.updatedAt).toBe("number");
  });

  it("respects a custom limit", async () => {
    const { db } = createFakeFirestore();

    const first = await checkAndIncrementQuota(db, "user-1", "2026-12-31", 2);
    const second = await checkAndIncrementQuota(db, "user-1", "2026-12-31", 2);
    const third = await checkAndIncrementQuota(db, "user-1", "2026-12-31", 2);

    expect(first).toEqual({ allowed: true, used: 1, limit: 2 });
    expect(second).toEqual({ allowed: true, used: 2, limit: 2 });
    expect(third).toEqual({ allowed: false, used: 2, limit: 2 });
  });
});
