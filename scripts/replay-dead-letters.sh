#!/usr/bin/env bash
# Sends parked messages back to their topic, once whatever broke them is fixed.
# Usage: scripts/replay-dead-letters.sh payment.events
set -euo pipefail
cd "$(dirname "$0")/.."

topic=${1:?Which topic? For example payment.events}
batch=$(mktemp)
trap 'rm -f "$batch"' EXIT

kafka() { docker compose exec -T kafka "/opt/kafka/bin/$1" --bootstrap-server localhost:9092 "${@:2}"; }

# Read the whole batch before sending any of it. A message that is still broken comes
# straight back to the .dlt topic, and piping one into the other would never end.
kafka kafka-console-consumer.sh --topic "$topic.dlt" --group "replay-$topic" --from-beginning \
  --timeout-ms 8000 --property print.key=true < /dev/null 2> /dev/null > "$batch" || true

if [ -s "$batch" ]; then
  kafka kafka-console-producer.sh --topic "$topic" --property parse.key=true < "$batch"
fi
echo "$(wc -l < "$batch") messages replayed"
