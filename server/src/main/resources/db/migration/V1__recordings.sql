CREATE TABLE recording (
  id uuid PRIMARY KEY,
  activity text NOT NULL,
  started_at_ms bigint NOT NULL,
  ended_at_ms bigint NOT NULL,
  distance_m double precision NOT NULL,
  moving_ms bigint NOT NULL,
  point_count integer NOT NULL,
  longest_gap_ms bigint NOT NULL,
  steps integer NOT NULL,
  updated_at_ms bigint NOT NULL,
  deleted_at_ms bigint,
  name text,
  feel text,
  splits jsonb NOT NULL,
  received_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX recording_updated ON recording (updated_at_ms);

-- The GPS points of a recording are always read together, so they are one compressed piece.
CREATE TABLE track (
  recording_id uuid PRIMARY KEY REFERENCES recording (id) ON DELETE CASCADE,
  points bytea NOT NULL
);
