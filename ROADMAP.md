# Botlang / NBot Language System Roadmap

## v0.1.0 — Foundation, Branding, CI/CD & Memory Ledger (Completed)
- Android Material 3 shell, custom adaptive/raster launcher icons, bundled typography
- GNU GPL v3.0 + `NOTICE` + `COPYRIGHT.md` crediting Tamal Mitra
- GitHub Actions CI & Release workflows for Debug and persistent-key Release APKs

## v0.2.0 — Core NBot Engine, Debug Dashboard & Evaluation Harness (Current)
- Full 6-layer NBot Language System v0.3 engine in pure Kotlin (`com.example.nbot`)
- Console for Ingest, Classify, Extract, Constrained Generate + 3 Deployment Modes
- Live Debug Dashboard (System Vitals charts, Bot Registry, Pattern Graph DAG, Retrieval Store)
- Declarative `BotLang` spec exporter + live quantitative evaluation benchmark runner
- Local persistence in app private storage (`nbot_state.json`)

## v0.3.0 — Advanced BPE Trainer, Custom Domain Packs & Replay-and-Repair Swarm (Planned)
- Full corpus BPE vocabulary builder + streaming SVD co-occurrence pre-trainer
- Importable domain corpora packs & declarative `BotLang` spec editor
- Skill-library Replay-and-Repair engine (`Recorder → Verifier → Parameterized Skill Spec → Escalation`)
