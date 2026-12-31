# Indian AI Calorie Counter (Android) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a Play Store-ready native Android calorie and macro tracker for Indian cuisine using a hybrid AI photo pipeline (Gemini Vision + IFCT 2017-based nutrition DB) on Firebase.

**Architecture:** Offline-first single-activity Kotlin/Jetpack Compose (Material 3) Android app using Hilt DI, CameraX, Room DB, and WorkManager sync, backed by Firebase Auth, Firestore, Storage, App Check, and TypeScript Cloud Functions v2 that securely proxy Gemini Flash and match detected dishes against a curated IFCT 2017 + regional alias index.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Hilt, Room, CameraX, WorkManager, Firebase Android BoM (Auth, Firestore, Storage, Functions, App Check Play Integrity), Node.js LTS + TypeScript, Firebase Cloud Functions v2, `@google/genai` (latest stable Gemini Flash model), Vitest, JUnit + MockK + Turbine.

**Spec:** `docs/superpowers/specs/2026-12-31-indian-calorie-counter-design.md`

## Global Constraints

- **Always use latest stable versions:** At scaffold time (Tasks 1 and 4), resolve and pin the latest stable versions of Gradle, AGP, Kotlin, Compose BoM, Hilt, Room, CameraX, WorkManager, Firebase Android BoM, Node.js LTS, `firebase-functions`, `firebase-admin`, `@google/genai`, and the latest stable Gemini Flash model ID.
- **No API keys in the APK:** Gemini API key lives strictly in Firebase Secret Manager and is read only inside Cloud Functions.
- **Auth + App Check required:** Every `analyzeMealPhoto` and `deleteUserAccount` call enforces Firebase Auth and App Check (Play Integrity in release; debug provider only in debug builds).
- **Daily scan quota:** Default limit is `20` AI photo scans per user per day (`usage/{uid}/daily/{yyyy-MM-dd}`).
- **Image compression:** Longest edge ≤ `1024px`, JPEG quality ~`80%` (target < 300 KB), uploaded to `users/{uid}/meals/{mealId}.jpg`.
- **Oil/ghee rule:** `1 tbsp ≈ 120 kcal, 13.5 g fat`; do not double-count oil/ghee when the matched DB dish already includes *tadka*/oil.
- **Indian units default gram table:** `katori = 150 g`, `bowl = 250 g`, `plate = 300 g`, `roti = 35 g`, `cup = 200 g`, `tbsp = 15 g` (`13.5 g` for oil/ghee), `g = 1 g`, `piece = food-specific`.
- **Play Store compliance:** Include in-app **Account & Data Deletion** (`deleteUserAccount` + local Room wipe) and an estimation disclaimer on onboarding and review screens.
- **v1 scope:** English UI with Hinglish/regional dish names and aliases; no Play Billing, barcode scanning, or social features.

## Review Focus

- **Double-counted oil/ghee:** If a user logs *dal tadka* whose IFCT entry already includes tempering oil, `scaler.ts` must not blindly add `estimatedOilOrGheeTbsp` on top (covered in Task 2 tests).
- **Zero / negative / absurd Gemini quantities:** Malformed or extreme AI outputs (e.g., `estimatedGrams: -50` or `99999`) must be clamped or rejected safely by `validate.ts` (covered in Task 2 tests).
- **Cross-user Storage path spoofing:** Passing another user's `storagePath` to `analyzeMealPhoto` must throw `permission-denied` before reading Storage or calling Gemini (covered in Task 3 tests).
- **Offline scan & sync deletion race:** Editing/deleting a meal while offline must persist a `DELETED` tombstone locally and never resurrect during a WorkManager sync pass (covered in Task 6 tests).
- **Empty or non-food photo response:** When Gemini marks `isNonFood: true` or returns `[]`, the UI must show a clear retake / manual-search state instead of saving an empty 0-calorie meal (covered in Task 8 tests).

---

## File Structure

