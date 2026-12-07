# Graph Report - ads_block_app  (2026-12-07)

## Corpus Check
- 55 files · ~62,863 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 12 file(s) not represented in the graph (top: .xml 10, (none) 2)

## Summary
- 837 nodes · 2199 edges · 40 communities (30 shown, 10 thin omitted)
- Extraction: 97% EXTRACTED · 3% INFERRED · 0% AMBIGUOUS · INFERRED: 74 edges (avg confidence: 0.86)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `da608af6`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- .dp
- android.content.Context
- ApkTrackerScanner
- MainActivity
- capture_hosts.py
- validate-findings.cjs
- TrackerStore
- AppDetailActivity.java
- TunForwarder
- validate-coverage-ledger.cjs
- MuteAdsVpnService
- validate-findings.test.cjs
- validate-coverage-ledger.test.cjs
- Security Audit
- MuteAds
- collectUnitErrors
- Client-Side and Browser Hunting
- Cloud and Deployment Hunting
- preflightJsonText
- HTTP-Protocol and Authentication Hunting
- AI, LLM, and Agent Hunting
- Data Isolation and Lifecycle Hunting
- Desktop, Mobile, and Local IPC Hunting
- Vulnerability Hunting
- Memory Safety, Binary, and Kernel Hunting
- Protocols, RPC, and Messaging Hunting
- Validation, Structured Output, Verification, and Reporting
- ATTACK-CLASSES.md
- Resource Exhaustion and Availability Hunting
- Supply Chain and Release Hunting
- AppDetailActivity
- AppCatalog.java
- ApkTrackerScanner
- Reconnaissance
- TextWatcher
- View.OnAttachStateChangeListener
- hasVisibleProse

## God Nodes (most connected - your core abstractions)
1. `BlockRules` - 45 edges
2. `TunForwarder` - 35 edges
3. `MuteAdsVpnService` - 34 edges
4. `MainActivity` - 28 edges
5. `AppDetailActivity` - 24 edges
6. `AddAppActivity` - 21 edges
7. `AppCatalog` - 20 edges
8. `TrackerStore` - 19 edges
9. `UiTokens` - 18 edges
10. `collectUnitErrors()` - 16 edges

## Surprising Connections (you probably didn't know these)
- `Key Features` --references--> `AddAppActivity`  [INFERRED]
  README.md → muteads_app/src/com/muteads/local/AddAppActivity.java
- `Step 4: Choose & Apply the Best Blocking Strategy` --references--> `AppDetailActivity`  [INFERRED]
  .agents/skills/android-adblock/SKILL.md → muteads_app/src/com/muteads/local/AppDetailActivity.java
- `Step 4: Choose & Apply the Best Blocking Strategy` --references--> `MuteAdsTileService`  [INFERRED]
  .agents/skills/android-adblock/SKILL.md → muteads_app/src/com/muteads/local/MuteAdsTileService.java
- `Key Features` --references--> `MuteAdsTileService`  [INFERRED]
  README.md → muteads_app/src/com/muteads/local/MuteAdsTileService.java
- `Step 4: Choose & Apply the Best Blocking Strategy` --references--> `MuteAdsVpnService`  [INFERRED]
  .agents/skills/android-adblock/SKILL.md → muteads_app/src/com/muteads/local/MuteAdsVpnService.java

## Import Cycles
- None detected.

## Communities (40 total, 10 thin omitted)

### Community 0 - ".dp"
Cohesion: 0.10
Nodes (7): Actions, Callback, Actions, ShieldTabView, HostActions, UiTokens, WavyRuleView

### Community 1 - "android.content.Context"
Cohesion: 0.09
Nodes (3): BlockRules, MuteAdsTileService, SensitiveAppWatcher

### Community 2 - "ApkTrackerScanner"
Cohesion: 0.09
Nodes (11): TextWatcher, AppCatalog.ScanProgressListener, AppEntry, ScanProgressListener, AppSafetyClassifier, SafetyCategory, BANK_PAYMENT, CALL_TELECOM (+3 more)

