# Changelog

All notable changes to RightHand, an internal enterprise system, are documented here.

<p><a href="CHANGELOG.md"><strong>English</strong></a> · <a href="CHANGELOG.zh.md">简体中文</a></p>

Current version: 0.1.0-SNAPSHOT.

## [0.1.0-SNAPSHOT] - 2026-12-18

### New Features

- **BrainID sign-in and account types.** Authentication is delegated to BrainID through OIDC: users are redirected to BrainID to sign in and returned to RightHand. Accounts use
  `usertype` to distinguish ordinary users from administrators.
- **AI assistants and agent runtime.** Conversational assistant sessions with streaming replies,
  conversation context, tool invocation, artifacts, source imports, session recovery and deletion,
  series adoption, agent pools, and runtime agent administration. Built-in and user-published
  Skills can be browsed, managed, and executed through the Skill runtime.
- **Models, providers, and routing configuration.** Model and provider management, model
  capability/function mapping, provider error rules, request logs, queue monitoring, and provider
  balance monitoring. Includes TokenDance account and catalog integration, official relay and
  prompt resources, image/audio capability templates, voice libraries and voice tags.
- **Optional Heart upstream HTTP relay integration.** Models gain `invocationMode` and
  `heartRouteKey`; `HEART` mode applies to text, image, audio, and video through the same
  ProviderClient/protocol path, with only the transport redirected to Heart's
  `/api/v1/upstream/{route_key}` relay and its injected upstream credentials. Heart route lookup is
  included; user billing remains in RightHand. Deployments must add the `invocation_mode` and
  `heart_route_key` columns to `right_hand_ai_model` first.
- **Media generation and task processing.** Image, video, and audio generation workflows with
  voice previews/workbench and reference audio; provider callbacks including Vidu, Kling, MiniMax,
  and MPS; media task queues, leases, retries, and compensation; storage/OSS upload and local
  storage configuration; image detection and moderation setup; ASR and Tencent media settings.
- **Creative workspaces and production.** Projects, episodes, scripts, timelines and exports;
  storyboard generation/workbench; comic projects, episodes, scripts, and assets; canvas
  conversations, editing, publication and publication bundles; composition and director tools;
  independent 3D previz projects, documents, scene editing, and project assets; creation steps,
  project generation settings, copying, and publishing flows.
- **Assets and content discovery.** Asset center and asset extraction, personal reference
  materials, official asset libraries, public discovery content, discovery submission management,
  home banners, FAQs, notices, and user notifications.
- **Billing and credits.** Billing quotes and details, credit consumption, and balance records.
- **Administration and operations.** Administration dashboard, brand and home-page configuration,
  system configuration, audit/operation/login logs, diagnostics, provider upstream operations,
  cache and configuration connectivity checks, SEO management, Nginx management, and system
  upgrade controls.
- **Platform and delivery capabilities.** Consumer/public and management API groups, WebSocket
  and SSE streams, scheduled task administration, dynamic configuration, API envelope encryption,
  and an OpenAPI 3.0.1 contract generated from compiled controllers and validated during the build.