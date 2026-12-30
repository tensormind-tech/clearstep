# ClearStep — Verified, Zero-Account Healthcare Access on Android

> **HackTheCure Submission** · Track: **Healthcare Access & Equity** · 100% Fresh Kotlin + Jetpack Compose Android App + Cloudflare Worker Proxy

ClearStep helps people who **cannot easily reach a doctor, cannot afford a wasted visit, or feel too embarrassed to ask** take a calm, **source-verified** next step — even in **Airplane Mode**, across **6 languages** (including Arabic RTL), with **zero accounts** and **zero chat history saved on disk**.

---

## Global Problem & Evidence

- **~4.5–4.6 billion people** lack full coverage for essential health services, and **~2 billion people** face severe financial hardship from out-of-pocket healthcare costs *(WHO & World Bank, 2025. Tracking universal health coverage: 2025 global monitoring report).*
- **40–80%** of spoken medical advice is forgotten immediately, and nearly half of remembered details are wrong *(Kessels, J R Soc Med 2003;96(5):219–222, PMC539473).*

---

## Architecture (Zero Secret Keys in APK)

- **Android App (`app/`):** Kotlin, Jetpack Compose, Material 3 (`com.tensormind.clearstep`, `minSdk 24`, `compileSdk 36.1`).
  - **Stage 0 on-device engine (`SafetyRulesEngine.kt`):** 22 negation-aware global red-flag rules (`< 5 ms`, works in Airplane Mode).
  - **Bundled WHO-aligned corpus (`assets/who_corpus.json`):** 12 verified offline guides with BM25 search.
  - **Shared-phone privacy:** Zero accounts, zero database chat logs, `allowBackup="false"`, `FLAG_SECURE` Privacy Shield, one-tap **`Quick Exit`** (`finishAndRemoveTask()`).
  - **Native utilities:** `SpeechRecognizer` voice input, `TextToSpeech` read-aloud, `PrintManager` PDF export, and **on-device Offline Doctor-Prep QR** (`ZXing` core — zero `CAMERA` permission!).
- **Cloudflare Worker Proxy (`worker/`):** TypeScript Worker holding `GROQ_API_KEY` exclusively in Worker secrets (`wrangler secret put`).
  - Parallel live retrieval: **MedlinePlus (NLM XML)** · **RxNorm REST (NLM)** · **openFDA Drug Label API** · **PubMed E-utilities (`esearch` + `efetch`)** + 12–24h non-PII edge cache.
  - Deterministic `[S#]` citation gate & raw-URL stripper + independent Critic LLM audit.
  - Multi-med **`GET /api/medicine?q=...`** resolving brands → generics & catching **duplicate active ingredients** (e.g., `Tylenol + NyQuil → Acetaminophen, RxCUI 161`).
- **Evaluation Harness (`eval/`):** 35 synthetic clinical, negation, stigma, cost, and multilingual vignettes comparing ClearStep Stage 0 against a naive substring baseline.

---

## Quick Start

### 1. Android App (Android Studio or CLI)
```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```
Point to your deployed Cloudflare Worker URL (public HTTPS only, **no API keys**):
```powershell
.\gradlew.bat assembleDebug -Pclearstep.workerUrl=https://your-worker.workers.dev
```

### 2. Cloudflare Worker Proxy (`worker/`)
```powershell
cd worker
npm install
Copy-Item .dev.vars.example .dev.vars   # paste your GROQ_API_KEY locally (gitignored)
npm run typecheck
npm run dev
# Deploy:
npx wrangler secret put GROQ_API_KEY
npm run deploy
```

### 3. Safety Benchmark (`eval/`)
```powershell
node eval/run.mjs
```

---

## Attribution & Non-Diagnostic Notice

> ClearStep provides educational health-access guidance and verified public source links — **not a medical diagnosis, prescription, or substitute for a licensed healthcare professional**. In an emergency, contact local emergency services immediately. Free confidential crisis directory: [findahelpline.com](https://findahelpline.com/).

*This product uses publicly available data from the U.S. National Library of Medicine (NLM), National Institutes of Health, Department of Health and Human Services; NLM is not responsible for the product and does not endorse or recommend this or any other product.* Also cites WHO & World Bank (2025) and openFDA public-domain drug labeling.

---

## Copyright & License

© 2026 TensorMind Tech. **All Rights Reserved.**  
This repository is proprietary and confidential (see [LICENSE](./LICENSE)). No permission is granted to copy, modify, redistribute, fork, or use any part of this project without prior written authorization.
