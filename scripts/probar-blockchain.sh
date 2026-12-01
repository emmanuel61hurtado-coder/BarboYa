#!/usr/bin/env bash
# Levanta una red local de Hardhat, despliega los contratos y prueba la conexion
# de la API con Web3j. Requiere Node, Java 21 y Maven. Solo usa claves publicas
# de la red local, sin ningun valor.
set -e
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PORT=8545
cd "$ROOT/contracts"
[ -d node_modules ] || npm ci --no-fund --no-audit

node node_modules/hardhat/internal/cli/cli.js node --port $PORT >"${TMPDIR:-/tmp}/barboya-hardhat.log" 2>&1 &
NODE_PID=$!
trap 'kill $NODE_PID 2>/dev/null' EXIT
for _ in $(seq 1 60); do
  curl -s -m 2 -X POST -H 'Content-Type: application/json' \
    -d '{"jsonrpc":"2.0","method":"eth_chainId","params":[],"id":1}' "http://127.0.0.1:$PORT" >/dev/null && break
  sleep 1
done

node node_modules/hardhat/internal/cli/cli.js run scripts/deploy.js --network localhost
address() { node -p "require('./deployments/localhost.json').$1"; }
export BARBOYA_CHAIN_RPC="http://127.0.0.1:$PORT"
# Cuenta numero 1 de Hardhat: clave publica y conocida, solo para la red local
export BARBOYA_CHAIN_KEY=0x59c6995e998f97a5a0044966f0945389dc9e86dae88c7a8412f4603b6b78690d
export BARBOYA_CHAIN_VERIFICATION="$(address OrderVerification)"
export BARBOYA_CHAIN_REPUTATION="$(address ReputationRegistry)"

cd "$ROOT/backend-springboot"
mvn -B -q test -Dtest=ChainLocalNetworkTest -Dsurefire.failIfNoSpecifiedTests=false
echo "Blockchain: la API escribio y leyo en los contratos de la red local"
