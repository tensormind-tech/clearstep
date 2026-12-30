import { bindings, defineConfig } from "cf/config";

/**
 * Secret-like files were detected but not read or migrated: .dev.vars, .dev.vars.example. Only `secrets.required` entries are migrated.
 * @see https://developers.cloudflare.com/workers/configuration/secrets/
 */

export default defineConfig({
	worker: {
		name: "clearstep-api",
		compatibilityDate: "2026-12-30",
		entrypoint: "src/index.ts",
		observability: {
			enabled: true,
			headSamplingRate: 1,
			traces: {
				enabled: true,
				headSamplingRate: 0.25,
			},
		},
		env: {
			GROQ_FAST_MODEL: bindings.text("openai/gpt-oss-20b"),
			GROQ_SYNTH_MODEL: bindings.text("openai/gpt-oss-120b"),
			NCBI_TOOL: bindings.text("clearstep"),
			NCBI_EMAIL: bindings.text("contact@clearstep.example"),
			FIREBASE_PROJECT_ID: bindings.text("medintelli-team"),
			FIREBASE_DATABASE_URL: bindings.text("https://medintelli-team-default-rtdb.firebaseio.com"),
		},
	},
});
