# ClearStep — Verified, Zero-Account Healthcare Access on Android

> **HackTheCure Submission** · Track: **Healthcare Access & Equity** · Fresh Kotlin + Jetpack Compose Android App + Cloudflare Worker Proxy

ClearStep helps people who **cannot easily reach a doctor, cannot afford a wasted visit, or share a phone with family** take a calm, **source-verified** next step — even in **Airplane Mode**, across **6 languages** (including Arabic RTL), with **zero accounts** and **zero chat logs saved on disk**.

> ### **[Download Official Signed Android App → https://clearstep.web.app](https://clearstep.web.app)**
> **Important:** APKs compiled directly from this repository default to a placeholder backend URL (`https://your-worker.workers.dev`) and **cannot** connect to ClearStep's private, rate-limited production backend. To try ClearStep live with all features enabled, **download the official signed APK from [clearstep.web.app](https://clearstep.web.app)**. This repository is published for judge inspection, code review, and self-hosting with your own Cloudflare Worker and API keys.

<p align="center">
  <img src="./docs/assets/screen-home.webp" alt="ClearStep Home Screen with Quick Exit, symptom input, voice mode, and offline care tiles" width="240" />
  &nbsp;&nbsp;
  <img src="./docs/assets/screen-quiz.webp" alt="ClearStep Red-Flag Check 6-step triage quiz across 9 symptom areas" width="240" />
  &nbsp;&nbsp;
  <img src="./docs/assets/screen-sos.webp" alt="ClearStep Offline SOS with 25 illustrated emergency first-aid guides" width="240" />
</p>

---

## Global Problem & Evidence

- **~4.5–4.6 billion people** lack full coverage for essential health services, and **~2 billion people** face severe financial hardship from out-of-pocket healthcare costs *(WHO & World Bank, 2025. Tracking universal health coverage: 2025 global monitoring report).*
- **40–80%** of spoken medical advice is forgotten immediately, and nearly half of remembered details are wrong *(Kessels, J R Soc Med 2003;96(5):219–222, PMC539473).*

---

## Why ClearStep Is Different

<p align="center">
  <img src="./docs/assets/clearstep-vs-wrappers.jpg" alt="Architecture comparison chart showing ClearStep vs AI wrappers and keyword checkers across offline safety, negation handling, verified citations, duplicate drug checks, and shared-phone privacy" width="820" />
</p>

| Capability | Generic AI Chatbot | Basic Keyword Checker | **ClearStep** |
|---|---:|---:|---:|
| Works in Airplane Mode | ❌ | ⚠️ Static | ✅ 22 rules + 25 SOS + QR |
| Handles negation (*"no chest pain"*) | ⚠️ Unpredictable | ❌ False alarms | ✅ Clause-level (`0%` FP in eval) |
| Live official medical citations | ❌ Can fabricate URLs | ❌ Static | ✅ NLM / RxNorm / openFDA / PubMed |
| Duplicate OTC ingredient check | ⚠️ Hallucinates | ❌ | ✅ RxNorm `RxCUI` lookup |
| Shared-phone privacy | ❌ Accounts & logs | ❌ Logs | ✅ Zero account, `FLAG_SECURE`, Quick Exit |

---

## Safety & Grounding Benchmark

<p align="center">
  <img src="./docs/assets/benchmark-table.jpg" alt="ClearStep 50-case safety benchmark comparing ClearStep Stage 0 (100% recall, 0% false alarms, 100% precision, 0.13 ms median) against a naive keyword checker (77.3% recall, 60.7% false alarms, 50.0% precision)" width="820" />
</p>

Reproducible benchmark in [`eval/`](./eval/) comparing **the real production [`worker/src/rules.ts`](./worker/src/rules.ts) module** (imported directly — no stale copy) against a naive substring-keyword baseline across **50 synthetic vignettes** covering emergencies, negation traps, stigma, cost/medicine, and **6 languages (`en`, `es`, `hi`, `fr`, `ar`, `sw`)**, plus live Worker checks against deployed endpoints ([`eval/results.json`](./eval/results.json)).

### 1. Stage 0 Safety Gate (50 Synthetic Cases)

