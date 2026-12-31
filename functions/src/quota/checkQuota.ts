import type { Firestore } from "firebase-admin/firestore";

export const DEFAULT_DAILY_SCAN_LIMIT = 20;

export type QuotaResult = {
  allowed: boolean;
  used: number;
  limit: number;
};

export async function checkAndIncrementQuota(
  db: Firestore,
  uid: string,
  dateKey: string,
  limit: number = DEFAULT_DAILY_SCAN_LIMIT
): Promise<QuotaResult> {
  const ref = db.doc(`usage/${uid}/daily/${dateKey}`);

  return db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const data = snap.exists ? snap.data() : undefined;
    const rawCount = data?.scanCount;
    const scanCount = typeof rawCount === "number" ? rawCount : 0;

    if (scanCount >= limit) {
      return { allowed: false, used: scanCount, limit };
    }

    const nextCount = scanCount + 1;
    tx.set(ref, { scanCount: nextCount, updatedAt: Date.now() }, { merge: true });
    return { allowed: true, used: nextCount, limit };
  });
}
