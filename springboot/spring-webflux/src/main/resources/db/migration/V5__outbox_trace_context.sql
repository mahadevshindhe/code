-- W3C trace context of the transaction that wrote the event. The relay resumes it when it publishes,
-- so one order's saga is one distributed trace instead of one trace per hop.
ALTER TABLE outbox_events ADD COLUMN traceparent TEXT;
