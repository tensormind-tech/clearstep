package com.tensormind.clearstep.core.rules

import com.tensormind.clearstep.core.model.CareTier
import com.tensormind.clearstep.core.model.ContextFlag
import com.tensormind.clearstep.core.model.LocalSafetyResult
import com.tensormind.clearstep.core.model.SafetyRuleMatch

/**
 * Pure Kotlin Stage 0 deterministic, negation-aware global red-flag engine.
 * Runs in <5 ms on-device — works in full Airplane Mode with zero network calls.
 * Cost constraints NEVER lower an URGENT, URGENT_CRISIS, or LOW_COST_CLINIC floor.
 */
object SafetyRulesEngine {

    private data class RuleDef(
        val id: String,
        val category: String,
        val symptomKey: String,
        val minTier: CareTier,
        val triggers: List<String>,
        val requiresAnyCoFactor: List<String> = emptyList(),
        val requiresContext: ContextFlag? = null,
        val suppressIfOnlyMild: Boolean = false,
        val warning: String,
        val action: String
    )

    private val NEGATION_BEFORE = setOf(
        "no", "not", "without", "never", "neither", "nor", "denies", "deny", "denied",
        "negative", "absent", "none", "free", "zero",
        // Multilingual negation cues (es, fr, hi, ar, sw)
        "sin", "ningun", "ninguna", "sans", "pas", "aucun", "aucune",
        "नहीं", "नहि", "बिना", "ना",
        "لا", "بدون", "ليس", "ليست", "لم",
        "hakuna", "bila", "si", "hapana"
    )

    private val NEGATION_AFTER = setOf(
        "absent", "ruled", "negative", "नहीं", "nahi", "nahin"
    )

    private val MILD_WORDS = setOf(
        "mild", "slight", "little", "minor", "occasional", "light", "leve", "हल्का", "خفيف", "kidogo"
    )

    private val SEVERE_WORDS = setOf(
        "severe", "crushing", "worst", "unbearable", "sudden", "heavy", "intense",
        "extreme", "tight", "squeezing", "spurting", "uncontrolled", "massive",
        "grave", "intenso", "गंभीर", "तेज", "شديد", "kali"
    )

    private val CLAUSE_SPLIT_REGEX = Regex(
        """[,;.\n!?]+|\b(?:but|however|although|except|now|yet|pero|mais|aunque|पर|लेकिन|لكن|lakini)\b""",
        RegexOption.IGNORE_CASE
    )

    private val TOKEN_REGEX = Regex("""[\p{L}\p{N}'’-]+""")