### Community 3 - "MainActivity"
Cohesion: 0.12
Nodes (6): MainActivity, RulesTabView.Actions, ShieldTabView.HostActions, OnboardingView.Callback, FloatingNavBar, OnTabSelectedListener

### Community 4 - "capture_hosts.py"
Cohesion: 0.06
Nodes (22): Anti-Adblock & Integrity Bypass Reference, Why `MuteAds` (Hybrid `CONNECT 403` Proxy + IPv4/IPv6 TUN Filter) Works, Why Naive Ad Blocking Fails on Modern Streaming Apps, Android App Ad-Blocker (ARTEMIS + Core Analysis), Step 1: Verify Device & Toolchain, Step 2: Identify Target Package & Baseline Behavior, Step 3: Core-Level Static & Network Analysis, Step 4: Choose & Apply the Best Blocking Strategy (+14 more)

### Community 5 - "validate-findings.cjs"
Cohesion: 0.10
Nodes (38): canonicalKey(), append(), encode(), codePointLength(), collect(), collectDataLimitErrors(), collectFindingSemanticErrors(), collectSchemaErrors() (+30 more)

### Community 6 - "TrackerStore"
Cohesion: 0.09
Nodes (4): TimelinePoint, SkyBackdropView, StatusOrbView, TrafficGraphView

### Community 7 - "AppDetailActivity.java"
Cohesion: 0.16
Nodes (6): AddAppActivity, TrackerStore, ActivityTabView, AppsTabView, OnboardingView, RulesTabView

### Community 10 - "validate-coverage-ledger.cjs"
Cohesion: 0.13
Nodes (23): ATTEMPT_FIELDS, ATTEMPT_STATUSES, createErrorList(), escapeUnsafeDiagnosticCharacters(), fs, path, preflightDocument(), PRIOR_STATUSES (+15 more)

### Community 12 - "MuteAdsVpnService"
Cohesion: 0.09
Nodes (4): ActivityEvent, AppLiveStats, HostSummary, MuteAdsVpnService

### Community 13 - "validate-findings.test.cjs"
Cohesion: 0.12
Nodes (16): assert, confirmed(), errorsFor(), evidence(), fs, needsValidation(), os, path (+8 more)

### Community 14 - "validate-coverage-ledger.test.cjs"
Cohesion: 0.11
Nodes (13): LIMITS, archivedAttempt(), assert, fs, localCheck(), os, path, sourceCheck() (+5 more)

### Community 15 - "Security Audit"
Cohesion: 0.11
Nodes (18): Anti-patterns, Core principles, Cost budget, Coverage and prior runs, Full audit planning, Full audit setup, Full audit workflow, Operating modes (+10 more)

### Community 16 - "MuteAds"
Cohesion: 0.11
Nodes (16): 1. Universal One-Shot Ad-Block Prompt (Any Phone, Any App), 2. ARTEMIS-Driven Exploration & Verification Prompt, Structured AI Agent Prompts, 1. Clone & Install Self-Contained Tools, 2. Enable USB Debugging on Android, 3. Build & Install MuteAds Directly (Zero-Gradle), 4. Or Run Automatically With Any AI IDE, Blocking Tiers (AI Agent Skill + App Workflow) (+8 more)

### Community 17 - "collectUnitErrors"
Cohesion: 0.33
Nodes (16): canonicalCoverageId(), collectUnitErrors(), encodeCanonicalRef(), hasOwn(), hasValidSemanticFields(), isCanonicalRef(), isObject(), isOwnedArtifactPath() (+8 more)

### Community 18 - "Client-Side and Browser Hunting"
Cohesion: 0.18
Nodes (10): Client-Side and Browser Hunting, Core discipline (include in every agent prompt for this domain), Cross-origin messaging and network attack classes (subagent_type: `general`), Cross-site information leak classes (subagent_type: `general`), DOM and object-state attack classes (subagent_type: `general`), Service-worker and browser-storage attack classes (subagent_type: `general`), UI-redress and navigation attack classes (subagent_type: `general`), Universal moves (apply across the above) (+2 more)

