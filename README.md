# PrimeWorldBlockLog

Paper 1.16.5 plugin for recording player block placement and breaking history.

## Commands
- `/blocklog` — inspect the block you are looking at (default distance: 6 blocks).

## Permissions
- `primeworldblocklog.inspect` — default: op.

## Storage
History is stored in `plugins/PrimeWorldBlockLog/block-history.db` (SQLite) and persists across restarts.

## Build
GitHub Actions builds the shaded JAR automatically on pushes to `main`.
