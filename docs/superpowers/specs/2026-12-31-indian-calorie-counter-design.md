# Indian AI Calorie Counter (Android) — Design Spec

**Date:** 2026-12-31
**Platform:** Native Android (Kotlin + Jetpack Compose)
**Release Target:** Google Play Store (Public Launch — v1)
**Architecture:** Offline-First MVVM + Clean Architecture with Firebase Backend

---

## 1. Overview & Goals

Build a native Android calorie and macro tracking app tailored for Indian cuisine that lets users log meals by taking or uploading a food photo. The app uses a **hybrid AI pipeline**: Gemini Vision identifies dishes and estimates Indian household portions (*katori*, *roti*, *piece*, *plate*, *tbsp ghee/oil*), and a Firebase Cloud Function maps detected items to a curated Indian Food Composition database (IFCT 2017-based + regional aliases) for deterministic, trustworthy nutrition numbers.

### Success Criteria for v1
- Users can sign in (Google Sign-In / email), complete an Indian dietary onboarding flow, and get personalized daily calorie and macro targets.
- Users can snap or pick a meal photo and receive an editable breakdown of detected Indian dishes with Indian portion units, source badges (`ifct_verified` vs. `ai_estimated`), and oil/ghee adjustments within a few seconds on mobile data.
- Users can search and log meals completely offline using a pre-seeded local Indian food subset, with automatic background sync when online.
- No API keys are shipped in the APK; all AI calls are authenticated, App Check protected, and rate-limited.
- Play Store compliance requirements are satisfied from day one (privacy/estimation disclaimer, in-app account & data deletion).

### Out of Scope for v1 (Future Releases)
- Paid subscriptions / Play Billing paywalls (quota infrastructure is built so tiers can be added later).
- Barcode scanning for packaged foods.
- Full multi-language UI translation (v1 ships with an English UI and supports Hindi/regional dish names and aliases in search and AI recognition).
- Social feeds, streaks/leaderboards, or wearable sync.

---

## 2. System Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                    Android App (Kotlin / Compose)               │
│  CameraX / Gallery → Image Compressor → Offline-First UI (M3)  │
│  Hilt DI  |  ViewModels + UseCases  |  Room DB  |  WorkManager │
└───────────────────────────────┬─────────────────────────────────┘
                                │ HTTPS Callable + Storage Upload
                                │ (Firebase Auth + Play Integrity)
                                ▼
┌─────────────────────────────────────────────────────────────────┐
│                        Firebase Backend                         │
│  • Firebase Auth (Google Sign-In / Email)                       │
│  • Firebase Storage (users/{uid}/meals/{mealId}.jpg)            │
│  • Cloud Functions (Node.js / TypeScript): analyzeMealPhoto     │
│      1. Verify Auth, App Check, daily quota                     │
│      2. Call Gemini Flash (Secret Manager API key, JSON schema) │
│      3. Match items against IFCT 2017 + regional alias index    │
│      4. Scale macros + apply cooking oil/ghee modifier          │
│      5. Return editable draft meal JSON                         │
│  • Cloud Firestore (profile, meals, remote food catalog, usage) │
└─────────────────────────────────────────────────────────────────┘
```

### Android Package Structure
```
app/src/main/java/<package>/
├── data/
│   ├── local/
│   │   ├── db/            # AppDatabase, migrations, IFCT pre-seed loader
│   │   ├── dao/           # MealDao, FoodDao, UserProfileDao
│   │   └── entity/        # Room entities
│   ├── remote/
│   │   ├── auth/          # FirebaseAuthDataSource
│   │   ├── firestore/     # MealRemoteDataSource, ProfileRemoteDataSource
│   │   ├── storage/       # MealPhotoStorageDataSource
│   │   └── functions/     # AnalyzeMealApi (HTTPS Callable wrapper)
│   ├── repository/        # MealRepository, FoodRepository, UserRepository
│   └── sync/              # MealSyncWorker (WorkManager)
├── domain/
│   ├── model/             # Meal, MealItem, FoodItem, UserProfile, IndianUnit
│   └── usecase/           # CalculateTdee, AnalyzeMealPhoto, ScalePortion, LogMeal, DeleteAccount
├── ui/
│   ├── onboarding/        # Sign-in, dietary preference, body metrics, goal setup
│   ├── home/              # Daily calorie/macro rings, meal slots, quick add
│   ├── scan/              # CameraX capture, gallery picker, upload & analyzing states
│   ├── review/            # Editable AI breakdown, Indian unit pickers, ghee/oil toggles
│   ├── search/            # Offline IFCT + regional alias search & custom food entry
│   ├── history/           # Calendar & 7/30-day calorie/macro trends
│   └── settings/          # Goals, dietary prefs, data export, delete account
└── core/
    ├── theme/             # Material 3 colors, typography, spacing
    ├── navigation/        # Compose Navigation graph
    ├── media/             # Image resize/JPEG compression utility
    └── util/              # Error mapping, date helpers, Result wrapper