| Metric | Naive Keyword Checker | **ClearStep Stage 0** |
|---|---:|---:|
| **Emergency Recall** (`TP / (TP+FN)`) | `77.3%` (`17/22` — missed 5) | **`100%` (`22/22`)** |
| **False-Positive ER Rate** (`FP / (FP+TN)`) | `60.7%` (`17/28` false alarms) | **`0%` (`0/28`)** |
| **Precision** (`TP / (TP+FP)`) | `50.0%` | **`100%`** |
| **Median Offline Latency** | — | **`0.125 ms`** |

### 2. Android Kotlin JVM Unit Tests (`app/src/test/.../SafetyRulesEngineTest.kt`)
- **`8/8` passed** (`0` failures, `0` skipped, `0.111 s`) via `.\gradlew.bat testDebugUnitTest` — verifying negation handling, conflicting clause splits (*"no chest pain yesterday, but crushing chest pain now"*), self-harm crisis escalation, pregnancy bleeding over tight budget, stroke FAST, pediatric IMCI, Spanish negation, and Hindi cardiac emergency.

### 3. Live Cloudflare Worker Probes (Historical Run)

| Probe | Measured Live Result | Notes |
|---|---|---|
| **Triage tier accuracy** (`4` cases) | **`100%` (`4/4`)** | Emergency overrides fired in `76 ms` & `105 ms` |
| **Non-emergency official sources** | **`100%` (`3/3` sources each)** | MedlinePlus, openFDA, RxNorm, PubMed HTTPS URLs |
| **Unverified / non-official URLs** | **`0`** | Deterministic `[S#]` citation gate + Critic audit |
| **Critic & citation stripping in action** | Active on live traffic | `strippedCitations: 1` on `neg-01`; `filtered_unsupported` on `cost-02` |
| **Medicine duplicate check** (`4` probes) | **`3/4` passed** (`2.55 s` median) | Caught `Advil + Motrin → ibuprofen`; `Tylenol + ibuprofen` & `metformin` clean. **Known limitation:** openFDA returned a NyQuil *Cough* variant omitting acetaminophen for generic `"NyQuil"` — multi-symptom cold brands vary by exact box label. |

> **Honest Limitations:** These 50 cases are **synthetic pre-registered safety vignettes — not a clinical trial or regulatory validation**. Real-world deployment requires clinician review, local emergency-number verification, and exact-box barcode/NDC lookup for multi-symptom OTC brands.

---

## Architecture (Zero Secret Keys in APK)

```mermaid
flowchart LR
    U["Android App<br/>(Kotlin + Compose)"] --> S0["Stage 0 On-Device Gate<br/>22 Negation-Aware Rules (&lt; 5 ms)"]
    S0 -->|"Emergency / Offline"| SOS["Urgent Lock + 25 SOS Guides<br/>+ Offline Doctor-Prep QR"]
    S0 -->|"Online Guidance"| W["Cloudflare Worker Proxy<br/>(Secrets stay server-side)"]
    W --> R["Parallel Public APIs<br/>MedlinePlus · RxNorm · openFDA · PubMed"]
    R --> G["LLM Synthesis + Citation Gate<br/>+ Independent Critic Audit"]
    G --> U
```

- **Android App (`app/`):** Kotlin, Jetpack Compose, Material 3 (`com.tensormind.clearstep`, `minSdk 24`, `compileSdk 37.1`, `targetSdk 36`).
  - **Shared-phone privacy:** Zero accounts, zero database chat logs, `allowBackup="false"`, `FLAG_SECURE` Privacy Shield, one-tap **`Quick Exit`** (`finishAndRemoveTask()`).
  - **Offline-first utilities:** 12 WHO-aligned guides (`assets/who_corpus.json`), 25 illustrated SOS checklists, bundled offline **ML Kit OCR (`16.0.1`)** Medicine Label Scanner (scoped `FileProvider` — **zero `CAMERA` permission**), `SpeechRecognizer` voice input, `TextToSpeech` read-aloud, `PrintManager` PDF export, and **on-device Offline Doctor-Prep QR** (`ZXing` core).
  - **Remote operational controls:** Firebase Remote Config status handling (`active`, `maintenance`, `temporarily_down`, `error_404`) preserving offline SOS access.
- **Cloudflare Worker Proxy (`worker/`):** TypeScript Worker holding all API keys exclusively in server-side secrets.
  - Parallel live retrieval: **MedlinePlus (NLM XML)** · **RxNorm REST (NLM)** · **openFDA Drug Label API** · **PubMed E-utilities (`esearch` + `efetch`)** + optional rate-limited clinic lookup (Google Maps/Photos via SerpApi).
  - Deterministic `[S#]` citation gate & raw-URL stripper + independent Critic LLM audit.