### Backend (`functions/` + root Firebase config)
- `firebase.json`, `firestore.rules`, `storage.rules` — Firebase project & security rules.
- `functions/package.json`, `functions/tsconfig.json`, `functions/vitest.config.ts` — Latest stable TypeScript + Vitest setup.
- `functions/src/types.ts` — Shared request/response contracts (`AnalyzeMealRequest`, `DetectedDish`, `MealItemDraft`, `AnalyzeMealResponse`).
- `functions/src/nutrition/data/indianFoods.json` — Curated IFCT 2017 + common cooked Indian dishes dataset (shared source for server & Android asset seed).
- `functions/src/nutrition/ifctIndex.ts` — Name/diacritic normalizer, Hinglish alias map, exact + fuzzy lookup.
- `functions/src/nutrition/scaler.ts` — Gram scaling + non-double-counting ghee/oil modifier.
- `functions/src/gemini/prompt.ts` — Indian cuisine system prompt + strict JSON schema.
- `functions/src/gemini/validate.ts` — Runtime validation and value clamping for Gemini responses.
- `functions/src/gemini/client.ts` — `@google/genai` client reading API key from Firebase Secret Manager.
- `functions/src/quota/checkQuota.ts` — Atomic Firestore daily scan counter (`20`/day default).
- `functions/src/index.ts` — `analyzeMealPhoto` and `deleteUserAccount` Cloud Functions v2 callables.

### Android (`app/`)
- `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts`, `settings.gradle.kts` — Latest stable Gradle/AGP/Kotlin/Compose/Hilt/Room/CameraX/Firebase BoM.
- `app/src/main/java/com/desikcal/app/DesiKcalApp.kt`, `MainActivity.kt` — Hilt application + single-activity Compose host.
- `app/src/main/java/com/desikcal/app/domain/model/*.kt` — `IndianUnit`, `DietaryPref`, `FoodItem`, `Meal`, `MealItem`, `UserProfile`.
- `app/src/main/java/com/desikcal/app/domain/usecase/*.kt` — `CalculateTdeeUseCase`, `ScalePortionUseCase`, `AnalyzeMealPhotoUseCase`, `LogMealUseCase`, `DeleteAccountUseCase`.
- `app/src/main/java/com/desikcal/app/data/local/*` — Room `AppDatabase`, entities, DAOs, pre-seed loader + `app/src/main/assets/indian_foods_seed.json`.
- `app/src/main/java/com/desikcal/app/data/remote/*` — Auth, Firestore, Storage, Functions wrappers.
- `app/src/main/java/com/desikcal/app/data/repository/*` — Offline-first `MealRepository`, `FoodRepository`, `UserRepository`.
- `app/src/main/java/com/desikcal/app/data/sync/MealSyncWorker.kt` — Expedited WorkManager sync worker.
- `app/src/main/java/com/desikcal/app/core/*` — `theme/`, `navigation/`, `media/ImageCompressor.kt`, `util/AppError.kt`.
- `app/src/main/java/com/desikcal/app/ui/*` — `onboarding/`, `home/`, `scan/`, `review/`, `search/`, `history/`, `settings/` screens + ViewModels.

---

### Task 1: Backend Scaffold & IFCT Nutrition Index

**Files:**
- Create: `firebase.json`
- Create: `functions/package.json`
- Create: `functions/tsconfig.json`
- Create: `functions/vitest.config.ts`
- Create: `functions/src/types.ts`
- Create: `functions/src/nutrition/data/indianFoods.json`
- Create: `functions/src/nutrition/ifctIndex.ts`
- Test: `functions/src/nutrition/ifctIndex.test.ts`

**Interfaces:**
- Produces:
  - Types in `functions/src/types.ts`: `IndianFoodRecord`, `DetectedDish`, `MealItemDraft`, `AnalyzeMealRequest`, `AnalyzeMealResponse`, `MacroTotals`
  - `normalizeFoodName(input: string): string`
  - `matchIndianFood(name: string, regionalAliases: string[]): IndianFoodRecord | null`

- [ ] **Step 1: Initialize `functions/` with latest stable dependencies**
  Create `firebase.json` and `functions/package.json` (installing latest stable `firebase-functions`, `firebase-admin`, `@google/genai`, `zod`, `typescript`, `vitest`, `@types/node`), plus `tsconfig.json` and `vitest.config.ts`. Verify `npm install` succeeds.
- [ ] **Step 2: Define shared contracts in `functions/src/types.ts` and seed `indianFoods.json`**
  Include core Indian foods across categories (dal, roti/paratha, rice/biryani, sabzi, south Indian, dairy, snacks/street food, non-veg, fruits) with `foodId`, `name`, `aliases[]`, `dietaryType`, per-100g macros, `defaultUnit`, `defaultUnitGrams`, and `includesOilOrTadka: boolean`.
