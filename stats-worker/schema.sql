-- SmarterTube opt-in anonymous stats. Counters only — no ids, no IPs.

-- One row per (UTC day, app version, Android SDK). Each opted-in install adds at most 1 to
-- `pings` per day, so SUM(pings) for a day = daily active installs; SUM(new_week) over a
-- week = weekly actives; SUM(new_month) over a month = monthly actives; SUM(first) = new installs.
CREATE TABLE IF NOT EXISTS pings (
  day       TEXT    NOT NULL,
  version   TEXT    NOT NULL,
  sdk       INTEGER NOT NULL,
  pings     INTEGER NOT NULL DEFAULT 0,
  new_week  INTEGER NOT NULL DEFAULT 0,
  new_month INTEGER NOT NULL DEFAULT 0,
  first     INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (day, version, sdk)
);

-- Crash groups, keyed by a hash of the (message-free) stack trace and the app version.
CREATE TABLE IF NOT EXISTS crashes (
  sig       TEXT    NOT NULL,
  version   TEXT    NOT NULL,
  count     INTEGER NOT NULL DEFAULT 0,
  first_day TEXT    NOT NULL,
  last_day  TEXT    NOT NULL,
  sdk       INTEGER,
  device    TEXT,
  trace     TEXT    NOT NULL,
  PRIMARY KEY (sig, version)
);

-- Cached /stats responses (one row per rounded ?days value), so public page views read one row
-- instead of re-scanning `pings`. Refreshed at most every few minutes (see src/index.js).
CREATE TABLE IF NOT EXISTS stats_cache (
  days INTEGER PRIMARY KEY,
  body TEXT    NOT NULL,
  at   INTEGER NOT NULL
);

-- Install source breakdown (F-Droid, Obtainium, sideload, ...): the same daily counters as `pings`,
-- keyed by a fixed allow-listed bucket. Sent by app versions from v0.9.16 on; older versions omit it.
CREATE TABLE IF NOT EXISTS pings_src (
  day       TEXT    NOT NULL,
  src       TEXT    NOT NULL,
  pings     INTEGER NOT NULL DEFAULT 0,
  new_week  INTEGER NOT NULL DEFAULT 0,
  new_month INTEGER NOT NULL DEFAULT 0,
  first     INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (day, src)
);

-- Optional feature-use counters: one row per (UTC day, feature). Today only 'cast' ("Play on TV was used
-- since this install's last usage count"). Sent by app versions with Play on TV; counts installs, not uses.
-- Existing deployments: run this statement once (wrangler d1 execute); until then the worker skips it.
CREATE TABLE IF NOT EXISTS feature_days (
  day     TEXT    NOT NULL,
  feature TEXT    NOT NULL,
  pings   INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (day, feature)
);

-- "Send diagnostics" reports: user-reviewed text, fetched by short code. Deleted after 30 days
-- (on the next report). No install id, no IP. Apply on an existing database with
-- `wrangler d1 execute smartertube-stats --remote --file=schema.sql` (all statements are IF NOT EXISTS).
CREATE TABLE IF NOT EXISTS reports (
  code    TEXT PRIMARY KEY,
  created INTEGER NOT NULL,
  version TEXT    NOT NULL,
  sdk     INTEGER NOT NULL,
  device  TEXT,
  body    TEXT    NOT NULL
);
