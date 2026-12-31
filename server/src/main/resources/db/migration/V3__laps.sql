-- What was planned for a recording, and the laps it was split into.
ALTER TABLE recording
  ADD COLUMN workout text,
  ADD COLUMN laps jsonb NOT NULL DEFAULT '[]';
