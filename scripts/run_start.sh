#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT_DIR"

source ~/.sdkman/bin/sdkman-init.sh
sdk use java 21.0.9-amzn >/dev/null

mvn -pl agent-security-start -am spring-boot:run
