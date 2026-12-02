#!/usr/bin/env bash
# Returns the stand to the state of a fresh start right before the defense: bank data back to the seed,
# no chats, payments or agent turns of rehearsals, every demo client free. The audit journal is append-only
# and keeps rehearsal events; deploy/vps/README.md shows how to start with an empty database instead.
# Run from the repository root on the VPS: deploy/vps/reset-demo.sh
set -euo pipefail

compose() {
  docker compose -f docker-compose.yml -f deploy/vps/compose.vps.yml "$@"
}

compose exec -T bank-mock wget -qO- --post-data= http://localhost:8080/mock/reset
echo "bank-mock: seed data restored"

compose exec -T postgres psql -v ON_ERROR_STOP=1 -U postgres -d bankagent -c "
  truncate facade.chat_message, facade.chat, facade.payment_intent_watch, facade.client_occupancy,
           payment.payment_intent_event, payment.payment_intent,
           agent.agent_step, agent.agent_turn, agent.llm_call;"
echo "postgres: chats, payments, agent turns and occupied clients removed"

compose exec -T redis redis-cli FLUSHALL >/dev/null
echo "redis: chat context cache cleared"