- [ ] **Step 3: Write failing tests in `functions/src/nutrition/ifctIndex.test.ts`**
  ```ts
  it("matches exact name case-insensitively and strips punctuation", () => {
    expect(matchIndianFood("  Dal Tadka! ", [])?.foodId).toBe("dal_tadka");
  });
  it("resolves Hinglish regional aliases", () => {
    expect(matchIndianFood("chana masala", [])?.foodId).toBe("chole");
    expect(matchIndianFood("okra fry", ["bhindi masala"])?.foodId).toBe("bhindi_masala");
    expect(matchIndianFood("plain curd", ["dahi"])?.foodId).toBe("dahi_plain");
  });
  it("returns null for completely unknown dishes", () => {
    expect(matchIndianFood("dragonfruit molecular foam", [])).toBeNull();
  });
  ```
- [ ] **Step 4: Run tests to verify failure**
  Run: `cd functions && npx vitest run src/nutrition/ifctIndex.test.ts` — expect FAIL (`matchIndianFood` not defined).
- [ ] **Step 5: Implement `ifctIndex.ts`**
  Build an in-memory normalized `Map<string, IndianFoodRecord>` at module load with punctuation/diacritic stripping and Hinglish synonym folding (`chapati`/`roti`, `chana`/`chole`, `bhindi`/`okra`, `curd`/`dahi`, `paneer`/`cottage cheese`). Fall back to token-overlap scoring with a strict threshold before returning `null`.
- [ ] **Step 6: Run tests to verify pass**
  Run: `cd functions && npx vitest run src/nutrition/ifctIndex.test.ts` — expect PASS.

---

### Task 2: Macro Scaler, Gemini Response Validator & Quota Guard

**Files:**
- Create: `functions/src/nutrition/scaler.ts`
- Create: `functions/src/gemini/validate.ts`
- Create: `functions/src/quota/checkQuota.ts`
- Test: `functions/src/nutrition/scaler.test.ts`
- Test: `functions/src/gemini/validate.test.ts`
- Test: `functions/src/quota/checkQuota.test.ts`

**Interfaces:**
- Consumes: `IndianFoodRecord`, `DetectedDish`, `MealItemDraft` from `functions/src/types.ts`
- Produces:
  - `scaleMatchedDish(dish: DetectedDish, record: IndianFoodRecord): MealItemDraft`
  - `buildFallbackDraft(dish: DetectedDish): MealItemDraft`
  - `validateGeminiPayload(raw: unknown): DetectedDish[]`
  - `checkAndIncrementQuota(db: Firestore, uid: string, dateKey: string, limit?: number): Promise<{ allowed: boolean; used: number; limit: number }>`

- [ ] **Step 1: Write failing tests for scaler, validator, and quota**
  - `scaler.test.ts`: scales per-100g macros to `225 g`; adds `120 kcal / 13.5 g fat` per `tbsp` oil when `record.includesOilOrTadka === false` and `estimatedOilOrGheeTbsp > 0`; does **not** double-count when `record.includesOilOrTadka === true`; sets `source: "ifct_verified"` vs `"ai_estimated"`.
  - `validate.test.ts`: rejects non-array / missing required fields; clamps `estimatedGrams` to `[1, 2000]`, `estimatedOilOrGheeTbsp` to `[0, 10]`, `confidence` to `[0, 1]`; preserves `isNonFood: true`.
  - `checkQuota.test.ts`: allows calls `1..20`, rejects call `21` with `allowed: false` using a fake/transactional Firestore interface.
- [ ] **Step 2: Run tests to verify failure**
  Run: `cd functions && npx vitest run src/nutrition/scaler.test.ts src/gemini/validate.test.ts src/quota/checkQuota.test.ts` — expect FAIL.
- [ ] **Step 3: Implement `scaler.ts`, `validate.ts`, and `checkQuota.ts`**
  Use `zod` in `validate.ts` with explicit clamping transforms. Use `db.runTransaction` in `checkQuota.ts` writing to `usage/{uid}/daily/{dateKey}`.
- [ ] **Step 4: Run tests to verify pass**
  Run: `cd functions && npx vitest run` — expect all PASS.

---

### Task 3: Gemini Vision Callable Functions & Firebase Security Rules