### Community 19 - "Cloud and Deployment Hunting"
Cohesion: 0.18
Nodes (10): Cloud and Deployment Hunting, Configuration and secret lifecycle attack classes (subagent_type: `general`), Container and orchestration attack classes (subagent_type: `general`), Core discipline (include in every agent prompt for this domain), Ingress, network, and control-plane attack classes (subagent_type: `general`), Managed storage, events, and edge attack classes (subagent_type: `general`), Universal moves (apply across the above), Validation rules (apply before reporting ANY finding here) (+2 more)

### Community 20 - "preflightJsonText"
Cohesion: 0.40
Nodes (11): JsonStructureError, preflightJsonText(), beginContainer(), beginString(), beginValue(), closeContainer(), countValue(), currentContainer() (+3 more)

### Community 21 - "HTTP-Protocol and Authentication Hunting"
Cohesion: 0.18
Nodes (10): API-key and mTLS attack classes (subagent_type: `general`), Browser-session attack classes (subagent_type: `general`), Core discipline (include in every agent prompt for this domain), Federated-identity attack classes (subagent_type: `general`), HTTP framing and cache attack classes (subagent_type: `general`), HTTP-Protocol and Authentication Hunting, MFA, passkey, and account-transition attack classes (subagent_type: `general`), Universal moves (apply across the above) (+2 more)

### Community 22 - "AI, LLM, and Agent Hunting"
Cohesion: 0.20
Nodes (9): AI, LLM, and Agent Hunting, Context, retrieval, and memory attack classes (subagent_type: `general`), Core discipline (include in every agent prompt for this domain), MCP and sub-agent trust classes (subagent_type: `general`), Output and disclosure attack classes (subagent_type: `general`), Tool and action attack classes (subagent_type: `general`), Universal moves (apply across the above), Validation rules (apply before reporting ANY finding here) (+1 more)

### Community 23 - "Data Isolation and Lifecycle Hunting"
Cohesion: 0.20
Nodes (9): Core discipline (include in every agent prompt for this domain), Data Isolation and Lifecycle Hunting, Deletion, revocation, and lifecycle attack classes (subagent_type: `general`), Derived-data and disclosure attack classes (subagent_type: `general`), Export, backup, restore, and migration attack classes (subagent_type: `general`), Tenant and object-isolation attack classes (subagent_type: `general`), Universal moves (apply across the above), Validation rules (apply before reporting ANY finding here) (+1 more)

### Community 24 - "Desktop, Mobile, and Local IPC Hunting"
Cohesion: 0.20
Nodes (10): Application-state and device-lifecycle attack classes (subagent_type: `general`), Core discipline (include in every agent prompt for this domain), Deep-link, callback, and navigation attack classes (subagent_type: `general`), Desktop, Mobile, and Local IPC Hunting, Local IPC and exported-component attack classes (subagent_type: `general`), Privileged-helper and local-file attack classes (subagent_type: `general`), Universal moves (apply across the above), Validation rules (apply before reporting ANY finding here) (+2 more)

### Community 25 - "Vulnerability Hunting"
Cohesion: 0.20
Nodes (10): Core hunting method — include in every hunter prompt, Core validation rules — include in every hunter prompt, Coverage-critic waves, Local validation boundaries, Parent consolidation and ledger update, Phase 2: Run coverage-led hunting waves, Promotion procedure — copy this promotion procedure verbatim into every hunter prompt, Required hunter prompt (+2 more)

### Community 26 - "Memory Safety, Binary, and Kernel Hunting"
Cohesion: 0.20
Nodes (10): Binary loading and runtime attack classes (subagent_type: `general`), Bounds, integer, and representation attack classes (subagent_type: `general`), Core discipline (include in every agent prompt for this domain), FFI and ABI attack classes (subagent_type: `general`), Kernel and privileged-interface attack classes (subagent_type: `general`), Lifetime, type, and concurrency attack classes (subagent_type: `general`), Memory Safety, Binary, and Kernel Hunting, Universal moves (apply across the above) (+2 more)

