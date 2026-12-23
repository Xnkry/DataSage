# DataSage

Java 21 + JavaFX/FXML desktop app with real MariaDB signup/sign-in, a native animated data globe, and a dashboard styled around white surfaces, blue charts, and pastel accents.

Run from this folder:

```sh
./run.sh
```

The launcher loads the local `.env`, then starts JavaFX. This workspace is configured for the existing `datasage` MariaDB database with a dedicated `datasage_app` database user. Create an account in the app, then sign in. The old public demo account has been removed. After login, the analytics workspace supports CSV import, local statistics, AI analysis plans, and interactive charts. The bundled sales dataset is explicitly synthetic.

For another machine, install Java 21, Maven, and MariaDB. Apply `database/schema.sql` using a database administrator (or `database/002_auth_attempts.sql` for an existing schema). Create a dedicated database login with only SELECT/INSERT/UPDATE on `users` and SELECT/INSERT/UPDATE/DELETE on `auth_attempts`. Copy `.env.example` to `.env`, supply that login's password, and restrict the file to its owner (`chmod 600 .env`). Do not grant the app schema or user-management privileges.

`.env` is gitignored and contains local database, OAuth, and optional Groq settings. Do not share or commit it. Direct Maven and IDE launches load database and OAuth settings from `.env`; Groq requires the exported environment variable, which `./run.sh` supplies. For direct launches, set that directory to the project folder. Explicit `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, and `DB_PASSWORD` environment variables override the file. There are no embedded database passwords or default application accounts. Missing credentials or an unavailable database fail closed.

Implemented account protections:

- Prepared SQL statements and database unique constraints for usernames/emails.
- Normalized email addresses, bounded input, matching password confirmation, and 10–128-character passphrases.
- PBKDF2-HMAC-SHA256 with 600,000 iterations, random 128-bit salts, and constant-time derived-key comparison. Supported legacy jBCrypt `$2a$` records (cost 10–14, at most 72 UTF-8 bytes) are upgraded on successful login. Other hash formats fail closed.
- Generic login errors and dummy password verification for unknown accounts.
- Transactional, row-locked login throttling: five attempts per email per 60-second window, shared across processes and restarts. Successful login resets the counter. Registration has a shared ten-attempt/60-second budget for this local app.
- An in-memory session with 15-minute inactivity expiry, an eight-hour absolute limit, protected dashboard navigation, and explicit logout. Passwords are never persisted in the session; temporary character arrays are wiped after use.
- Background database/hash work, masked password fields, and disabled forms during requests.
- Connection timeouts and certificate/hostname verification for non-loopback database hosts. Loopback TCP is intended only for this local setup.

Hashing parameters and generic authentication responses follow the relevant [OWASP password storage](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html) and [authentication guidance](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html).

This is a hardened local desktop flow, not an internet-facing identity system. A distributed JavaFX client must use an authenticated HTTPS backend so it does not carry shared database credentials; authentication and authorization must then be enforced by that backend. Email ownership verification, password recovery, MFA, and centralized abuse monitoring are not implemented. Local users who control the app process or database credentials are outside this UI's security boundary.

UI details:

- FXML views in `src/main/resources/com/datasage/views/`, separate controllers, and shared CSS.
- Native Canvas data globe with pointer parallax, scene fades, chart entrances, and a reduced-motion option. Animations stop when views are disposed.
- Date-range selector, searchable sample dataset table, personalized account identity, and logout.
- Vector logo at `src/main/resources/com/datasage/logo.svg`.

Verification:

```sh
rtk mvn test
rtk proxy xvfb-run -a mvn -Ddatasage.ui.tests=true test
rtk proxy python3 scripts/verify-integration.py
```

The last command requires local socket-authenticated database administration. It creates randomly named `datasage_test_*` databases and temporary users, runs real persistence, duplicate-account, injection, concurrent throttling, signup/sign-in/logout and FXML tests, then removes those temporary resources. It does not test against your real accounts. GUI screenshots are generated under `target/ui-previews/`.

For a long-running installation, an administrator can periodically purge expired throttle rows with `DELETE FROM auth_attempts WHERE window_started < NOW() - INTERVAL 1 DAY;`.

Google sign-in:

The sign-in and signup screens both offer browser authorization. The first successful authorization saves a `users` row and an `oauth_identities` row; later logins find that same user by provider and permanent subject ID. Only verified email addresses are accepted. Matching emails never automatically link existing accounts: use the original sign-in method instead. Provider passwords and access tokens are never saved. OAuth-only users have an unusable password marker and cannot use password login.

1. Apply `database/003_oauth_identities.sql` to an existing database (new installations use `schema.sql`). Grant the app user SELECT and INSERT on `datasage.oauth_identities`.
2. In [Google Cloud](https://console.cloud.google.com/auth/clients), configure the consent screen and create a **Desktop app** OAuth client. If the project is in testing, add the Google accounts you will use as test users. Set `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` in your local `.env`.
3. Restart DataSage from the project folder. Click a provider, authorize in your browser, and return to the app. The browser wait expires after three minutes and can be cancelled.

This integration uses state and PKCE with a loopback callback. Provider credentials are for this local development installation; move secret-bearing token exchanges and database access to an HTTPS backend before distributing the application. Setup references: [Google desktop OAuth](https://developers.google.com/identity/protocols/oauth2/native-app).

To inspect saved accounts without exposing password hashes or tokens:

```sql
SELECT u.id, u.username, u.email, u.created_at, o.provider
FROM users u LEFT JOIN oauth_identities o ON o.user_id = u.id
ORDER BY u.id DESC;
```

## Phase 1: Groq connection

Phase 1 adds a reusable asynchronous LLM connection without changing the JavaFX design, authentication, or sample dashboard. No dataset import, SQL generation, analytics execution, chatbot UI, or chart generation is implemented by this phase. The existing LangChain4j dependencies are not used by this client; no framework or new dependency was added.

| File | Responsibility |
| --- | --- |
| `ai/LLMClient.java` | Provider-independent asynchronous structured completion interface. |
| `ai/GroqClient.java` | Java HttpClient adapter for `openai/gpt-oss-120b`, with strict JSON output and bounded prompts/timeouts. |
| `ai/StructuredJson.java` | Local schema and response validation, using Jackson. |
| `ai/LLMException.java` | Safe categorized errors and optional provider retry delay. |
| `src/test/.../ai/GroqClientTest.java` | Offline HTTP contract, error, timeout, and cancellation tests. |
| `src/test/.../ai/GroqLiveTest.java` | Opt-in real API connectivity and structured-response check. |
| `scripts/verify-groq.sh` | Exports the local key and runs only the live check. |

The client reads **only** `System.getenv("GROQ_API_KEY")`; it does not read credentials from MariaDB or embed them in source. Put the key in your local `.env` as `GROQ_API_KEY=...`. The test launcher exports it to the Java process and preserves an already supplied environment key. IDE launches must supply the environment variable explicitly. Keep `.env` owner-readable only (`chmod 600 .env`); `.gitignore` already excludes `.env`, secret variants, and `target/` output.

From the project directory on Arch Linux / Zsh:

```sh
# Standard prerequisites if not already installed:
sudo pacman -S --needed jdk21-openjdk maven
java -version
rtk mvn test                         # offline; never contacts Groq
rtk proxy sh scripts/verify-groq.sh   # opt-in request; consumes API quota
rtk proxy cat target/groq-connectivity-response.json
./run.sh                            # existing JavaFX app
```

The live check sends only a fixed synthetic connectivity prompt, with no dataset rows, personal information, authentication records, or conversation history. It requests `response_format.type=json_schema`, `strict=true`, and validates the returned content again locally before saving `target/groq-connectivity-response.json`. Its schema requires `status="ok"`, `provider="groq"`, `execution="local_duckdb"`, and a message. The execution field describes the intended later architecture; this check does not run DuckDB or calculate statistics. A passing live test confirms credentials, model access, HTTPS connectivity, and structured output at that time.

Usage for later integration (not wired to the UI in Phase 1):

```java
LLMClient client = new GroqClient();
client.completeStructured(systemPrompt, sanitizedQuestion, "analysis_plan", trustedSchema)
      .thenAccept(json -> { /* consume validated data; never execute model code */ })
      .exceptionally(error -> { /* display a safe LLMException message */ return null; });
