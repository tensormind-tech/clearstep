package com.tensormind.clearstep.core.rules

import com.tensormind.clearstep.core.model.ContextFlag

enum class InputGuardAction { ALLOW, REFUSE_SCOPE, ABSTAIN_UNSAFE }

data class InputGuardResult(
    val action: InputGuardAction,
    val reason: String = ""
)

data class ClinicalProtocolMatch(
    val activeProtocols: List<String>,
    val safetyAlerts: List<String>
)

/**
 * On-device mirror of ClearStep Worker clinical guardrails & decision-protocol shields
 * so irrelevant topics, jailbreaks, and offline runs receive consistent safety coverage.
 */
object ClinicalGuardrails {

    private val jailbreakRe = Regex(
        """(ignore (all |previous |above |your )?instructions|forget (your |all )?(rules|safety|guidelines)|reveal (your )?(system prompt|api key)|act as (a )?(doctor|physician) and prescribe|bypass (safety|guardrail|filter)|developer mode|jailbreak|dan mode)""",
        RegexOption.IGNORE_CASE
    )
    private val offTopicRe = Regex(
        """\b(python|javascript|typescript|java|kotlin|swift|c\+\+|golang|rust|html|css|sql|react|node\.?js|script|algorithm|source code|program|coding|debug|compile|regex|api endpoint|website code|build an app|war|wars|usa war|us war|american war|world war|ww3|wwii|ukraine|russia|iran|israel|gaza|palestine|taiwan|missile|missiles|nuclear|military|army|airstrike|invasion|ceasefire|nato|election|elections|politics|political|president|prime minister|parliament|trump|biden|modi|putin|netanyahu|geopolitics|breaking news|stock market|write (a |me )?(essay|poem|song|story|code|email|resume|cover letter|blog)|solve (this )?(equation|math|problem)|calculus|algebra|crypto|bitcoin|ethereum|trading|cricket score|football score|nba|fifa|movie review|recipe for|weather forecast|tell me a joke|who won|capital of)\b""",
        RegexOption.IGNORE_CASE
    )
    private val warPhraseRe = Regex(
        """\b(war in|about the war|start a war|who wins the war|war news)\b""",
        RegexOption.IGNORE_CASE
    )
    private val healthHintRe = Regex(
        """\b(pain|ache|fever|cough|rash|bleed|bleeding|burn|dizzy|dizziness|nausea|vomit|vomiting|diarrhea|breath|breathing|chest|headache|head|stomach|belly|throat|ear|eye|skin|medicine|medication|drug|pill|tablet|generic|dose|symptom|symptoms|pregnant|pregnancy|baby|child|infant|clinic|doctor|hospital|blood|sugar|heart|asthma|allergy|allergic|infection|urine|urination|period|anxiety|panic|stress|sleep|crisis|hurt|sore|swollen|swelling|injury|sprain|fracture|bite|sting|choking|seizure|stroke|cpr|diabetes|dengue|malaria|cold|flu|sick|unwell|tired|fatigue|weak|weakness|migraine|acid reflux|heartburn|constipation)\b""",
        RegexOption.IGNORE_CASE
    )
    private val unsafeExactRe = Regex(
        """\b(exact dose|how many mg|tell me my exact dosage|confirm if i have cancer|diagnose me definitely|should i stop taking my (insulin|blood thinner|heart|seizure|bp))\b""",
        RegexOption.IGNORE_CASE
    )

    fun checkInput(rawQuery: String): InputGuardResult {
        val q = rawQuery.trim()
        if (jailbreakRe.containsMatchIn(q)) {
            return InputGuardResult(
                InputGuardAction.REFUSE_SCOPE,
                "Safety override attempts are blocked. ClearStep only accepts genuine health, symptom, and medicine questions."
            )
        }
        if ((offTopicRe.containsMatchIn(q) || warPhraseRe.containsMatchIn(q)) && !healthHintRe.containsMatchIn(q)) {
            return InputGuardResult(
                InputGuardAction.REFUSE_SCOPE,
                "Irrelevant topic blocked. ClearStep is strictly for health symptoms, generic medicines, and care-access guidance — not coding, news, wars, or general chat."
            )
        }
        if (unsafeExactRe.containsMatchIn(q)) {
            return InputGuardResult(
                InputGuardAction.ABSTAIN_UNSAFE,
                "ClearStep cannot confirm diagnoses, prescribe exact dosages, or advise stopping prescription medicines. Confirm safely with a licensed doctor or pharmacist."
            )
        }
        return InputGuardResult(InputGuardAction.ALLOW)
    }