---

## Judge 60-Second Test Guide

Download the **official signed APK** from **[https://clearstep.web.app](https://clearstep.web.app)** (source builds do not connect to the live backend), then try these three flows:
1. **Negation Trap (Online):** `No chest pain, just mild sour burning after spicy meals for 2 days` → stays calm (`HOME`), cites official NLM/MedlinePlus sources.
2. **Medicine Label Scanner (On-Device OCR + Structured Report):** Open **Medicines** → scan a medicine strip/box (or tap a quick-try chip like **Ibuprofen** / **Paracetamol**) → confirm the extracted name → view plain-language uses, how it works, collapsible openFDA report counts, key/stop warnings, and on-device **Listen** read-aloud.
3. **Emergency & Offline Mode (Airplane Mode ON):** Turn on Airplane Mode → open **Offline SOS** or type `Crushing chest pain radiating to left arm and sweating` → instant urgent safety screen + illustrated guides + Doctor-Prep QR.

---

## App Size Optimization (100% Offline OCR Preserved)

Keeping ClearStep fast to download while keeping **bundled offline ML Kit OCR (`16.0.1`)** inside the APK (zero Play Store download needed):

| Build | APK Size | What Changed |
|---|---:|---|
| Debug (all 4 ABIs, unminified) | `67.86 MB` | Unoptimized Compose/Material Icons + `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` |
| **Release (R8 + keep rules + 3 ABIs)** | **`33.18 MB`** *(signed: `33.21 MB`)* | Drops only `x86_64` emulator bloat (`~11.1 MB`), keeps **`arm64-v8a`, `armeabi-v7a`, and `x86`** + full bundled offline ML Kit `.so` & `.tflite` models + explicit `proguard-rules.pro` keep rules for ML Kit `ComponentRegistrar`s and Kotlinx Serialization |

> **Compatibility:** Android **7.0 (API 24) → Android 16 (targetSdk 36)** (~99% of active Android devices), covering modern phones (`arm64-v8a`), older 32-bit phones (`armeabi-v7a`), and BlueStacks (`x86`) with **zero Play Services OCR download dependency**.

---

## Running & Self-Hosting (Code Review Only)

> **End users & judges:** Please install the official signed build from **[https://clearstep.web.app](https://clearstep.web.app)**.  
> Source builds default `WORKER_BASE_URL` to `https://your-worker.workers.dev` and **will not** connect to ClearStep's production backend, rate-limited APIs, or Remote Config controls. To run live online features from source, deploy your own Cloudflare Worker (`worker/`) with your own API keys.

### 1. Android App (Compile & Unit Tests)
```powershell
# Compile & run offline tests (uses placeholder backend URL)
.\gradlew.bat testDebugUnitTest assembleDebug

# Optional: point to YOUR OWN deployed Cloudflare Worker (public HTTPS only, zero API keys in APK)
.\gradlew.bat assembleDebug -Pclearstep.workerUrl=https://your-worker.workers.dev
```

### 2. Cloudflare Worker Proxy (`worker/`)
Uses the official `cf` CLI (`cloudflare.config.ts`). Set secrets server-side — never commit keys:
```powershell
cd worker
npm install
npm run typecheck
cf deploy
```

### 3. Safety & Grounding Benchmark (`eval/`)
```powershell
# Offline Stage 0 rules check (imports real worker/src/rules.ts)
node eval/run.mjs

# Include live Worker probes (/api/medicine + /api/triage)
node eval/run.mjs --worker=https://your-worker.workers.dev
```

---

## Attribution & Non-Diagnostic Notice

> ClearStep provides educational health-access guidance and verified public source links — **not a medical diagnosis, prescription, or substitute for a licensed healthcare professional**. In an emergency, contact local emergency services immediately. Free confidential crisis directory: [findahelpline.com](https://findahelpline.com/).

*This product uses publicly available data from the U.S. National Library of Medicine (NLM), National Institutes of Health, Department of Health and Human Services; NLM is not responsible for the product and does not endorse or recommend this or any other product.* Also cites WHO & World Bank (2025) and openFDA public-domain drug labeling.

---

## Copyright & License

© 2026 TensorMind Tech. **All Rights Reserved.**  
This repository is proprietary and confidential (see [LICENSE](./LICENSE)). No permission is granted to copy, modify, redistribute, fork, or use any part of this project without prior written authorization.