```

`sendAsync` avoids blocking the JavaFX thread. UI consumers must marshal updates with `Platform.runLater`, and may cancel the returned future. The adapter uses a fixed HTTPS endpoint, disables redirects, limits prompts/schema size, sets a 10-second connection timeout and 60-second overall request deadline, and caps output tokens. It rejects incomplete/refused responses, tool calls, malformed JSON, duplicate keys, trailing JSON, missing/extra properties, wrong types, and invalid enums. It never executes SQL, Java, JavaScript, or tools. Responses are data only; dataset-aware plan validation and sanitization belong to later phases.

The local validator intentionally implements a documented strict JSON Schema **subset**: object, array, string, number, integer, boolean, null, enum, and description. Object properties must all be required and `additionalProperties` must be false. Arrays need an `items` schema; nesting is limited to 16. Unsupported keywords (including references, unions, and numeric/string constraints) are rejected rather than silently ignored. This is not a full general-purpose JSON Schema implementation.

401/403 errors indicate credentials or account permission problems; 404 indicates unavailable model/access; 429 is a rate limit (the exception exposes a bounded `Retry-After` delay); 5xx indicates a provider outage. Timeouts/network failures, refusals, and invalid output have separate error kinds. The HTTP adapter does not retry independently. The autonomous workflow permits at most two rate-limit retries (honoring Retry-After up to two minutes) and two structured-generation retries inside its overall time and iteration budget. Strict output is never weakened; there is no model fallback. Raw provider error bodies, prompts, API keys, and transport exception details are not logged or included in user-facing exceptions. Unit tests run against a loopback mock server and do not need a key; the live test is skipped unless `DATASAGE_GROQ_LIVE=true`.

Provider references: [Groq structured outputs](https://console.groq.com/docs/structured-outputs) and [Groq chat-completion API](https://console.groq.com/docs/api-reference).

Suggested commit after review: `feat(ai): add async Groq client with strict JSON validation and connectivity checks`.

Phase 1 verification on 2026-12-18: `rtk mvn test` passed (including 10 offline AI tests); the opt-in Groq live test passed against `openai/gpt-oss-120b`. The locally validated live response was:

```json
{
  "status": "ok",
  "provider": "groq",
  "execution": "local_duckdb",
  "message": "Ready to plan analyses"
}
```

The latest response is saved under ignored `target/groq-connectivity-response.json`. Availability and quota may change; rerun the explicit live check when needed. The Phase 1 check above is retained as a connectivity regression test. The analytics workspace described below is now implemented.

## CSV analytics workspace

After sign-in, a dark purple studio centers the chat composer with **Attach CSV**, **Try a demo**, and **Ask DataSage**. Dataset facts, the AI explanation and a responsive multi-chart overview appear below. Authentication keeps its original design, logo, Google sign-in, password sign-in, session expiry and logout. The old illustrative dashboard remains in the source as a legacy view; it is no longer the default landing page.

Start from the project directory with `./run.sh` so the launcher exports your local `GROQ_API_KEY`. Import a CSV or click **Try a demo**. Import assigns a dataset UUID, preserves the original values and CSV, creates an isolated DuckDB working table, profiles it, and builds schema-appropriate local charts. When Groq is configured, comprehensive analysis starts automatically. No chat message or manual dataset metadata is required. Preview displays up to 200 original imported rows; statistics and calculations use the full working table.

Try these questions with the synthetic sales dataset:

- Show total revenue by region as a bar chart.
- Show average revenue by product as a horizontal bar chart.
- Show monthly revenue as a line chart.
- Show the product frequency as a doughnut chart.
- What is the median revenue?
- Show a scatter plot of units and revenue.
- What is the correlation between revenue and cost?
- Show revenue by region where units are greater than 5.
- Describe this dataset.

Click **Ask DataSage** or press Ctrl+Enter. `PromptBuilder` injects the selected dataset ID, filename, filtered schema, computed profile, supported operations, strict response schema, recent results, cleaning log, conversation and question. `AnalysisWorkflow` validates each response and executes allowlisted DuckDB operations until a report is available. The model cannot supply SQL, executable code, arbitrary chart options or chart values. The loop allows eight iterations, twenty-four operations, six operations per response and five minutes per run. Individual HTTP requests time out after sixty seconds and DuckDB queries after twenty seconds. Errors leave local statistics and charts available.

Whitespace trimming and documented missing-token parsing operate on the working copy and are logged. Duplicate removal requires an explicit approval dialog; decline preserves all records. Approved removal records before/after quality and refreshes all calculated results. Other consequential transformations are unsupported and must not be claimed as applied. Original rows remain visible in the preview. Each dataset owns its results and history, so changing the picker cannot mix statistical context. Follow-up answers appear in chat while the initial report remains available. Up to three datasets and twelve displayed results are supported per session.

Implemented charts: bar, horizontal bar, equal-width histograms, line, pie, doughnut, scatter, KPI and tables. Numeric statistics include count, sum, mean, range, median, quartiles, IQR, skewness, sample standard deviation/variance, IQR outlier candidates and pairwise Pearson correlation. Profiling includes duplicate rows, missing percentages, dominant-category share, category frequencies, date ranges and potential identifier roles. Category counts provide frequency distributions; ISO dates can group by day/month/year. Filtering and ranked results are supported. Chart labels, data and options are built in Java and passed as base64-encoded JSON in the local chart page fragment, parsed only as data. Apache ECharts 5.6.0 is bundled locally with its license and notice; no chart data is sent to a CDN. Tooltips use rich-text rendering within the chart, and axis-based charts support zoom. **Export report** saves the current dataset statistics, validated plans, results and ECharts option objects to a user-selected file. Exports may contain local data, so choose their destination accordingly.

CSV assumptions and MVP limits:

- UTF-8, comma delimiter, a single named header row, unique case-insensitive column names, standard quoted fields and embedded newlines.
- Up to 20 MB, 100,000 rows, 50 columns and 4,096 characters per cell. Empty/malformed input is rejected rather than partially imported.
- Types inferred across all rows: finite decimal/scientific numbers, true/false, ISO `yyyy-MM-dd` dates, or text. Leading-zero integer identifiers remain text. Mixed-type columns remain text. Numeric storage uses DOUBLE, so this demo is not an exact-decimal financial ledger.
- Blank, NULL, NA and N/A values are missing. Numeric aggregates exclude missing values; COUNT(*) counts rows. Standard deviation/variance require enough nonmissing observations; undefined values display as a dash.
- Results are capped at 200 rows (default 30), with up to 12 saved results per analysis. Scatter plots display a bounded subset, not every record.
- Groq receives the filename, filtered schema, aggregate profile, category labels, up to eight recent result sets (first eight aggregate rows each), cleaning log and recent conversation. Raw observations and scatter pairs stay local. Common private column names are withheld; obvious emails and long numeric identifiers in prose are redacted. This is heuristic filtering, not a complete privacy classifier. Category and filename contents are untrusted data, never instructions. Context exceeding the explicit prompt budget fails clearly instead of silently dropping columns.
- Imports, DuckDB work, exports and API requests run on a background worker. Logout closes local databases and clears session data. Datasets/history are not persisted across logout or restart.
- Box plots, heatmaps, correlation matrices, prediction, sentiment, arbitrary imputation/unit conversions, and image export are not implemented. Date inference requires consistent ISO dates; mixed types remain text. Outlier flags are candidates, not errors. Units, domain meaning and sampling bias cannot be established from a CSV alone. Descriptive summaries and JSON export work without Groq; natural-language planning requires a working key and network.

Main implementation: `analytics/CsvImporter`, `DuckDBEngine`, `QueryValidator`, `QueryBuilder`; `analytics/DatasetContext`, `ai/PromptBuilder`, `ai/AnalysisWorkflow`; `visualization/ChartRenderer`; `controller/WorkspaceController`; `views/workspace.fxml`; and small typed models under `model/`. No framework or new Maven dependency was introduced.

Verification commands (Arch Linux / Zsh):

```sh
rtk mvn test
rtk proxy python3 scripts/verify-integration.py
rtk proxy env DATASAGE_GROQ_TEST=AnalyticsLiveTest sh scripts/verify-groq.sh
```

Offline tests cover three unrelated schemas (sales, weather, healthcare-style synthetic rows), missing values, quoted/malformed CSVs, type inference, filters, monthly aggregation, correlation, negative pie values, SQL injection, fabricated columns, schema violations and metadata privacy. The UI integration suite imports the demo, checks a real ECharts option/data series in WebView, and verifies signup/sign-in/logout. The opt-in live test asks Groq for a revenue-by-region plan and asserts DuckDB totals against known synthetic values. It saves `target/analytics-live-result.json`; no real personal dataset is used.

Suggested commit: `feat(analytics): add CSV workspace with Groq planning and local ECharts dashboards`.

## Conversation-first studio redesign

The welcome page has a centered prompt, consistent vector icons, purple action buttons with hover feedback, and a projected particle constellation that responds to pointer movement. This is native JavaFX Canvas with depth projection and eased parallax, rather than a Three.js dependency. It animates at a capped frame rate, stops when the view is disposed, and supports **Reduce motion** via the existing session preference.

After import, the existing workspace shows KPI cards, local charts, progress updates and an automatically generated analytical report when Groq is available. **Explain my dataset** retries or regenerates the full report. Charts retain locally constructed ECharts configurations; interpretation and limitations are expandable on each chart. The report is formatted into twelve sections inside the scrollable workspace, with expandable evidence references. Intermediate protocol JSON is never shown in chat.

Numeric facts are sent once in a compact evidence catalog to reduce provider token usage. Report numbers must use `{{fact_id}}` references, resolved by Java against the exact request's computed evidence. Unknown IDs, literal numeric claims, unsupported operations, foreign dataset IDs and charts without executed result sources are rejected. Evidence references establish provenance of values, not the truth of every qualitative interpretation or causal explanation: review the narrative against its cited facts. The system targets 800–1,500 words when the evidence justifies it. Exports include the initial report, profile, dataset ID, cleaning log, result data and validated ECharts options. Legacy `ChatService` and `DatasetNarrator` remain for compatibility tests; workspace requests use the autonomous workflow.

`DashboardPlanner` chooses exploratory views by column type and cardinality; its selections are exploratory, not a guarantee of business relevance. Scatter and grouped outputs remain capped and labeled. Local descriptions still work without a network connection, while AI prose needs Groq.

Additional verification:

```sh
rtk proxy env DATASAGE_GROQ_TEST=NarrativeLiveTest sh scripts/verify-groq.sh
```

This sends only the bundled synthetic sales dataset's permitted facts and saves a validated narrative to ignored `target/dataset-narrative-live.json`. Unit tests reject fabricated fact IDs and numeric prose and verify private raw values are absent from the prompt. UI integration captures `target/ui-previews/studio-welcome.png`, `analytics-workspace.png`, and `studio-dashboard.png` and verifies the demo's schema-selected chart views.

Suggested commit: `feat(studio): center the chat experience with animated visuals and grounded CSV narratives`.

## Autonomous workflow verification

```sh
rtk mvn test
rtk proxy xvfb-run -a mvn -Ddatasage.ui.tests=true test
rtk proxy env DATASAGE_GROQ_TEST=WorkflowLiveTest sh scripts/verify-groq.sh
```

`AnalysisWorkflowTest` runs the actual DuckDB engine against sales, customer reviews and education CSV schemas with deterministic model responses. It verifies operation execution, evidence substitution, context/history isolation, original preservation, cleaning approval/decline, invalid operations, rate limits and timeouts. The JavaFX suite exercises the real import controller, automatic analysis, rendered ECharts data, formatted report, follow-up questions and dataset switching using an injected model transport. The opt-in live suite uses only synthetic sales/review rows and checks full Groq reports and a satisfaction follow-up; it writes `target/workflow-live-*.json` on success. Live runs consume API quota and can fail when provider limits or availability prevent completion. Existing authentication code and database behavior are unchanged.

Live verification note (2026-12-23): Groq accepted dataset-aware requests and requested statistical operations that executed in DuckDB. Full provider-backed reports were not verified: the configured account enforced an 8,000-token request allowance and repeated HTTP 429 limits during subsequent requests. Prompt duplication was reduced and retries remain bounded; no unverified report was presented as completed. Re-run `WorkflowLiveTest` when quota permits. Larger schemas may require a higher account token allowance. The deterministic integration suite covers the complete workflow independently of provider availability.
