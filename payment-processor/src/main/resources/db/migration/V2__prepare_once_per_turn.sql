-- The dialog turn an intent was prepared in; null for an intent prepared outside a turn.
ALTER TABLE payment_intent ADD COLUMN turn_id text;
-- Hash of the prepare request: a repeat of the same request in the same turn gets the stored intent.
ALTER TABLE payment_intent ADD COLUMN request_fingerprint text;

-- A turn prepares at most one payment.
CREATE UNIQUE INDEX payment_intent_turn_uq
    ON payment_intent (client_id, turn_id)
    WHERE turn_id IS NOT NULL;
