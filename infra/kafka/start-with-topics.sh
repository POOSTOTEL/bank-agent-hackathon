#!/bin/bash
# Starts the broker and creates the audit topics: the apache/kafka image has no setting for topic creation.
# The script stays PID 1 and passes SIGTERM on, so the broker shuts down cleanly.
set -euo pipefail

readonly BOOTSTRAP_SERVER=localhost:9092
readonly AUDIT_TOPIC=audit.events.v1
readonly AUDIT_DEAD_LETTER_TOPIC=audit.events.v1.dlt
readonly AUDIT_PARTITIONS=6
readonly AUDIT_RETENTION_MS=$((14 * 24 * 60 * 60 * 1000))
readonly BROKER_POLL_SECONDS=2

wait_for_broker() {
  until /opt/kafka/bin/kafka-broker-api-versions.sh --bootstrap-server "$BOOTSTRAP_SERVER" >/dev/null 2>&1; do
    kill -0 "$broker_pid" 2>/dev/null || return 1
    sleep "$BROKER_POLL_SECONDS"
  done
}

# The dead-letter topic gets the same partition count: Spring Kafka publishes a failed record
# to the partition number it was read from.
create_topic() {
  /opt/kafka/bin/kafka-topics.sh --bootstrap-server "$BOOTSTRAP_SERVER" \
    --create --if-not-exists --topic "$1" \
    --partitions "$AUDIT_PARTITIONS" --replication-factor 1 \
    --config "retention.ms=$AUDIT_RETENTION_MS"
}

# Runs beside the broker. If a topic cannot be created the broker is stopped: the container exits and is
# restarted instead of staying up without topics.
create_audit_topics() {
  wait_for_broker || return 0
  if ! { create_topic "$AUDIT_TOPIC" && create_topic "$AUDIT_DEAD_LETTER_TOPIC"; }; then
    kill -TERM "$broker_pid"
  fi
}

/etc/kafka/docker/run &
broker_pid=$!
trap 'kill -TERM "$broker_pid"' TERM INT

# In the background: bash runs a trap only after the foreground command has returned, and a stop signal
# must not wait for a Kafka command-line tool.
create_audit_topics &

# `wait` returns early when the trap fires, so it is repeated until the broker has really exited.
broker_status=0
while kill -0 "$broker_pid" 2>/dev/null; do
  wait "$broker_pid" && broker_status=0 || broker_status=$?
done
exit "$broker_status"