**Files:**
- Create: `functions/src/gemini/prompt.ts`
- Create: `functions/src/gemini/client.ts`
- Create: `functions/src/index.ts`
- Create: `firestore.rules`
- Create: `storage.rules`
- Test: `functions/src/index.test.ts`

**Interfaces:**
- Consumes: `matchIndianFood`, `scaleMatchedDish`, `buildFallbackDraft`, `validateGeminiPayload`, `checkAndIncrementQuota`
- Produces:
  - Callable `analyzeMealPhoto(request: AnalyzeMealRequest): Promise<AnalyzeMealResponse>`
  - Callable `deleteUserAccount(): Promise<{ deleted: true }>`

- [ ] **Step 1: Write failing tests in `functions/src/index.test.ts`**
  Test handler helpers: unauthenticated → `unauthenticated`; `storagePath` outside `users/${uid}/meals/` → `permission-denied`; quota exceeded → `resource-exhausted`; `isNonFood: true` → returns `{ items: [], isNonFood: true }`; valid dish list → returns `ifct_verified` + `ai_estimated` draft items.
- [ ] **Step 2: Run test to verify failure**
  Run: `cd functions && npx vitest run src/index.test.ts` — expect FAIL.
- [ ] **Step 3: Implement `prompt.ts`, `client.ts`, `index.ts`, `firestore.rules`, `storage.rules`**
  - `client.ts` uses `defineSecret("GEMINI_API_KEY")` and latest stable `@google/genai` SDK calling the latest stable Gemini Flash model with `responseMimeType: "application/json"` and strict response schema.
  - `index.ts` enforces `enforceAppCheck: true`, auth check, strict `storagePath` prefix check, daily quota, 1 retry on transient Gemini errors, and full Firestore/Storage/Auth cleanup in `deleteUserAccount`.
  - `firestore.rules`: lock `users/{uid}/**` to `request.auth.uid == uid`; `foods_indian` read-only for authenticated users; deny all client access to `usage/**`.
  - `storage.rules`: lock `users/{uid}/meals/{file}` to `request.auth.uid == uid`, image MIME type, max 5 MB.
- [ ] **Step 4: Build and run backend tests**
  Run: `cd functions && npm run build && npx vitest run` — expect PASS with zero TypeScript errors.

---

