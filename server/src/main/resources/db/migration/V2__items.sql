-- Small things such as goals. The server does not look inside, so a new kind needs no change here.
CREATE TABLE item (
  kind text NOT NULL,
  id text NOT NULL,
  updated_at_ms bigint NOT NULL,
  body text,
  received_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (kind, id)
);