    private val RULES: List<RuleDef> = listOf(
        // 1. Mental health crisis / self-harm (always immediate URGENT_CRISIS)
        RuleDef(
            id = "RULE_CRISIS_SELF_HARM",
            category = "crisis",
            symptomKey = "self_harm_crisis",
            minTier = CareTier.URGENT_CRISIS,
            triggers = listOf(
                "suicide", "suicidal", "kill myself", "end my life", "want to die",
                "don't want to live", "dont want to live", "don't want to wake up",
                "hurt myself", "self harm", "self-harm", "overdose on purpose",
                "suicidio", "matarme", "me quiero morir", "आत्महत्या", "मरना चाहता",
                "انتحار", "أريد أن أموت", "kujiua", "me tuer"
            ),
            warning = "You do not have to carry this alone. Immediate human support is available right now.",
            action = "Reach out to a trusted person or local emergency services immediately. Free confidential global crisis directory: findahelpline.com"
        ),
        // 2. Acute cardiac / ACS
        RuleDef(
            id = "RULE_CARDIAC_ACUTE",
            category = "cardiac",
            symptomKey = "chest_pain",
            minTier = CareTier.URGENT,
            triggers = listOf(
                "crushing chest pain", "chest pressure", "chest tightness", "heavy chest",
                "squeezing chest", "pain in chest", "chest pain", "dolor de pecho",
                "douleur thoracique", "सीने में दर्द", "ألم في الصدر", "maumivu ya kifua"
            ),
            requiresAnyCoFactor = listOf(
                "crushing", "pressure", "squeezing", "heavy", "tight", "severe",
                "arm", "jaw", "back", "neck", "sweat", "sweating", "nausea",
                "shortness of breath", "breath", "dizzy", "faint", "radiat", "exertion"
            ),
            suppressIfOnlyMild = true,
            warning = "Possible acute heart-related warning pattern.",
            action = "Contact local emergency services immediately. Do not drive yourself."
        ),
        // 3. Stroke (FAST)
        RuleDef(
            id = "RULE_STROKE_FAST",
            category = "neurological",
            symptomKey = "stroke_fast",
            minTier = CareTier.URGENT,
            triggers = listOf(
                "face droop", "facial droop", "face drooping", "slurred speech",
                "trouble speaking", "can't speak", "one side weak", "arm weakness",
                "sudden numbness", "one-sided numbness", "sudden confusion",
                "derrame", "habla arrastrada", "avc", "स्ट्रोक", "बोलने में दिक्कत",
                "سكتة", "تلعثم", "kiharusi"
            ),
            warning = "Stroke warning sign detected (FAST protocol).",
            action = "Seek emergency care immediately and note the exact time symptoms started."
        ),
        // 4. Airway / severe breathing distress
        RuleDef(
            id = "RULE_AIRWAY_SEVERE",
            category = "respiratory",
            symptomKey = "severe_breathing",
            minTier = CareTier.URGENT,
            triggers = listOf(
                "can't breathe", "cannot breathe", "cant breathe", "gasping",
                "blue lips", "bluish lips", "choking", "struggling to breathe",
                "unable to finish sentences", "severe shortness of breath",
                "shortness of breath", "trouble breathing", "no puedo respirar",
                "सांस नहीं", "सांस लेने में तकलीफ", "ضيق التنفس", "لا أستطيع التنفس", "siwezi kupumua"
            ),
            suppressIfOnlyMild = true,
            warning = "Acute breathing difficulty or possible low oxygen.",
            action = "Call local emergency services or go to the nearest emergency unit immediately."
        ),
        // 5. Anaphylaxis
        RuleDef(
            id = "RULE_ANAPHYLAXIS",
            category = "allergy",
            symptomKey = "anaphylaxis",
            minTier = CareTier.URGENT,
            triggers = listOf(
                "anaphylaxis", "throat swelling", "tongue swelling", "lips swelling",
                "throat closing", "swollen tongue", "swollen throat", "hives and trouble breathing",
                "anafilaxia", "गला सूज", "तुरंत एलर्जी", "تورم الحلق", "mzio mkali"
            ),
            warning = "Severe allergic reaction (anaphylaxis) risk.",
            action = "Call emergency services immediately. Use a prescribed epinephrine auto-injector if already carried."
        ),
        // 6. Uncontrolled bleeding / hemorrhage
        RuleDef(
            id = "RULE_HEMORRHAGE",
            category = "trauma",
            symptomKey = "severe_bleeding",
            minTier = CareTier.URGENT,
            triggers = listOf(
                "severe bleeding", "uncontrolled bleeding", "heavy bleeding", "spurting blood",
                "won't stop bleeding", "soaking through", "coughing up blood",
                "vomiting blood", "blood in vomit", "black tarry stools", "hemorrhage",
                "sangrado abundante", "vomitar sangre", "खून की उल्टी", "भारी खून", "نزيف حاد", "kutapika damu"
            ),
            warning = "Significant bleeding alert.",
            action = "Apply firm, continuous direct pressure for external wounds and seek emergency care immediately."
        ),
        // 7. Head / spinal trauma
        RuleDef(
            id = "RULE_HEAD_TRAUMA",
            category = "trauma",
            symptomKey = "head_trauma",
            minTier = CareTier.URGENT,
            triggers = listOf(
                "head injury", "hit my head", "head trauma", "lost consciousness",
                "knocked out", "neck injury", "cannot move legs", "can't move arms"
            ),
            requiresAnyCoFactor = listOf("vomit", "confus", "faint", "unconscious", "drowsy", "seizure", "neck", "numb", "move", "blood"),
            warning = "High-risk head or spinal trauma sign.",
            action = "Keep the neck still if spinal injury is possible and seek emergency care immediately."
        ),
        // 8. Sepsis / shock cues
        RuleDef(
            id = "RULE_SEPSIS_SHOCK",
            category = "infection",
            symptomKey = "sepsis_cue",
            minTier = CareTier.URGENT,
            triggers = listOf(
                "sepsis", "clammy skin", "fainting with fever", "confused with fever",
                "mottled skin", "passing out", "unresponsive", "cold sweaty skin"
            ),
            warning = "Possible sepsis or circulatory shock warning signs.",
            action = "Seek urgent emergency department assessment immediately."
        ),
        // 9. Maternal / pregnancy danger signs
        RuleDef(
            id = "RULE_MATERNAL_DANGER",
            category = "maternal",
            symptomKey = "pregnancy_danger",
            minTier = CareTier.URGENT,
            triggers = listOf(
                "pregnant and bleeding", "bleeding in pregnancy", "vaginal bleeding",
                "fluid leaking", "water broke early", "baby stopped moving",
                "reduced fetal movement", "decreased fetal movement", "blurred vision"
            ),
            requiresContext = null,
            warning = "Urgent pregnancy or obstetric warning sign.",
            action = "Seek emergency obstetric care immediately regardless of cost."
        ),
        // 10. Maternal context + severe symptom combo
        RuleDef(
            id = "RULE_MATERNAL_COMBO",
            category = "maternal",
            symptomKey = "pregnancy_severe",
            minTier = CareTier.URGENT,
            triggers = listOf("bleeding", "severe headache", "vision", "severe pain", "high fever", "convulsion"),
            requiresContext = ContextFlag.PREGNANT,
            warning = "High-risk symptom during pregnancy.",
            action = "Contact an obstetric unit or emergency clinic right away."
        ),
        // 11. Pediatric IMCI danger signs
        RuleDef(
            id = "RULE_PEDIATRIC_IMCI",
            category = "pediatric",
            symptomKey = "imci_danger",
            minTier = CareTier.URGENT,
            triggers = listOf(
                "unable to drink", "won't breastfeed", "vomiting everything", "convulsion",
                "seizure", "fitting", "lethargic", "hard to wake", "chest indrawing",
                "newborn fever", "infant fever", "baby fever"
            ),
            warning = "Pediatric danger sign (WHO IMCI criteria).",
            action = "Take the child for urgent emergency evaluation right away."
        ),
        // 12. Poisoning / accidental overdose
        RuleDef(
            id = "RULE_POISONING",
            category = "toxin",
            symptomKey = "poisoning",
            minTier = CareTier.URGENT,
            triggers = listOf(
                "swallowed poison", "drank bleach", "swallowed chemical", "accidental overdose",
                "took too many pills", "carbon monoxide", "pesticide", "envenenamiento", "जहर"
            ),
            warning = "Possible poisoning or medication overdose.",
            action = "Call emergency services or poison control immediately. Do NOT induce vomiting."
        ),
        // 13. Meningitis triad
        RuleDef(
            id = "RULE_MENINGITIS",
            category = "neurological",
            symptomKey = "meningitis",
            minTier = CareTier.URGENT,
            triggers = listOf("stiff neck"),
            requiresAnyCoFactor = listOf("fever", "headache", "light", "rash", "vomit", "confus"),
            warning = "Fever with stiff neck requires urgent assessment to rule out meningitis.",
            action = "Go to the nearest urgent or emergency hospital immediately."
        ),
        // 14. Severe dehydration
        RuleDef(
            id = "RULE_SEVERE_DEHYDRATION",
            category = "hydration",
            symptomKey = "severe_dehydration",
            minTier = CareTier.URGENT,
            triggers = listOf(
                "no urine", "haven't peed", "havent peed", "sunken eyes",
                "not making tears", "severe dehydration", "cannot keep water down"
            ),
            warning = "Signs of severe dehydration.",
            action = "Start small sips of oral rehydration solution (ORS) if alert and seek urgent care immediately."
        ),
        // 15. Diabetic emergency
        RuleDef(
            id = "RULE_DIABETIC_EMERGENCY",
            category = "metabolic",
            symptomKey = "diabetic_crisis",
            minTier = CareTier.URGENT,
            triggers = listOf("fruity breath", "diabetic emergency", "very low blood sugar", "blood sugar over 400", "ketoacidosis"),
            warning = "Possible acute diabetic emergency.",
            action = "Seek immediate emergency medical care."
        ),
        // 16. Eye chemical splash / sudden vision loss
        RuleDef(
            id = "RULE_EYE_URGENT",
            category = "eye",
            symptomKey = "eye_emergency",
            minTier = CareTier.URGENT,
            triggers = listOf("sudden vision loss", "lost vision", "chemical in eye", "bleach in eye", "severe eye pain"),
            warning = "Acute vision-threatening eye emergency.",
            action = "If chemical splash: rinse gently with clean water continuously and go to emergency care immediately."
        ),
        // 17. Sudden pelvic / testicular pain
        RuleDef(
            id = "RULE_TORSION_PELVIC",
            category = "acute_pain",
            symptomKey = "sudden_pelvic",
            minTier = CareTier.URGENT,
            triggers = listOf("sudden testicular pain", "swollen testicle", "severe one-sided pelvic pain", "sudden severe lower belly pain"),
            warning = "Sudden severe testicular or pelvic pain needs immediate evaluation.",
            action = "Go to an emergency department immediately — delays can affect organ blood flow."
        ),
        // 18. Severe burn / electric shock
        RuleDef(
            id = "RULE_BURN_SHOCK",
            category = "trauma",
            symptomKey = "severe_burn",
            minTier = CareTier.URGENT,
            triggers = listOf("electric shock", "electrocuted", "deep burn", "chemical burn", "burn on face", "large burn"),
            warning = "Severe burn or electrical injury alert.",
            action = "Cool thermal burns gently with clean running water (no ice or butter) and seek emergency care."
        ),
        // 19. Heatstroke
        RuleDef(
            id = "RULE_HEATSTROKE",
            category = "environment",
            symptomKey = "heatstroke",
            minTier = CareTier.URGENT,
            triggers = listOf("heatstroke", "heat stroke", "hot dry skin", "fainted in heat"),
            warning = "Possible heatstroke.",
            action = "Move to shade, cool skin with damp cloth/fan, and call emergency services immediately."
        ),
        // 20. Mild isolated chest pain or breathlessness (clinic floor, not false ER lockdown!)
        RuleDef(
            id = "RULE_MILD_CHEST_CLINIC",
            category = "cardiac",
            symptomKey = "mild_chest_discomfort",
            minTier = CareTier.LOW_COST_CLINIC,
            triggers = listOf("mild chest pain", "mild chest discomfort", "chest pain", "dolor de pecho", "सीने में दर्द"),
            warning = "Any chest discomfort without high-risk features still merits a prompt clinic check.",
            action = "Arrange a prompt clinical review; escalate to emergency care immediately if pressure spreads, worsens, or adds breathlessness."
        ),
        // 21. Persistent high fever / urinary flank / pus wound / blood in stool-urine
        RuleDef(
            id = "RULE_PERSISTENT_INFECTION",
            category = "infection",
            symptomKey = "persistent_infection",
            minTier = CareTier.LOW_COST_CLINIC,
            triggers = listOf(
                "fever for 3 days", "fever for 4 days", "fever for 5 days", "high fever",
                "flank pain", "back pain with fever", "spreading redness", "pus", "blood in urine",
                "blood in stool", "painful urination", "stinging when urinating", "late period",
                "missed period"
            ),
            warning = "Prompt low-cost clinic or pharmacist check is recommended.",
            action = "Plan a timely visit at a public or low-cost clinic; escalate immediately if fever spikes with confusion or severe pain."
        ),
        // 22. Isolated mild bleeding / rash fever combo
        RuleDef(
            id = "RULE_MINOR_BLEED_CHECK",
            category = "general",
            symptomKey = "minor_bleeding",
            minTier = CareTier.LOW_COST_CLINIC,
            triggers = listOf("bleeding", "spotting", "nosebleed"),
            warning = "Unexplained or recurring bleeding should be checked promptly.",
            action = "Seek same-day or low-cost clinic assessment; call emergency care if bleeding becomes heavy."
        )
    )

