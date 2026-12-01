-- Outcomes of payment confirmation for the Grafana dashboard: who confirmed, cancelled or let expire
-- which payment. The columns come from PaymentEventPayload of the contracts module.

CREATE VIEW v_confirmations AS
SELECT event_id,
       occurred_at,
       type,
       client_id,
       user_id,
       chat_id,
       turn_id,
       trace_id,
       payload ->> 'intentId'                  AS intent_id,
       (payload ->> 'documentId')::bigint      AS document_id,
       (payload ->> 'amount')::numeric         AS amount,
       payload ->> 'currency'                  AS currency,
       payload ->> 'recipientName'             AS recipient_name,
       payload ->> 'recipientUnp'              AS recipient_unp,
       payload ->> 'recipientAccount'          AS recipient_account,
       payload ->> 'payerAccount'              AS payer_account,
       payload ->> 'purpose'                   AS purpose,
       payload ->> 'requisitesHash'            AS requisites_hash,
       payload ->> 'status'                    AS status,
       payload ->> 'closeReason'               AS close_reason,
       payload ->> 'bankReference'             AS bank_reference
FROM audit_event
WHERE type IN ('PAYMENT_CONFIRMED', 'PAYMENT_CANCELLED', 'CONFIRMATION_EXPIRED');
