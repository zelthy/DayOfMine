#!/bin/sh
set -eu
BASE_URL="${APP_BASE_URL:-http://localhost}"
curl -fsS "$BASE_URL/healthz"
curl -fsS "$BASE_URL/api/v1/health"
curl -fsS "$BASE_URL/actuator/health"

