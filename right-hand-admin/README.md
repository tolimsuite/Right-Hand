# right-hand-admin

Owns the cross-domain platform administration and operations layer. It may depend on domain
modules; no domain module may depend on it. All mutations go through this module's own repositories
or published domain services; dashboard and task-monitor projections are read-only JdbcTemplate
aggregate queries.

## Capabilities

- System settings (key/value) and dictionaries (types + entries).
- Content operations: banners, FAQs, prompts, onboarding tours and SEO pages with admin CRUD and
  authenticated read endpoints under /api/v1/content.
- Content review queue for studio works and episodes: owner submission, administrative list/detail
  and approve/reject decisions.
- Identity administration is published by right-hand-identity (users list/detail/status/roles and
  role/permission management); this module's controllers expose it through /api/v1/admin/users,
  /api/v1/admin/roles and /api/v1/admin/permissions.
- Dashboard overview counts, operations health, admin task-monitor summary/list endpoints, and
  diagnostics report collection/summary/review.
- Persistence: rh_admin_setting, rh_admin_dict_type, rh_admin_dict_entry, rh_admin_banner,
  rh_admin_faq, rh_admin_prompt, rh_admin_onboarding_tour, rh_admin_seo_page,
  rh_admin_content_review and rh_admin_diagnostic_event.
- Permission: admin:manage (ADMIN only), plus existing studio:read/studio:write for content-review
  submission and authenticated reads for published content.

## Current limits

- System upgrade/deployment configuration, Nginx configuration management and external channel
  configuration endpoints from the reference product are not reproduced; operations health exposes
  runtime/database/version/memory facts only.
- Notification campaigns and notices are owned by right-hand-notification.
