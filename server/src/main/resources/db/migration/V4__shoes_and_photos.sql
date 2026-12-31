-- What was worn, whether the start is left out of what is shared, and the steps of every minute.
ALTER TABLE recording
  ADD COLUMN shoe text,
  ADD COLUMN hides_start boolean,
  ADD COLUMN rhythm text;

-- A deleted photo stays as a mark without its picture. A photo may arrive before its recording.
CREATE TABLE photo (
  id uuid PRIMARY KEY,
  recording_id uuid NOT NULL,
  added_at_ms bigint NOT NULL,
  deleted_at_ms bigint,
  jpeg bytea,
  received_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX photo_recording ON photo (recording_id);
