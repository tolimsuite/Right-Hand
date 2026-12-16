# right-hand-compute

Owns compute-node registration, probe/health observations, reservation and queue state, and
scene-assistant settings.

## Capabilities

- Compute nodes: save/create/list/detail/update/delete, activate, maintenance, deactivate, probe,
  health record, probe history and certificate inspection. Node states follow
  DRAFT -> VERIFIED -> ACTIVE -> MAINTENANCE/INACTIVE; probes must cover the node's declared
  capability set and carry a 24-hour validity window at the domain level.
- Reservations and queue: idempotent request keys, node selection by pool/engine/task kind and
  capacity, queue promotion on complete/cancel, and a paginated operator queue view.
- Scene assistant: global settings, per-user preference, and availability reasons based on enabled
  nodes and user preference.
- Persistence: rh_compute_node, rh_compute_node_probe, rh_compute_node_health,
  rh_compute_reservation, rh_compute_queue, rh_compute_scene_assistant_setting and
  rh_compute_scene_assistant_user_setting.
- Permissions: compute:read (USER and ADMIN) and compute:manage (ADMIN).

## Current limits

- Probe and health observations are submitted by an administrator; there is no worker HTTP probe,
  TLS handshake or background health polling.
- Reservation expiry/queue promotion runs on complete/cancel only; there is no scheduled expiry
  sweep and no direct task dispatch or billing linkage.
- Certificate inspection validates PEM input and extracts metadata but does not persist CA chains.