### Task 4: Android Project Scaffold & Core Domain Use Cases

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`
- Create: `app/src/main/java/com/desikcal/app/DesiKcalApp.kt`, `MainActivity.kt`
- Create: `app/src/main/java/com/desikcal/app/domain/model/Models.kt`
- Create: `app/src/main/java/com/desikcal/app/domain/usecase/CalculateTdeeUseCase.kt`
- Create: `app/src/main/java/com/desikcal/app/domain/usecase/ScalePortionUseCase.kt`
- Test: `app/src/test/java/com/desikcal/app/domain/CalculateTdeeUseCaseTest.kt`
- Test: `app/src/test/java/com/desikcal/app/domain/ScalePortionUseCaseTest.kt`

**Interfaces:**
- Produces:
  - `enum class IndianUnit(val defaultGrams: Double)` (`KATORI`, `BOWL`, `PLATE`, `ROTI`, `PIECE`, `CUP`, `TBSP`, `GRAM`)
  - `enum class DietaryPref` (`VEG`, `EGGETARIAN`, `NON_VEG`, `VEGAN`, `JAIN`)
  - `data class NutritionTargets(val calories: Int, val proteinG: Int, val carbsG: Int, val fatG: Int)`
  - `CalculateTdeeUseCase.invoke(age, sex, heightCm, weightKg, activityLevel, goalType): NutritionTargets`
  - `ScalePortionUseCase.invoke(food: FoodItem, unit: IndianUnit, quantity: Double, addedOilGheeTbsp: Double): MealItem`

- [ ] **Step 1: Scaffold Android Gradle project with latest stable versions in `libs.versions.toml`**
  Configure Compose (Material 3), Hilt, Room (KSP), CameraX, WorkManager, Navigation Compose, Firebase BoM (Auth, Firestore, Storage, Functions, App Check Play Integrity), Coil, JUnit, MockK, and Turbine.
- [ ] **Step 2: Write failing unit tests for `CalculateTdeeUseCase` and `ScalePortionUseCase`**
  Verify Mifflin-St Jeor target calories for `lose`/`maintain`/`gain`, macro gram sums matching calories, unit-to-gram defaults (`katori = 150`, `roti = 35`, `piece` using `food.defaultUnitGrams`), and oil/ghee modifier (`+120 kcal, +13.5 g fat` per tbsp).
- [ ] **Step 3: Run tests to verify failure**
  Run: `.\gradlew.bat testDebugUnitTest` — expect FAIL.
- [ ] **Step 4: Implement models and use cases**
- [ ] **Step 5: Run tests to verify pass**
  Run: `.\gradlew.bat testDebugUnitTest` — expect PASS.

---

### Task 5: Room Local Database & Offline Indian Food Pre-Seed

**Files:**
- Create: `app/src/main/assets/indian_foods_seed.json` (copied from `functions/src/nutrition/data/indianFoods.json`)
- Create: `app/src/main/java/com/desikcal/app/data/local/entity/Entities.kt`
- Create: `app/src/main/java/com/desikcal/app/data/local/dao/Daos.kt`
- Create: `app/src/main/java/com/desikcal/app/data/local/db/AppDatabase.kt`
- Create: `app/src/main/java/com/desikcal/app/data/local/db/DatabaseModule.kt`
- Test: `app/src/test/java/com/desikcal/app/data/local/FoodSearchDaoTest.kt` (or Robolectric / androidTest)

**Interfaces:**
- Produces:
  - `UserProfileDao`, `FoodDao` (`searchFoods(query: String, dietaryFilter: String?): Flow<List<FoodItemEntity>>`, `insertAll`), `MealDao` (`observeMealsByDate`, `getPendingSyncMeals`, `upsertMealWithItems`, `markDeleted`, `markSynced`, `clearAll`)

- [ ] **Step 1: Write failing DAO tests**
  Cover: alias search (`"dahi"` matches `"Curd"`), daily meal total aggregation excluding `DELETED` tombstones, and `getPendingSyncMeals()` returning only `PENDING` and `DELETED`.
- [ ] **Step 2: Run tests to verify failure**
- [ ] **Step 3: Implement Room entities, DAOs, `AppDatabase`, pre-seed callback, and Hilt `DatabaseModule`**
- [ ] **Step 4: Run tests to verify pass**

---

### Task 6: Firebase Data Sources, Repositories & WorkManager Sync

**Files:**
- Create: `app/src/main/java/com/desikcal/app/data/remote/AuthDataSource.kt`
- Create: `app/src/main/java/com/desikcal/app/data/remote/MealRemoteDataSource.kt`
- Create: `app/src/main/java/com/desikcal/app/data/remote/MealPhotoStorageDataSource.kt`
- Create: `app/src/main/java/com/desikcal/app/data/remote/AnalyzeMealApi.kt`
- Create: `app/src/main/java/com/desikcal/app/data/repository/MealRepository.kt`
- Create: `app/src/main/java/com/desikcal/app/data/repository/FoodRepository.kt`
- Create: `app/src/main/java/com/desikcal/app/data/repository/UserRepository.kt`
- Create: `app/src/main/java/com/desikcal/app/data/sync/MealSyncWorker.kt`
- Test: `app/src/test/java/com/desikcal/app/data/repository/MealRepositoryTest.kt`

**Interfaces:**
- Produces:
  - `MealRepository.saveMeal(meal: Meal)` (writes Room `PENDING` + enqueues sync)
  - `MealRepository.deleteMeal(mealId: String)` (sets `DELETED` tombstone + enqueues sync)
  - `MealRepository.syncPending(): Result<Unit>` (last-write-wins push; deletes tombstone rows after remote delete)
  - `AnalyzeMealApi.analyze(request): Result<AnalyzeMealResponse>`

- [ ] **Step 1: Write failing tests in `MealRepositoryTest.kt`**
  Verify local-first write sets `PENDING`, sync flips to `SYNCED`, and a `DELETED` tombstone is deleted remotely and locally without resurrecting during reconciliation.
- [ ] **Step 2: Run test to verify failure**
- [ ] **Step 3: Implement remote data sources, repositories, and `MealSyncWorker`**
- [ ] **Step 4: Run tests to verify pass**

---

### Task 7: Theme, Navigation, Onboarding, Home, History & Settings UI

**Files:**
- Create: `app/src/main/java/com/desikcal/app/core/theme/Theme.kt`
- Create: `app/src/main/java/com/desikcal/app/core/navigation/AppNavHost.kt`
- Create: `app/src/main/java/com/desikcal/app/ui/onboarding/OnboardingScreen.kt`, `OnboardingViewModel.kt`
- Create: `app/src/main/java/com/desikcal/app/ui/home/HomeScreen.kt`, `HomeViewModel.kt`
- Create: `app/src/main/java/com/desikcal/app/ui/history/HistoryScreen.kt`, `HistoryViewModel.kt`
- Create: `app/src/main/java/com/desikcal/app/ui/settings/SettingsScreen.kt`, `SettingsViewModel.kt`
- Test: `app/src/test/java/com/desikcal/app/ui/HomeViewModelTest.kt`

- [ ] **Step 1: Write failing `HomeViewModelTest.kt`**
  Verify daily remaining calories, macro progress fractions, and grouped meal slots (`Breakfast`, `Lunch`, `Dinner`, `Snack`).
- [ ] **Step 2: Implement Material 3 theme, navigation graph, and all four screens + ViewModels**
  Include Google Sign-In/Email auth, Indian dietary preference picker, estimation disclaimer on Onboarding, 7/30-day calorie trend chart on History, and **Delete Account** confirmation flow calling `deleteUserAccount` + local Room wipe on Settings.
- [ ] **Step 3: Run tests and verify pass**
  Run: `.\gradlew.bat testDebugUnitTest` — expect PASS.

---

### Task 8: Image Compressor, CameraX Scan, AI Review & Offline Search UI

**Files:**
- Create: `app/src/main/java/com/desikcal/app/core/media/ImageCompressor.kt`
- Create: `app/src/main/java/com/desikcal/app/ui/scan/ScanScreen.kt`, `ScanViewModel.kt`
- Create: `app/src/main/java/com/desikcal/app/ui/review/ReviewScreen.kt`, `ReviewViewModel.kt`
- Create: `app/src/main/java/com/desikcal/app/ui/search/SearchScreen.kt`, `SearchViewModel.kt`
- Test: `app/src/test/java/com/desikcal/app/ui/ScanViewModelTest.kt`
- Test: `app/src/test/java/com/desikcal/app/ui/ReviewViewModelTest.kt`

- [ ] **Step 1: Write failing `ScanViewModelTest.kt` and `ReviewViewModelTest.kt`**
  Cover: offline state redirects cleanly to manual search; quota exceeded shows daily reset message; `isNonFood: true` or empty `items` shows Retake / Manual Search instead of saving; adjusting *katori*/*roti* quantity and toggling added ghee/oil updates draft meal totals immediately.
- [ ] **Step 2: Implement `ImageCompressor`, `ScanScreen`, `ReviewScreen`, `SearchScreen` and ViewModels**
  - `ImageCompressor`: downscale longest edge ≤ `1024px`, JPEG quality `80`.
  - `ScanScreen`: CameraX preview + gallery picker + analyzing shimmer/progress + error states.
  - `ReviewScreen`: displays photo, `ifct_verified` / `ai_estimated` badges, Indian unit steppers, ghee/oil toggle, remove/add item actions, subtle estimation disclaimer.
  - `SearchScreen`: instant offline Room search with Hinglish aliases + quick custom food entry.
- [ ] **Step 3: Run tests and verify pass**
  Run: `.\gradlew.bat testDebugUnitTest` — expect PASS.

---

### Task 9: Final Verification & Emulator Smoke Check

- [ ] **Step 1: Run full backend build & test suite**
  Run: `cd functions && npm run build && npx vitest run` — expect PASS.
- [ ] **Step 2: Run full Android unit tests & debug build**
  Run: `.\gradlew.bat testDebugUnitTest assembleDebug` — expect `BUILD SUCCESSFUL`.
- [ ] **Step 3: Firebase Emulator smoke check**
  Verify Firestore/Storage security rules block cross-user reads/writes and confirm `analyzeMealPhoto` + `deleteUserAccount` register cleanly under the Firebase Emulator Suite.
- [ ] **Step 4: Manual device QA checklist**
  Test on an Android device with *dal-roti*, *idli-sambar*, *biryani*, *mixed veg thali*, and *chai + samosa* (both online and airplane mode).