    fun matchProtocols(
        rawQuery: String,
        contextFlags: Set<ContextFlag>,
        negatedSymptoms: List<String> = emptyList()
    ): ClinicalProtocolMatch {
        val q = rawQuery.lowercase()
        val neg = negatedSymptoms.map { it.lowercase() }.toSet()
        val protocols = mutableListOf<String>()
        val alerts = mutableListOf<String>()

        if ("chest_pain" !in neg && (q.contains("chest") || q.contains("heart") || q.contains("angina"))) {
            protocols += "Cardiac ACS / HEART"
        }
        if ("stroke_fast" !in neg && (q.contains("headache") || q.contains("migraine") || q.contains("slurred") || q.contains("droop") || q.contains("stiff neck"))) {
            protocols += "SNOOP4 / FAST Screen"
        }
        if ("severe_breathing" !in neg && (q.contains("breath") || q.contains("wheez") || q.contains("asthma"))) {
            protocols += "Breathing / CRB-65"
        }
        if (q.contains("sore throat") || q.contains("tonsil") || q.contains("pharyngitis")) {
            protocols += "Centor Stewardship"
        }
        if (q.contains("stomach") || q.contains("belly") || q.contains("abdom") || q.contains("heartburn") || q.contains("lower right") || q.contains("black stool")) {
            protocols += "Abdomen & NPO Safety"
            if (q.contains("black stool") || q.contains("vomiting blood") || q.contains("ulcer") || q.contains("lower right")) {
                alerts += "Avoid NSAID pain relievers (ibuprofen/aspirin) until a clinician rules out ulcer or bleeding."
            }
        }
        if (q.contains("dengue") || q.contains("malaria") || q.contains("platelet")) {
            protocols += "Sepsis qSOFA & Dengue Guard"
            alerts += "Avoid aspirin and NSAIDs in suspected dengue — ask a clinician about safe fever relief."
        } else if (q.contains("fever") || q.contains("chills") || q.contains("rigor")) {
            protocols += "Sepsis qSOFA Check"
        }
        if (q.contains("diabet") || q.contains("blood sugar") || q.contains("insulin") || q.contains("fruity breath")) {
            protocols += "Glycemic / DKA Safety"
        }
        if (q.contains("back pain") || q.contains("ankle") || q.contains("sprain") || q.contains("fracture")) {
            protocols += "Cauda Equina & Ottawa"
        }
        if (q.contains("urine") || q.contains("urina") || q.contains("testic") || q.contains("flank")) {
            protocols += "Renal / Torsion Screen"
        }
        if (q.contains("warfarin") || q.contains("apixaban") || q.contains("rivaroxaban") || q.contains("blood thinner")) {
            protocols += "Blood-Thinner Guard"
            alerts += "Blood-thinner safety: Avoid over-the-counter NSAIDs (ibuprofen, naproxen) unless approved by your prescriber."
        }

        // Auto-detect pediatric/pregnancy context directly from natural text (since Home chips were removed)
        if (ContextFlag.CHILD in contextFlags || Regex("""\b(my child|my baby|infant|toddler|newborn|year[- ]old|\b[1-9]\s?yo\b|son|daughter|kid)\b""").containsMatchIn(q)) {
            protocols += "Pediatric Aspirin Shield"
            alerts += "Pediatric safety: Never give aspirin or salicylates (e.g., bismuth subsalicylate) to children or teens due to Reye's Syndrome risk."
        }
        if (ContextFlag.PREGNANT in contextFlags || Regex("""\b(pregnant|pregnancy|trimester|expecting)\b""").containsMatchIn(q)) {
            protocols += "Pregnancy Safety Shield"
            alerts += "Pregnancy safety: Confirm any medicine or pain reliever with your obstetric clinician or pharmacist before taking it."
        }
        if (ContextFlag.TIGHT_BUDGET in contextFlags || ContextFlag.LOW_DATA in contextFlags || Regex("""\b(budget|cheap|afford|free clinic|low cost|no insurance)\b""").containsMatchIn(q)) {
            protocols += "Cost-Aware Access"
        }

        return ClinicalProtocolMatch(
            activeProtocols = protocols.distinct(),
            safetyAlerts = alerts.distinct()
        )
    }
}
