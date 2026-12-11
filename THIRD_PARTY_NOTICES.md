# Third-Party Notices

Parts of Right-Hand are Java/Python ports of logic from the following MIT-licensed projects.
The original copyright notices are reproduced below as required by the MIT License.

## open-ai-canvas (MIT)

Copyright (c) 2026 ddcat and Open AI Canvas contributors

Ported areas: canvas operation envelope semantics (leaf-path patches, precondition/before
values, mutation receipts), canvas snapshot history cadence, agent SSE replay/cursor and
run-snapshot conventions.

Source: https://github.com/ddcat/open-ai-canvas (local reference copy: `open-ai-canvas-main`)

## Toonflow (MIT)

Copyright (c) 2026 HBAI-Ltd

Ported areas: media task checkpoint/resume and billing hold/settle/release semantics,
reserve/finalize gateway idempotency, SSE progress/keepalive conventions.

Source: local reference copy `Toonflow-app-master`

## novanova-studio (MIT)

Copyright (c) 2026 zhenglin

Ported areas: task charge-on-create / refund-on-failure ordering reference.

Source: local reference copy `novanova-studio-master`

## TencentDB-Agent-Memory (algorithm reference only)

Tencent is pleased to support the open source community by making TencentDB Agent Memory
available. Copyright (C) 2026 Tencent. All rights reserved.

Used as an algorithm/design reference only (memory layering, dedupe decision flow, hybrid
recall with RRF, injection channels). No source code was copied verbatim; the Python
implementation is a clean-room rewrite of the described semantics.

Source: local reference copy `TencentDB-Agent-Memory-feat-server_team`
