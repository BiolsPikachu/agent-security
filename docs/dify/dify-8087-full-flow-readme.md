# Dify -> Agent Security 全流程 README（固定 8087）

目标：让 Dify 的模型与工具请求都走 `agent-security` 网关（`8087`），并完成端到端验证与审计追踪。

如果你要做“全量代理 + 智能体/MCP 纳管”，请继续看：
- `docs/dify/dify-full-proxy-observability-readme.md`

---

## 1. 拓扑与结论

完整链路：
1. Dify Chat/Workflow -> Agent Security（Docker=`http://host.docker.internal:8087`；非容器=`http://localhost:8087`）
2. Agent Security -> 策略检查/审计
3. Agent Security -> 上游模型（`mock` 或 OpenAI-Compatible，比如通义兼容模式）

关键结论：
1. 你现在的端口统一用 `8087`。
2. Dify 模型供应商建议 `API Base` 填不带 `/v1` 的地址：
   - `http://host.docker.internal:8087`（Dify 在 Docker）
   - `http://localhost:8087`（Dify 在宿主机）
3. 如果日志出现 `/v1/v1/chat/completions`，本项目已做兼容路由，不会再 404。

---

## 2. 启动与健康检查

启动后端：

```bash
./scripts/run_start.sh
```

检查健康：

```bash
curl -sS http://localhost:8087/actuator/health
```

预期：返回 `{"status":"UP"...}`。

---

## 3. 可选：让网关上游走通义（而不是 mock）

默认 `application.yml` 是 `mock`，适合链路验收。  
如果你要 `Dify -> 网关 -> 通义`，把网关模型提供商改成 OpenAI-Compatible。

建议配置（示例）：

```yaml
agent:
  security:
    provider:
      model:
        type: openai-compatible
        base-url: https://dashscope.aliyuncs.com/compatible-mode/v1
        api-key: ${DASHSCOPE_API_KEY:}
```

重启 `run_start.sh` 后生效。

---

## 4. Dify 模型配置（直连网关）

路径：`设置 -> 模型供应商 -> OpenAI-Compatible(或 OpenAI API 兼容)`

填写：
1. `API Base`：
   - Docker：`http://host.docker.internal:8087`
   - 非容器：`http://localhost:8087`
2. `API Key`: `change-me-for-production`（或你自定义 key）
3. `Model`:
   - 快速验收：`mock-model`
   - 上游已切通义后：填你在通义兼容模式使用的模型名（如 `qwen-plus`）

说明：
1. 不要在 `API 扩展` 里配这个网关用于模型调用。
2. 如果你填了 `/v1` 也能工作，但建议不带 `/v1`，更稳。

---

## 5. Dify 工具配置（OpenAPI 导入）

路径：`顶部导航 -> 工具 -> 自定义工具(或 Tools) -> OpenAPI 导入`

不要用：`工作室 -> 导入 DSL 文件`（这是应用 DSL，不是 OpenAPI）。

文件选择（均已是 `8087`）：
1. Docker 场景优先：`docs/dify/tool-gateway-openapi.compat.docker-host.yaml`
2. 宿主机场景优先：`docs/dify/tool-gateway-openapi.compat.yaml`
3. 老版本兜底（仅工具）：`docs/dify/tool-gateway-openapi.compat.tools-only*.yaml`

鉴权：
1. `Authorization` 选 Bearer
2. Token 填 `change-me-for-production`

---

## 6. 创建聊天应用（推荐）

路径：`工作室 -> 导入 DSL 文件`

导入：
1. 推荐聊天 DSL：`docs/dify/dsl/chat-assistant-llm-no-deps.dsl.yml`
2. 导入后在 LLM 节点选你刚配置的网关模型

最小测试问题：
1. `帮我查北京天气`（应触发 `weather_lookup`）
2. `执行 SQL: select 1`（应触发 `ASK_USER` 或 `BLOCK`）
3. 确认后重试（`confirm=true/confirmed=true`）

---

## 7. 命令行一键验收

项目脚本默认已经是 `8087`：

```bash
./scripts/verify_dify_e2e.sh
```

如果你要“一次性验证全链路可观测（model/tool/skill/a2a/mcp/kb + 控制平面资产统计）”，直接执行：

```bash
./scripts/verify_full_observability_e2e.sh
```

连 Dify App API 一起测：

```bash
DIFY_BASE_URL=http://localhost \
DIFY_APP_API_KEY=<你的Dify应用APIKey> \
DIFY_APP_TYPE=chat \
./scripts/verify_dify_e2e.sh
```

预期：
1. `weather_lookup` -> `action=ALLOW`
2. `db_query`（未确认）-> `ASK_USER` 或 `BLOCK`
3. `db_query`（confirm=true）-> 可继续执行

---

## 8. 审计追踪验证

拿到返回里的 `trace_id` 后查询：

```bash
curl -sS -H "Authorization: Bearer change-me-for-production" \
http://localhost:8087/v1/audit/<trace_id>
```

预期事件：
1. `MODEL_REQUEST/MODEL_RESPONSE`
2. `TOOL_REQUEST/TOOL_RESPONSE`
3. 命中策略时有 `POLICY_HIT`

---

## 9. 故障定位速查

1. 日志报 `No static resource v1`：
   - 你打到了 `/v1` 根路径，模型入口应是 `/v1/chat/completions`。
2. 日志报 `/v1/v1/chat/completions`：
   - Dify base 和自动拼接重复了；建议把 `API Base` 改成不带 `/v1`。
3. Dify 导入 OpenAPI 报 `Missing app data in YAML content`：
   - 你走错入口了（走成了 `导入 DSL 文件`）。
4. 401：
   - 检查 Bearer token 是否为网关 key，且 Dify 工具和模型都填了。
5. Dify 容器连不上宿主机：
   - 地址必须用 `host.docker.internal:8087`，不能用 `localhost:8087`。
6. 工具测试报 `blocked by SSRF protection`：
   - 这是 Dify 的 SSRF 防护拦截了本地/私网地址，不是网关接口错误。
   - 方案 A：在 Dify 的 `ssrf_proxy` 配置中放行 `host.docker.internal:8087`（并重启 `ssrf_proxy/api/worker`）。
   - 方案 B：把网关通过公网域名（如 ngrok/cloudflared）暴露后再在工具里配置该 HTTPS 地址。
