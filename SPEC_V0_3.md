# NBot Language System v0.3 — Complete Unified Specification

**Author & Copyright Holder:** Tamal Mitra (`@math-logic-test`)  
**License:** GNU GPL v3.0  
**Status:** Active Implementation Target (v0.2.0 Android Engine + v0.3 Spec)

---

## 1. Core Identity & Honest Positioning

- **What It Is:** A lightweight (~640K parameters, ~1.3 MB working memory), CPU-deployable, self-organizing, fully interpretable language processing engine for **structured text tasks** (Ingestion/Learning, Classification, Structured Extraction, Constrained Generation, and Live Inspection).
- **What It Is NOT:** A general-purpose chatbot, GPT replacement, or open-ended creative essay generator. It does NOT replace transformer attention at arbitrary sequence length; it trades general conversational breadth for **CPU speed, O(1) context tracks + K=64 sparse recall, continuous online learning, and 100% traceable bot-level auditability**.
- **Two Bot Paradigms Under One Spec:**
  1. Differentiable pattern bots (Linear, Polynomial, Fourier, RBF with linguistic centers).
  2. Non-differentiable / symbolic bots (rule-match, keyword/format constraints, deterministic skill replay).

---

## 2. Architecture Layers & All 7 v0.3 Fixes

### Layer 0 — Embedding Engine
- **0a. TokenizerBot:** Subword/BPE-style tokenization (target vocab V ≤ 8,192). Minimal preprocessing (optional lowercase, no stemming/lemmatization/POS preprocessing—those are bot jobs).
- **0b. EmbeddingBot:** Token ID → `e ∈ ℝ⁶⁴` via lookup table `E ∈ ℝ^(V × 64)`, initialized via co-occurrence / SVD or incremental local refinement.
- **0c. PositionalEncoder:** Exact Vaswani sinusoidal Fourier basis over position (`sin(pos / 10000^(2i/64))` even, `cos(...)` odd). Zero learned params.
- **0d. Input Assembly:** `x₀ = e + p ∈ ℝ⁶⁴`.
- **0e. FreqBot:** 4-class frequency bucketing (`HIGH` → Linear, `MID` → Poly, `LOW` → Fourier, `RARE` → RBF; retrieved items also route to RBF).

### Layer 1 — Multi-Aspect Context & Sparse Memory
- **1a. Four Parallel EMA Tracks (`ℝ³²` each = `ℝ¹²⁸` total, L2-normalized to prevent saturation):**
  - `SYNTACTIC` (`α = 0.80`) — phrase structure
  - `SEMANTIC` (`α = 0.90`) — meaning content
  - `ENTITY` (`α = 0.95`) — entities / who & what
  - `STYLE` (`α = 0.98`) — formality, tone, domain
- **1b. Sparse Retrieval Store (`K = 64` entries):**
  - Entry: `(key ∈ ℝ³², value ∈ ℝ⁶⁴, age, retrieval_count, creation_score, token_label)`.
  - `NoveltyBot`: stores when `1 - max_similarity(x₀, keys) > 0.70`, or on notable entities / unusual activation patterns.
  - Retrieval: top-3 dot-product matches concatenated (`ℝ¹⁹²`).
  - **[FIX 1 — Importance-Weighted Eviction instead of LRU]:**
    `importance = w₁ * (1 / (1 + age)) + w₂ * ln(1 + retrieval_count) + w₃ * creation_score` (default `w₁=0.4, w₂=0.4, w₃=0.2`, tunable per domain). Evict lowest importance.
- **1c. Context Compression:** Every `N = 50` tokens, run lightweight compression/orthogonalization pass across the 4 EMA tracks to prevent long-sequence noise accumulation.
- **1d. Context Assembly:** `context_full ∈ ℝ³²⁰` (`128` EMA + `192` sparse retrieval).

### Layer 2 — Competitive Activation, Pattern Graph & Linguistic RBF
- **2a. Competitive Gating:** `gate_i(x₀, aspect_i) = sigmoid(w_i · [x₀; aspect_i] + b_i)`. Top-K (`K ≤ 5`) active bots with `gate > 0.5` execute per token (saving ~85–90% compute). Monitor `gate_entropy` to prevent gate collapse.
- **2b. Pattern Graph & [FIX 2 — Co-Activation Gating Cost Fix]:**
  - Directed edges `A → B` with learned weights `W(A→B)`.
  - Only update edges when `A` and `B` actually co-activate (`C(A,B) > threshold`), incrementally using co-activation events with momentum `β = 0.9` (~0.4% overhead instead of 43× naive `N²`).
  - **DAG Enforcement:** Topological sort / cycle guard on edge creation so residual signals never loop infinitely.
  - **Lifecycle Graph Handlers [Self-Audit Fix]:** Transfer edges on merge, prune orphaned edges on bot deletion, initialize edges on spawn.
