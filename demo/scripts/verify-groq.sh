#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
# Credentials stay out of command arguments and source control.
# Preserve an explicitly supplied environment key over the local development file.
if [ -z "${GROQ_API_KEY:-}" ] && [ -f .env ]; then
    set -a
    . ./.env
    set +a
fi
if [ -z "${GROQ_API_KEY:-}" ]; then
    echo 'Set GROQ_API_KEY in your environment or local .env before running this check.' >&2
    exit 1
fi
export GROQ_API_KEY
export DATASAGE_GROQ_LIVE=true
exec rtk mvn "-Dtest=${DATASAGE_GROQ_TEST:-GroqLiveTest}" test