```

### Backend Structure (`functions/`)
```
functions/src/
├── index.ts               # Exported callable functions (analyzeMealPhoto, deleteUserAccount)
├── gemini/
│   ├── client.ts          # Gemini Flash client using Firebase Secret Manager key
│   ├── prompt.ts          # Indian cuisine system prompt + strict JSON response schema
│   └── validate.ts        # Runtime schema validation for Gemini response
├── nutrition/
│   ├── ifctIndex.ts       # Normalized name + regional alias matcher (in-memory index)
│   ├── scaler.ts          # Gram/unit scaling + oil/ghee modifier calculations
│   └── data/              # Curated IFCT 2017 + common cooked Indian dishes JSON
├── quota/
│   └── checkQuota.ts      # Atomic Firestore daily scan counter per user
└── types.ts               # Shared request/response contracts
```

---

## 3. Hybrid AI Photo Pipeline (`analyzeMealPhoto`)

### Flow
1. **Capture & Compress (Android):** User takes a photo via CameraX or picks from gallery. `ImageCompressor` scales the image so the longest edge is at most `1024px` and compresses to JPEG (~80% quality, target < 300 KB).
2. **Upload:** Android uploads the compressed JPEG to Firebase Storage at `users/{uid}/meals/{mealId}.jpg`.
3. **Callable Request:** Android calls `analyzeMealPhoto({ mealId, storagePath, mealSlot, dietaryPref })`.
4. **Auth, App Check & Quota (Cloud Function):**
   - Reject unauthenticated or failed App Check requests.
   - Atomically check and increment `usage/{uid}/daily/{yyyy-MM-dd}.scanCount` (default limit: `20` scans/day). If exceeded, return `resource-exhausted` with a friendly message.
   - Validate `storagePath` strictly starts with `users/${uid}/meals/`.
5. **Gemini Vision Call:**
   - Reads the image from Storage (server-side) and calls **Gemini Flash** with structured JSON output.
   - Prompt accounts for Indian thalis, mixed sabzis, dals, flatbreads (roti/paratha/naan), rice dishes, idli/dosa, snacks, and street food.
   - Per detected item, Gemini returns:
     ```json
     {
       "name": "Dal Tadka",
       "regionalAliases": ["yellow dal", "arhar dal", "toor dal"],
       "estimatedUnit": "katori",
       "estimatedQty": 1.5,
       "estimatedGrams": 225,
       "cookingStyle": "tadka",
       "estimatedOilOrGheeTbsp": 1.0,
       "confidence": 0.88,
       "isNonFood": false,
       "fallbackMacros": {
         "calories": 280,
         "proteinG": 12.5,
         "carbsG": 32.0,
         "fatG": 11.0,
         "fiberG": 6.5
       }
     }
     ```
6. **IFCT 2017 Matching & Macro Scaling:**
   - Normalize item name and aliases (lowercase, strip punctuation/diacritics, map common Hinglish spellings such as *chana* ↔ *chole*, *bhindi* ↔ *okra*, *chapati* ↔ *roti*, *curd* ↔ *dahi*).
   - **High-confidence DB match:** Compute calories, protein, carbs, fat, and fiber from the verified per-100g values scaled to `estimatedGrams`. If `cookingStyle` indicates *tadka*, *curry*, or *fried* and the DB entry is un-tempered/plain, add oil/ghee calories based on `estimatedOilOrGheeTbsp` (`1 tbsp ≈ 120 kcal, 13.5 g fat`). Mark `source = "ifct_verified"`.
   - **No DB match:** Use `fallbackMacros` from Gemini and mark `source = "ai_estimated"`.
7. **Review Screen (Android):**
   - Displays photo alongside itemized list, source badge, and confidence indicator.
   - User can adjust quantity in Indian units (*katori*, *roti*, *piece*, *bowl*, *plate*, *cup*, *tbsp*, *g*), toggle added ghee/oil, swap a dish via offline search, remove false detections, or add missed items.
   - Saving writes immediately to Room and schedules WorkManager sync to Firestore.

---

## 4. Data Model & Offline Sync

### Indian Portion Units (`IndianUnit`)
| Unit | Default Gram Equivalent (overridable per food) |
|------|------------------------------------------------|
| `katori` | 150 g |
| `bowl` | 250 g |
| `plate` | 300 g |
| `roti` | 35 g |
| `piece` | Food-specific (e.g., idli = 40 g, samosa = 60 g) |
| `cup` | 200 g |
| `tbsp` | 15 g (13.5 g for oil/ghee) |
| `g` | 1 g |

### Local Database (Room)
- **`user_profile`:** `uid`, `displayName`, `age`, `sex`, `heightCm`, `weightKg`, `activityLevel`, `goalType` (`lose` / `maintain` / `gain`), `dietaryPref` (`veg` / `eggetarian` / `non_veg` / `vegan` / `jain`), `dailyCalorieTarget`, `proteinTargetG`, `carbsTargetG`, `fatTargetG`, `updatedAt`.
- **`foods_indian`:** `foodId`, `name`, `aliasesJson`, `category`, `dietaryType`, `caloriesPer100g`, `proteinPer100g`, `carbsPer100g`, `fatPer100g`, `fiberPer100g`, `defaultUnit`, `defaultUnitGrams`, `source` (`ifct_verified` / `user_custom`). Pre-seeded on first launch from an asset JSON for instant offline search.
- **`meals`:** `mealId`, `uid`, `date` (`yyyy-MM-dd`), `mealSlot` (`breakfast` / `lunch` / `dinner` / `snack`), `photoLocalUri`, `photoStoragePath`, `totalCalories`, `totalProteinG`, `totalCarbsG`, `totalFatG`, `totalFiberG`, `syncStatus` (`PENDING` / `SYNCED` / `DELETED`), `updatedAt`.
- **`meal_items`:** `itemId`, `mealId` (FK cascade), `foodId` (nullable), `name`, `unit`, `quantity`, `grams`, `addedOilGheeTbsp`, `calories`, `proteinG`, `carbsG`, `fatG`, `fiberG`, `source`, `confidence`.

### Cloud Database (Firestore)
- `users/{uid}` — user profile & nutrition targets.
- `users/{uid}/meals/{mealId}` — meal document with embedded `items` array and `photoStoragePath`.
- `foods_indian/{foodId}` — canonical server-side Indian food catalog for OTA updates.
- `usage/{uid}/daily/{yyyy-MM-dd}` — `{ scanCount, updatedAt }` (writable only by Cloud Functions).

### Sync Strategy
- **Local-first writes:** Every create/update/delete writes to Room with `syncStatus = PENDING` (or `DELETED` tombstone) and triggers an expedited `MealSyncWorker`.
- **Conflict resolution:** Last-write-wins using `updatedAt` epoch milliseconds.
- **Reconciliation on sign-in:** Pulls `users/{uid}` and recent meals (last 30 days) into Room.

---

## 5. Security, Error Handling & Play Store Compliance

### Security
- **API Keys:** Gemini API key is stored solely in **Firebase Secret Manager** and accessed only by Cloud Functions.
- **App Check:** Enabled on Cloud Functions, Firestore, and Storage using **Play Integrity API** (with debug tokens restricted to debug builds).
- **Firestore & Storage Rules:** Every user path enforces `request.auth != null && request.auth.uid == uid`. `foods_indian` is read-only for clients. `usage` is inaccessible to clients directly (server-only).
- **Path Validation:** `analyzeMealPhoto` rejects any `storagePath` outside `users/${uid}/meals/`.

### Error Handling
| Scenario | UX Behavior |
|----------|-------------|
| Non-food or blurry photo | Friendly message explaining no food was detected; offer **Retake** or **Search Manually**. |
| Device offline during scan | Prevent upload cleanly and offer **Log Manually (Offline Search)**. |
| Daily AI quota reached | Inform user of daily reset time and link directly to manual search. |
| Gemini timeout / 5xx | One automatic retry with backoff; on failure offer retry or manual logging. |
| Unrecognized dish | Return Gemini `fallbackMacros` tagged `ai_estimated` for user confirmation. |

### Play Store Readiness
- **Account & Data Deletion:** `deleteUserAccount` callable function deletes all user Firestore documents, Storage meal photos, usage records, and the Firebase Auth account; client then clears local Room DB.
- **Privacy & Disclaimer:** Clear notice in onboarding and review screen that calorie estimates vary based on home recipe, oil/ghee, and portion size (not medical advice).

---

## 6. Testing Strategy

### Android Unit Tests
- `CalculateTdeeUseCase`: Mifflin-St Jeor calculation across sex, activity levels, and goal adjustments; macro split totals.
- `ScalePortionUseCase`: Accurate scaling across all `IndianUnit` types and added ghee/oil modifiers.
- `MealRepository`: Offline-first write, `PENDING` → `SYNCED` state transition, tombstone deletion.
- ViewModels (`HomeViewModel`, `ScanViewModel`, `ReviewViewModel`, `SearchViewModel`): StateFlow transitions with MockK + Turbine.
- Room DAOs: In-memory database tests for meal aggregation queries and alias search.

### Cloud Functions Unit Tests
- `ifctIndex`: Exact match, case/diacritic normalization, Hinglish alias resolution (*chana* ↔ *chole*, *bhindi* ↔ *okra*, *dahi* ↔ *curd*), and non-match fallback behavior.
- `scaler`: Gram scaling and oil/ghee modifier (no double-counting when DB dish already includes tadka/oil).
- `validate`: Strict rejection of malformed Gemini JSON payloads and clamping of implausible values.
- `checkQuota`: Allows scans up to daily limit and rejects `limit + 1`.

### Integration Smoke Tests
- Firebase Emulator Suite (Auth, Firestore, Functions, Storage) validating end-to-end meal analysis and security rules (cross-user read/write denial).
- Manual QA checklist on physical Android device with sample Indian meals: *dal-roti*, *south Indian idli-sambar*, *biryani*, *mixed veg thali*, and *chai + samosa*.