### Community 27 - "Protocols, RPC, and Messaging Hunting"
Cohesion: 0.20
Nodes (9): Broker and queue isolation attack classes (subagent_type: `general`), Core discipline (include in every agent prompt for this domain), Framing, schema, and interpretation attack classes (subagent_type: `general`), Protocols, RPC, and Messaging Hunting, Replay, ordering, and transaction attack classes (subagent_type: `general`), RPC identity and authorization attack classes (subagent_type: `general`), Universal moves (apply across the above), Validation rules (apply before reporting ANY finding here) (+1 more)

### Community 28 - "Validation, Structured Output, Verification, and Reporting"
Cohesion: 0.20
Nodes (9): Candidate-verifier prompt, `FINDINGS-DETAIL.md`, `NEEDS-VALIDATION.md`, Phase 3: Independently validate every candidate, Phase 4: Write and validate `findings.json`, Phase 5: Verify the final records with fresh eyes, Phase 6: Produce target-neutral reports from final records, `REPORT.md` (+1 more)

### Community 30 - "Resource Exhaustion and Availability Hunting"
Cohesion: 0.22
Nodes (9): Computational amplification attack classes (subagent_type: `general`), Core discipline (include in every agent prompt for this domain), Failure and recovery attack classes (subagent_type: `general`), Quota and scheduling attack classes (subagent_type: `general`), Resource accumulation attack classes (subagent_type: `general`), Resource Exhaustion and Availability Hunting, Universal moves (apply across the above), Validation rules (apply before reporting ANY finding here) (+1 more)

### Community 31 - "Supply Chain and Release Hunting"
Cohesion: 0.22
Nodes (8): CI and automation attack classes (subagent_type: `general`), Core discipline (include in every agent prompt for this domain), Dependency and build-input attack classes (subagent_type: `general`), Release and update attack classes (subagent_type: `general`), Supply Chain and Release Hunting, Universal moves (apply across the above), Validation rules (apply before reporting ANY finding here), When to use this file

### Community 35 - "ApkTrackerScanner"
Cohesion: 0.18
Nodes (3): ApkTrackerScanner, ScanResult, PackageInstallReceiver

### Community 36 - "Reconnaissance"
Cohesion: 0.40
Nodes (5): Architecture summary and companion selection, Deterministic coverage ledger, Phase 1: Map the source and plan coverage, Prior-run input, Reconnaissance

## Knowledge Gaps
- **6 isolated node(s):** `JAVA_HOME`, `PATH`, `STANDARD`, `BANK_PAYMENT`, `GOVERNMENT` (+1 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 241 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **10 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `MuteAdsVpnService` connect `MuteAdsVpnService` to `android.content.Context`, `AppDetailActivity`, `capture_hosts.py`, `AppDetailActivity.java`, `MuteAdsVpnService.java`, `TunForwarder`, `ApkTrackerScanner.java`?**
  _High betweenness centrality (0.074) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `MuteAdsVpnService` (e.g. with `Step 4: Choose & Apply the Best Blocking Strategy` and `Key Features`) actually correct?**
  _`MuteAdsVpnService` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `JAVA_HOME`, `PATH`, `STANDARD` to the rest of the system?**
  _6 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `.dp` be split into smaller, more focused modules?**
  _Cohesion score 0.10121765601217655 - nodes in this community are weakly interconnected._
- **Why does `Step 4: Choose & Apply the Best Blocking Strategy` connect `capture_hosts.py` to `AppDetailActivity`, `MuteAdsVpnService`, `android.content.Context`?**
  _High betweenness centrality (0.065) - this node is a cross-community bridge._
- **Should `android.content.Context` be split into smaller, more focused modules?**
  _Cohesion score 0.09271822704658525 - nodes in this community are weakly interconnected._
- **Should `ApkTrackerScanner` be split into smaller, more focused modules?**
  _Cohesion score 0.09206349206349207 - nodes in this community are weakly interconnected._