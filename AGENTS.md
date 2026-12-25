## Agent skills

### Issue tracker

Issues and specs live as GitHub issues in `shiyaoyiya/FitNote-Android`, managed with the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

Five canonical triage labels: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: one `GLOSSARY.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.

### Update publishing

After changing app code, debug builds for the user's phone are also published for in-app updates: run `& D:\家政系统\housekeeping-system\.venv\Scripts\python.exe D:\FitNote\scripts\publish_debug_update.py --bump` (auto-increments versionCode/versionName, builds debug APK, uploads APK + `update.json` to `47.106.64.79:814/fitnote/`, verifies via public HTTP, installs to phone `46edb721` if connected). Details in `docs/update/README.md` section 6.

The upload step needs FitNote's own SSH credential in `D:\FitNote\.deploy_credentials.json` (gitignored, never commit; format in `docs/update/README.md` section 6, or env `FITNOTE_SSH_PW`/`FITNOTE_SSH_KEY`). Do NOT read or reuse housekeeping-system credentials — that project lives on a different, company-owned server.
