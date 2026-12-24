# P17 全量透传契约矩阵（可重复本地入口）

本目录把 P16 仅存在于 `.right-hand-local/` 的矩阵逻辑提升为受版本管理的可执行脚本。大结果 JSON、捕获 payload、素材、日志仍在 gitignored 的 `.right-hand-local/`。

## 边界

- 只允许 `127.0.0.1:18081` 隔离 RightHand → `127.0.0.1:18000` 本地 mock Heart；不把 8080/3100 的 Heart 配置改成 mock。
- Heart 层用真实的 `load_model_registry` + `TokenHubProviderAdapter` + `httpx.MockTransport`，不创建真实网络请求。
- `p17-usermodels.json` 必须从当前 18081 的 `POST /user/model/list` 重新抓取；不要手写模型清单。
- 隔离实例上传素材时需要本地 ffprobe/ffmpeg 与本地存储模式（仅测试期间，用完恢复）。本次已验证的 Windows ffprobe 在 `.right-hand-local/tools/ffmpeg-extract/ffmpeg-9.1-essentials_build/bin/`；临时切换/恢复走现有管理端 `/config/storage/config`，不直接改库。
- 测试项目必须可写且可删除；本次使用空的未命名测试项目 2，测后通过 `/user/canvas/project/delete` 删除，资源随之清理。

## 执行顺序（从仓库根目录）

1. 生成并登记本地合成素材（首帧、尾帧、参考图、4 秒 WAV、4.208 秒 1280x720 MP4）：

   ```powershell
   python deploy\contract-matrix\generate-fixtures.py
   $env:RIGHT_HAND_FFPROBE_PATH='G:\Project\Right-Hand\.right-hand-local\tools\ffmpeg-extract\ffmpeg-9.1-essentials_build\bin\ffprobe.exe'
   # 在隔离实例临时切换 local 存储并重启 18081（切勿改 8080），随后：
   $env:P17_API_BASE='http://127.0.0.1:18081'; $env:P17_WORKSPACE_ID='<可写临时项目/工作区编号>'
   node deploy\contract-matrix\upload-fixtures.mjs
   ```

   脚本写入 `.right-hand-local/p17-uploaded-resources.json`（含五种素材的 resourceId）。执行前确认该工作区无用户内容；本次测后已删除。

2. 用当前 Heart registry 刷新本地 mock 的只读路由快照（首次自动把旧 fixture 备份到 `p17-mock-registry-before.json`）；重启 18081 使 RightHand 路由缓存刷新：

   ```powershell
   G:\Project\Heart\.venv\Scripts\python.exe deploy\contract-matrix\refresh-mock-registry.py
   ```

3. 抓取 18081 最新用户模型目录：

   ```powershell
   node deploy\contract-matrix\fetch-catalog.mjs
   ```

4. 前端 A 层：移动端同款真实 `buildCanvasGenerationRequest` + 模型参数 schema/rules，写 `.right-hand-local/p17-front-layer.json`：

   ```powershell
   cd right-hand-web\web
   .\node_modules\.bin\vitest.cmd run --config ..\..\deploy\contract-matrix\vitest.config.mjs
   cd ..\..
   ```

   覆盖每个 active 图片/视频能力；对隐藏的原始 URL 字段注入 stale 值并断言未进入请求。

5. 后端 B/C 层：逐场景 `/user/generation/{image|video}/quote` 与提交，捕获 18081→mock 18000 的实际 payload（约 118 次，写 `.right-hand-local/p17-backend-layer.json`；先把 mock captures 文件备份/清空）：

   ```powershell
   node deploy\contract-matrix\run-backend.mjs
   ```

6. Heart D 层：对每条捕获跑真实 adapter + MockTransport，并验证 YT 五类非法音频在厂商调用前被拦截：

   ```powershell
   G:\Project\Heart\.venv\Scripts\python.exe deploy\contract-matrix\heart-layer.py
   ```

7. 汇总逐模型/能力/字段：

   ```powershell
   node deploy\contract-matrix\reconcile.mjs
   ```

8. 安全边界探针（直接向 18081 报价一个带原始 `wm_url` / 嵌套 `logo_url` 的请求，确认仍被 RightHand 拒绝）：

   ```powershell
   node deploy\contract-matrix\security-probe.mjs
   ```

9. 收尾：停止 18081；把 `.right-hand-local/p17-oss-config-before.json` 经管理端保存回恢复；把 `p17-mock-registry-before.json` 还原到 mock fixture；删除临时画布项目。8080/3100 未改动。

## 读结果

- `.right-hand-local/p17-matrix-result.json`：逐能力 `PASS` / `BLOCKED_EXTERNAL`，逐字段 `PASS` / `PASS-FIXED` / `BLOCKED_EXTERNAL`、A/C/D 层次、hidden proof、custom-model 外部证据。
- `.right-hand-local/p17-final-report.md`：本轮结论、统计对比、修复文件、回归结果与仍存外部依赖。
- 负向断言固定集合：`runtime/referenceVideoDurations|referenceVideoSeconds|inputVideoSeconds` 是 RightHand 服务端由已登记素材生成的内部时长元数据，只允许服务端写入；`image_references/video_references/audio_references` 只能由服务端从已验证资源重建，前端原始数组会被覆盖。