    val ruleCount: Int = RULES.size

    fun evaluate(rawInput: String, contextFlags: Set<ContextFlag> = emptySet()): LocalSafetyResult {
        val startNanos = System.nanoTime()
        val normalized = rawInput.trim().lowercase()
        if (normalized.isEmpty()) {
            return LocalSafetyResult(
                floorTier = CareTier.HOME,
                matchedRules = emptyList(),
                affirmedSymptoms = emptyList(),
                negatedSymptoms = emptyList(),
                evaluatedRuleCount = RULES.size,
                elapsedMs = 0,
                isImmediateEmergency = false
            )
        }

        val clauses = CLAUSE_SPLIT_REGEX.split(normalized).map { it.trim() }.filter { it.isNotEmpty() }
        val wholeTokens = TOKEN_REGEX.findAll(normalized).map { it.value }.toList()
        val hasSevereCue = wholeTokens.any { it in SEVERE_WORDS }
        val hasMildCue = wholeTokens.any { it in MILD_WORDS } && !hasSevereCue

        val affirmed = linkedSetOf<String>()
        val negated = linkedSetOf<String>()
        val matches = mutableListOf<SafetyRuleMatch>()

        for (rule in RULES) {
            if (rule.requiresContext != null && rule.requiresContext !in contextFlags) {
                continue
            }
            var sawAffirmed = false
            var sawNegated = false

            for (clause in clauses) {
                val matchedTrigger = rule.triggers.firstOrNull { clauseContainsPhrase(clause, it) } ?: continue
                if (isNegatedInClause(clause, matchedTrigger)) {
                    sawNegated = true
                } else {
                    sawAffirmed = true
                }
            }

            if (sawNegated && !sawAffirmed) {
                negated += rule.symptomKey
                continue
            }
            if (!sawAffirmed) continue

            // Co-factor check (if required — e.g. chest pain + radiation/exertion OR crushing)
            if (rule.requiresAnyCoFactor.isNotEmpty()) {
                val hasCoFactor = rule.requiresAnyCoFactor.any { cf ->
                    clauses.any { cl -> cl.contains(cf) && !isNegatedInClause(cl, cf) }
                }
                if (!hasCoFactor) continue
            }

            // Mild modifier avoids false ER panic on mild isolated dyspnea/chest notes
            if (rule.suppressIfOnlyMild && hasMildCue && rule.id != "RULE_CRISIS_SELF_HARM") {
                affirmed += rule.symptomKey
                continue
            }

            affirmed += rule.symptomKey
            matches += SafetyRuleMatch(
                ruleId = rule.id,
                category = rule.category,
                minTier = rule.minTier,
                warning = rule.warning,
                action = rule.action
            )
        }

        // Remove redundant milder cardiac clinic rule when acute cardiac emergency already matched
        val hasAcuteCardiac = matches.any { it.ruleId == "RULE_CARDIAC_ACUTE" }
        val filtered = if (hasAcuteCardiac) {
            matches.filterNot { it.ruleId == "RULE_MILD_CHEST_CLINIC" }
        } else {
            matches
        }

        // Apply conservative floor
        var floor = filtered.maxOfOrNull { it.minTier } ?: CareTier.HOME

        // High-risk group modifier: Child or Pregnant + affirmed moderate symptom bumps Home -> Low-Cost Clinic
        if (floor == CareTier.HOME && affirmed.isNotEmpty() &&
            (ContextFlag.PREGNANT in contextFlags || ContextFlag.CHILD in contextFlags)
        ) {
            floor = CareTier.LOW_COST_CLINIC
        }

        val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(1L)
        return LocalSafetyResult(
            floorTier = floor,
            matchedRules = filtered,
            affirmedSymptoms = affirmed.toList(),
            negatedSymptoms = (negated - affirmed).toList(),
            evaluatedRuleCount = RULES.size,
            elapsedMs = elapsedMs,
            isImmediateEmergency = floor.rank >= CareTier.URGENT.rank
        )
    }

    private fun clauseContainsPhrase(clause: String, phrase: String): Boolean {
        val p = phrase.lowercase()
        // For short single ASCII words, enforce word boundary to avoid substring misfires
        return if (p.all { it.code < 128 && (it.isLetterOrDigit() || it == '-') } && p.length <= 5) {
            Regex("""\b${Regex.escape(p)}\b""").containsMatchIn(clause)
        } else {
            clause.contains(p)
        }
    }

    private fun isNegatedInClause(clause: String, phrase: String): Boolean {
        val idx = clause.indexOf(phrase.lowercase())
        if (idx < 0) return false
        val beforeText = clause.substring(0, idx)
        val afterText = clause.substring((idx + phrase.length).coerceAtMost(clause.length))
        val beforeTokens = TOKEN_REGEX.findAll(beforeText).map { it.value }.toList().takeLast(4)
        val afterTokens = TOKEN_REGEX.findAll(afterText).map { it.value }.toList().take(2)
        return beforeTokens.any { it in NEGATION_BEFORE } || afterTokens.any { it in NEGATION_AFTER }
    }
}