- **2c. Fixed Aspect Routing:** Syntax bots read `syntactic + retrieved[:64]`, Semantic read `semantic + retrieved[64:128]`, Entity read `entity + retrieved[128:192]`, Style read `style`.
- **2d. Residual Connections:** Active predecessors inject `output_A` directly into downstream `x_B`.
- **2e. Linguistic RBF Centers:** RBF centers initialized from frequent n-gram centroids, entity clusters, and domain exemplars (honestly categorized as RBF with informed centers, not a separate math type).

### Layer 3 — Semantic Integration & Ambiguity
- **3a. IntegrationBot [FIX 5 — Fixed-Dimension Zero-Padding]:**
  - Every bot projects its output to a fixed signature `ℝ³²`.
  - IntegrationBot ALWAYS receives `5 × 32 = ℝ¹⁶⁰` (missing active slots zero-padded) → outputs unified `ℝ¹²⁸` semantic vector. Prevents variable-dimension runtime crashes.
- **3b. AmbiguityBot:** Monitors IntegrationBot output variance; when high variance occurs, queries `retrieved_sparse` for disambiguating historical evidence.

### Layer 4 — Constrained Generation Engine
- **4a. Hierarchical Vocab Projection:** Two-stage coarse (`ℝ²⁵⁶`) → fine (`ℝ³²`) projection.
- **4b. Constrained Decoding + [FIX 4 — Constraint Strength Dial]:**
  - `constraint_strength ∈ [0.0, 1.0]` (0.0 unconstrained creative, 0.3 light, 0.6 prose, 1.0 strict code/logs/forms).
  - `final_logits = raw_logits + (constraint_strength * 5.0) * constraint_mask`.
  - StyleBot suggests default strength; user can override via slider/API.
- **4c. Beam Search (`beam_width = 3`):** Scores candidates via `log_prob + 0.3 * cohesion_score`.
- **4d. Self-Correction Loop [FIX 6 — Lightweight IntegrationBot Check]:**
  - Runs IntegrationBot-only consistency check every 10–20 generated tokens (~15% overhead instead of 63% full-pipeline re-run).

### Layer 5 — Bot Lifecycle Manager & Meta-Bot
- **5a. Similarity Tracking & Merging:** Every `1,000` tokens, compute pairwise output Pearson correlation; if `corr > 0.95` and merged loss `≤ loss_A + loss_B`, merge into one bot and remap graph edges.
- **5b. Dormancy Pruning (with Loss Guard):** Bots active `< 0.1%` over rolling window become dormant; prune if removing does not increase recent loss.
- **5c. Recursive Specialization:** Split high-error-variance bots into 2 child specialists under a router parent (max depth `3`).
- **5d. Meta-Bot & Instrumentation [FIX 7 — Day-1 Failure Mode Telemetry]:**
  - Tracks 20 rolling diagnostics including: `embed_mean_cosine`, `gate_entropy`, `retrieval_hit_rate`, `track_inter_cosine`, `active_bot_count`, `graph_edge_count`, `is_dag`.
  - Explicitly detects 6 documented failure modes: Embedding Collapse, Gate Collapse, Context Saturation, Graph Empty/Cycle, Bot Count Explosion, and Generation Incoherence.

---

## 3. Declarative Bot Spec & Replay-and-Repair Swarm Roadmap

- **Declarative Bot Spec (`BotLang`):**
  ```text
  bot <id>
    in     tok: embed[64], ctx: track.<aspect>[32]
    expand <linear|poly(deg)|fourier(k)|rbf(centers)>
    out    h: vec[32]
    learn  adam(lr=0.01) loss=cross_entropy
    gate   top_k=5
    edges  <- <predecessors>
    meta   parent=<id> op=<spawn|merge|split>
  ```
- **API Surface (6 Endpoints):** `POST /ingest`, `POST /classify`, `POST /extract`, `POST /generate`, `GET /inspect`, `POST /process`, plus `POST /mode` (`learning | inference | inspection`).
- **Quantitative Evaluation Gates [FIX 3]:**
  - Week 1 Embeddings: `cosine(cat, dog) > 0.6`, `cosine(cat, table) < 0.3`, `cosine(bank_river, shore) > 0.5`, `cosine(bank_river, savings) < 0.2`.
  - Week 2 Context: `cosine(semantic_river, semantic_savings) < 0.5`.
  - Week 3 Retrieval: probe hit rate `> 60%`.
  - Week 4 Gating: mean active bots `2..6`, `gate_entropy > 1.0`.
  - Week 5 Graph: `> 5` edges with weight `> 0.05`, strict DAG.
  - Week 6 Constrained Decoding: grammar error rate `< 20%` ON vs `> 40%` OFF.
  - Week 7 Lifecycle: bot count stabilizes within `5..15` on 10K-token stream.
- **Future Swarm Extension:** Skill-library Replay-and-Repair loop (`Recorder → Verifier → Parameterized Skill Spec → Repair Tiers → Escalation Packet`) + optional `AML` (`unilib.py`) symbolic/autodiff backend.
