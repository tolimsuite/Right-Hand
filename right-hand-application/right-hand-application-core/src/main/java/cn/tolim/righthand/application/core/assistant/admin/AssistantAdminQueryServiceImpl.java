package cn.tolim.righthand.application.core.assistant.admin;

import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.BudgetQuery;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.InputQuery;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.PageRequest;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.RunQuery;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.ToolQuery;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.BudgetAuthorizationDetail;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.BudgetAuthorizationSummary;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.BudgetReservationSummary;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.EventSummary;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.InputQuestionTrace;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.InputRequestDetail;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.InputRequestSummary;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.PageView;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.RunDetail;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.RunSummary;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.ToolCatalogItem;
import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession;
import cn.tolim.righthand.application.core.assistant.mapper.RightHandAssistantSessionMapper;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests.AuthorizationQuery;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.AuthorizationPageView;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.AuthorizationView;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.ReservationView;
import cn.tolim.righthand.application.core.billing.service.AssistantBillingBudgetService;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeEvent;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeInputDraft;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeInputRequest;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeEventMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeInputDraftMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeInputRequestMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class AssistantAdminQueryServiceImpl implements AssistantAdminQueryService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int DETAIL_EVENT_LIMIT = 100;

    private final RightHandRuntimeRunMapper runMapper;
    private final RightHandRuntimeEventMapper eventMapper;
    private final RightHandRuntimeInputRequestMapper inputRequestMapper;
    private final RightHandRuntimeInputDraftMapper inputDraftMapper;
    private final RightHandAssistantSessionMapper sessionMapper;
    private final AssistantBillingBudgetService billingBudgetService;
    private final AssistantToolCatalog toolCatalog;
    private final AssistantSensitiveReadAudit sensitiveReadAudit;
    private final ObjectMapper objectMapper;

    public AssistantAdminQueryServiceImpl(
            RightHandRuntimeRunMapper runMapper,
            RightHandRuntimeEventMapper eventMapper,
            RightHandRuntimeInputRequestMapper inputRequestMapper,
            RightHandRuntimeInputDraftMapper inputDraftMapper,
            RightHandAssistantSessionMapper sessionMapper,
            AssistantBillingBudgetService billingBudgetService,
            AssistantToolCatalog toolCatalog,
            AssistantSensitiveReadAudit sensitiveReadAudit,
            ObjectMapper objectMapper) {
        this.runMapper = runMapper;
        this.eventMapper = eventMapper;
        this.inputRequestMapper = inputRequestMapper;
        this.inputDraftMapper = inputDraftMapper;
        this.sessionMapper = sessionMapper;
        this.billingBudgetService = billingBudgetService;
        this.toolCatalog = toolCatalog;
        this.sensitiveReadAudit = sensitiveReadAudit;
        this.objectMapper = objectMapper;
    }

    @Override
    public PageView<RunSummary> listRuns(RunQuery request) {
        normalize(request);
        LambdaQueryWrapper<RightHandRuntimeRun> query = Wrappers.lambdaQuery();
        query.eq(request.getRunId() != null, RightHandRuntimeRun::getId, request.getRunId())
                .eq(request.getSessionId() != null, RightHandRuntimeRun::getSessionId, request.getSessionId())
                .eq(request.getUserId() != null, RightHandRuntimeRun::getUserId, request.getUserId())
                .eq(StringUtils.hasText(request.getStatus()), RightHandRuntimeRun::getStatus, request.getStatus())
                .ge(
                        request.getCreateStartTime() != null,
                        RightHandRuntimeRun::getCreateTime,
                        request.getCreateStartTime())
                .le(request.getCreateEndTime() != null, RightHandRuntimeRun::getCreateTime, request.getCreateEndTime())
                .and(w -> w.isNull(RightHandRuntimeRun::getDelFlag).or().eq(RightHandRuntimeRun::getDelFlag, "0"));
        if (StringUtils.hasText(request.getModuleCode()) || StringUtils.hasText(request.getMode())) {
            List<RightHandAssistantSession> sessions =
                    sessionMapper.selectList(Wrappers.<RightHandAssistantSession>lambdaQuery()
                            .select(RightHandAssistantSession::getId)
                            .eq(
                                    StringUtils.hasText(request.getModuleCode()),
                                    RightHandAssistantSession::getModuleCode,
                                    request.getModuleCode())
                            .eq(
                                    StringUtils.hasText(request.getMode()),
                                    RightHandAssistantSession::getMode,
                                    request.getMode())
                            .and(w -> w.isNull(RightHandAssistantSession::getDelFlag)
                                    .or()
                                    .eq(RightHandAssistantSession::getDelFlag, "0")));
            if (sessions.isEmpty()) {
                return emptyPage(request);
            }
            query.in(
                    RightHandRuntimeRun::getSessionId,
                    sessions.stream().map(RightHandAssistantSession::getId).toList());
        }
        query.orderByDesc(RightHandRuntimeRun::getId);
        PageHelper.startPage(request.getPageNum(), request.getPageSize());
        List<RightHandRuntimeRun> runs = runMapper.selectList(query);
        PageInfo<RightHandRuntimeRun> pageInfo = new PageInfo<>(runs);
        Map<Long, RightHandAssistantSession> sessions = sessionsForRuns(runs);
        return page(
                runs.stream()
                        .map(run -> runSummary(run, sessions.get(run.getSessionId())))
                        .toList(),
                pageInfo,
                request);
    }

    @Override
    public RunDetail getRunDetail(Long runId) {
        RightHandRuntimeRun run = runMapper.selectById(runId);
        if (run == null || "1".equals(run.getDelFlag())) {
            throw new ServiceException(
                    Messages.get("error.application_core.assistant.admin.assistant_admin_query_service_impl.1"), 404);
        }
        RightHandAssistantSession session =
                run.getSessionId() == null ? null : sessionMapper.selectById(run.getSessionId());
        List<RightHandRuntimeEvent> events = eventMapper.selectList(Wrappers.<RightHandRuntimeEvent>lambdaQuery()
                .select(
                        RightHandRuntimeEvent::getId,
                        RightHandRuntimeEvent::getSeq,
                        RightHandRuntimeEvent::getEventType,
                        RightHandRuntimeEvent::getEntityId,
                        RightHandRuntimeEvent::getEntityRevision,
                        RightHandRuntimeEvent::getCausationId,
                        RightHandRuntimeEvent::getCreateTime)
                .eq(RightHandRuntimeEvent::getRunId, runId)
                .orderByDesc(RightHandRuntimeEvent::getSeq)
                .last("LIMIT " + DETAIL_EVENT_LIMIT));
        List<RightHandRuntimeInputRequest> inputs =
                inputRequestMapper.selectList(Wrappers.<RightHandRuntimeInputRequest>lambdaQuery()
                        .eq(RightHandRuntimeInputRequest::getRunId, runId)
                        .orderByDesc(RightHandRuntimeInputRequest::getId));
        Map<Long, List<RightHandRuntimeInputDraft>> drafts = draftsForRequests(inputs);
        RunDetail detail = new RunDetail();
        detail.setRun(runSummary(run, session));
        detail.setRecentEvents(events.stream()
                .sorted(Comparator.comparing(RightHandRuntimeEvent::getSeq))
                .map(this::eventSummary)
                .toList());
        detail.setInputRequests(inputs.stream()
                .map(input -> inputSummary(input, run.getUserId(), drafts.get(input.getId())))
                .toList());
        sensitiveReadAudit.record("RUN", runId);
        return detail;
    }

    @Override
    public PageView<ToolCatalogItem> listTools(ToolQuery request) {
        normalize(request);
        String keyword = normalized(request.getKeyword());
        List<ToolCatalogItem> filtered = toolCatalog.list().stream()
                .filter(item -> !StringUtils.hasText(keyword)
                        || normalized(item.getCode()).contains(keyword)
                        || normalized(item.getName()).contains(keyword)
                        || normalized(item.getDescription()).contains(keyword))
                .filter(item -> !StringUtils.hasText(request.getSideEffectLevel())
                        || request.getSideEffectLevel().equals(item.getSideEffectLevel()))
                .filter(item -> request.getBillable() == null || request.getBillable() == item.isBillable())
                .filter(item -> request.getEnabled() == null || request.getEnabled() == item.isEnabled())
                .toList();
        int from = Math.min((request.getPageNum() - 1) * request.getPageSize(), filtered.size());
        int to = Math.min(from + request.getPageSize(), filtered.size());
        PageView<ToolCatalogItem> page = new PageView<>();
        page.setItems(new ArrayList<>(filtered.subList(from, to)));
        page.setTotal(filtered.size());
        page.setPageNum(request.getPageNum());
        page.setPageSize(request.getPageSize());
        return page;
    }

    @Override
    public PageView<BudgetAuthorizationSummary> listBudgets(BudgetQuery request) {
        normalize(request);
        AuthorizationQuery query = new AuthorizationQuery();
        query.setAuthorizationId(request.getAuthorizationId());
        query.setRuntimeRunId(request.getRunId());
        query.setPayerUserId(request.getPayerUserId());
        query.setStatus(request.getStatus());
        query.setPageNum(request.getPageNum());
        query.setPageSize(request.getPageSize());
        AuthorizationPageView result = billingBudgetService.listAuthorizations(query);
        List<BudgetAuthorizationSummary> items =
                safe(result.getRows()).stream().map(this::budgetSummary).toList();
        PageView<BudgetAuthorizationSummary> page = new PageView<>();
        page.setItems(items);
        page.setTotal(result.getTotal());
        page.setPageNum(result.getPageNum());
        page.setPageSize(result.getPageSize());
        return page;
    }

    @Override
    public BudgetAuthorizationDetail getBudgetDetail(Long authorizationId) {
        AuthorizationView authorization = billingBudgetService.getAuthorization(authorizationId);
        if (authorization == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.assistant.admin.assistant_admin_query_service_impl.2"), 404);
        }
        BudgetAuthorizationDetail detail = new BudgetAuthorizationDetail();
        detail.setAuthorization(budgetSummary(authorization));
        detail.setReservations(billingBudgetService.listReservations(authorizationId).stream()
                .map(this::reservationSummary)
                .toList());
        sensitiveReadAudit.record("BUDGET", authorizationId);
        return detail;
    }

    @Override
    public PageView<InputRequestSummary> listInputs(InputQuery request) {
        normalize(request);
        LambdaQueryWrapper<RightHandRuntimeInputRequest> query = Wrappers.lambdaQuery();
        query.eq(request.getRequestId() != null, RightHandRuntimeInputRequest::getId, request.getRequestId())
                .eq(request.getRunId() != null, RightHandRuntimeInputRequest::getRunId, request.getRunId())
                .eq(
                        StringUtils.hasText(request.getRequestKey()),
                        RightHandRuntimeInputRequest::getRequestKey,
                        request.getRequestKey())
                .eq(
                        StringUtils.hasText(request.getStatus()),
                        RightHandRuntimeInputRequest::getStatus,
                        request.getStatus())
                .ge(
                        request.getCreateStartTime() != null,
                        RightHandRuntimeInputRequest::getCreateTime,
                        request.getCreateStartTime())
                .le(
                        request.getCreateEndTime() != null,
                        RightHandRuntimeInputRequest::getCreateTime,
                        request.getCreateEndTime());
        if (request.getUserId() != null) {
            List<RightHandRuntimeRun> runs = runMapper.selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                    .select(RightHandRuntimeRun::getId)
                    .eq(RightHandRuntimeRun::getUserId, request.getUserId()));
            if (runs.isEmpty()) {
                return emptyPage(request);
            }
            query.in(
                    RightHandRuntimeInputRequest::getRunId,
                    runs.stream().map(RightHandRuntimeRun::getId).toList());
        }
        query.orderByDesc(RightHandRuntimeInputRequest::getId);
        PageHelper.startPage(request.getPageNum(), request.getPageSize());
        List<RightHandRuntimeInputRequest> inputs = inputRequestMapper.selectList(query);
        PageInfo<RightHandRuntimeInputRequest> pageInfo = new PageInfo<>(inputs);
        Map<Long, RightHandRuntimeRun> runs = runsForInputs(inputs);
        Map<Long, List<RightHandRuntimeInputDraft>> drafts = draftsForRequests(inputs);
        List<InputRequestSummary> summaries = inputs.stream()
                .map(input -> {
                    RightHandRuntimeRun run = runs.get(input.getRunId());
                    return inputSummary(input, run == null ? null : run.getUserId(), drafts.get(input.getId()));
                })
                .toList();
        return page(summaries, pageInfo, request);
    }

    @Override
    public InputRequestDetail getInputDetail(Long requestId) {
        RightHandRuntimeInputRequest input = inputRequestMapper.selectById(requestId);
        if (input == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.assistant.admin.assistant_admin_query_service_impl.3"), 404);
        }
        RightHandRuntimeRun run = runMapper.selectById(input.getRunId());
        List<RightHandRuntimeInputDraft> drafts =
                inputDraftMapper.selectList(Wrappers.<RightHandRuntimeInputDraft>lambdaQuery()
                        .eq(RightHandRuntimeInputDraft::getInputRequestId, requestId)
                        .orderByAsc(RightHandRuntimeInputDraft::getQuestionId));
        InputRequestDetail detail = new InputRequestDetail();
        detail.setRequest(inputSummary(input, run == null ? null : run.getUserId(), drafts));
        detail.setQuestions(questionTraces(input, drafts));
        sensitiveReadAudit.record("INPUT", requestId);
        return detail;
    }

    private Map<Long, RightHandAssistantSession> sessionsForRuns(List<RightHandRuntimeRun> runs) {
        Set<Long> ids = runs.stream()
                .map(RightHandRuntimeRun::getSessionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (ids.isEmpty()) return Collections.emptyMap();
        return sessionMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(
                        RightHandAssistantSession::getId,
                        Function.identity(),
                        (left, right) -> left,
                        LinkedHashMap::new));
    }

    private Map<Long, RightHandRuntimeRun> runsForInputs(List<RightHandRuntimeInputRequest> inputs) {
        Set<Long> ids = inputs.stream()
                .map(RightHandRuntimeInputRequest::getRunId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (ids.isEmpty()) return Collections.emptyMap();
        return runMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(
                        RightHandRuntimeRun::getId, Function.identity(), (left, right) -> left, LinkedHashMap::new));
    }

    private Map<Long, List<RightHandRuntimeInputDraft>> draftsForRequests(List<RightHandRuntimeInputRequest> inputs) {
        List<Long> ids =
                inputs.stream().map(RightHandRuntimeInputRequest::getId).toList();
        if (ids.isEmpty()) return Collections.emptyMap();
        return inputDraftMapper
                .selectList(Wrappers.<RightHandRuntimeInputDraft>lambdaQuery()
                        .in(RightHandRuntimeInputDraft::getInputRequestId, ids))
                .stream()
                .collect(Collectors.groupingBy(RightHandRuntimeInputDraft::getInputRequestId));
    }

    private RunSummary runSummary(RightHandRuntimeRun run, RightHandAssistantSession session) {
        RunSummary view = new RunSummary();
        view.setId(run.getId());
        view.setSessionId(run.getSessionId());
        view.setTurnId(run.getTurnId());
        view.setUserId(run.getUserId());
        view.setModuleCode(session == null ? null : session.getModuleCode());
        view.setMode(session == null ? null : session.getMode());
        view.setExecutorStrategy(run.getExecutorStrategy());
        view.setStatus(run.getStatus());
        view.setStateRevision(run.getStateRevision());
        view.setPlanRevision(run.getPlanRevision());
        view.setPauseReason(run.getPauseReason());
        view.setResumeStatus(run.getResumeStatus());
        view.setStopRequested(run.getStopRequested());
        view.setNextAction(run.getNextAction());
        view.setNextRetryAt(run.getNextRetryAt());
        view.setCreateTime(run.getCreateTime());
        view.setUpdateTime(run.getUpdateTime());
        return view;
    }

    private EventSummary eventSummary(RightHandRuntimeEvent event) {
        EventSummary view = new EventSummary();
        view.setId(event.getId());
        view.setSeq(event.getSeq());
        view.setType(event.getEventType());
        view.setEntityId(event.getEntityId());
        view.setEntityRevision(event.getEntityRevision());
        view.setCausationId(event.getCausationId());
        view.setCreateTime(event.getCreateTime());
        return view;
    }

    private InputRequestSummary inputSummary(
            RightHandRuntimeInputRequest input, Long userId, List<RightHandRuntimeInputDraft> drafts) {
        int questionCount = questionMetadata(input.getQuestionBundleJson()).size();
        int answered = (int) safe(drafts).stream()
                .filter(draft -> "ANSWERED".equals(draft.getAnswerState()))
                .count();
        InputRequestSummary view = new InputRequestSummary();
        view.setId(input.getId());
        view.setRunId(input.getRunId());
        view.setUserId(userId);
        view.setRequestKey(input.getRequestKey());
        view.setRoundNo(input.getRoundNo());
        view.setSchemaDigest(input.getSchemaDigest());
        view.setContextDigest(input.getContextDigest());
        view.setPlanRevision(input.getPlanRevision());
        view.setStatus(input.getStatus());
        view.setQuestionCount(questionCount);
        view.setAnsweredCount(Math.min(answered, questionCount));
        view.setUnansweredCount(Math.max(0, questionCount - answered));
        view.setSuspendedAt(input.getSuspendedAt());
        view.setExpiresAt(input.getExpiresAt());
        view.setCreateTime(input.getCreateTime());
        view.setUpdateTime(input.getUpdateTime());
        return view;
    }

    private List<InputQuestionTrace> questionTraces(
            RightHandRuntimeInputRequest input, List<RightHandRuntimeInputDraft> drafts) {
        Map<String, QuestionMetadata> questions = questionMetadata(input.getQuestionBundleJson());
        Map<String, RightHandRuntimeInputDraft> draftMap = safe(drafts).stream()
                .collect(Collectors.toMap(
                        RightHandRuntimeInputDraft::getQuestionId,
                        Function.identity(),
                        (left, right) -> left.getDraftRevision() >= right.getDraftRevision() ? left : right,
                        LinkedHashMap::new));
        LinkedHashSet<String> ids = new LinkedHashSet<>(questions.keySet());
        ids.addAll(draftMap.keySet());
        return ids.stream()
                .map(id -> {
                    QuestionMetadata metadata = questions.getOrDefault(id, new QuestionMetadata(id, null, false));
                    RightHandRuntimeInputDraft draft = draftMap.get(id);
                    InputQuestionTrace view = new InputQuestionTrace();
                    view.setQuestionId(id);
                    view.setKind(metadata.kind());
                    view.setRequired(metadata.required());
                    view.setAnswerState(draft == null ? "UNANSWERED" : draft.getAnswerState());
                    view.setDraftRevision(
                            draft == null || draft.getDraftRevision() == null ? 0L : draft.getDraftRevision());
                    view.setSelectedCount(draft == null ? 0 : arraySize(draft.getChoiceIdsJson()));
                    view.setFreeTextLength(
                            draft == null || draft.getFreeText() == null
                                    ? 0
                                    : draft.getFreeText().length());
                    view.setFreeTextPreviewRedacted(
                            draft != null && StringUtils.hasText(draft.getFreeText()) ? "已脱敏" : null);
                    view.setUpdateTime(draft == null ? null : draft.getUpdateTime());
                    return view;
                })
                .toList();
    }

    private Map<String, QuestionMetadata> questionMetadata(String json) {
        if (!StringUtils.hasText(json)) return Collections.emptyMap();
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode items = root.isArray() ? root : root.path("questions");
            if (!items.isArray()) return Collections.emptyMap();
            Map<String, QuestionMetadata> result = new LinkedHashMap<>();
            for (JsonNode item : items) {
                String id = text(item, "questionId");
                if (!StringUtils.hasText(id)) id = text(item, "id");
                if (!StringUtils.hasText(id)) continue;
                String kind = text(item, "kind");
                if (!StringUtils.hasText(kind)) kind = text(item, "type");
                result.put(
                        id, new QuestionMetadata(id, kind, item.path("required").asBoolean(false)));
            }
            return result;
        } catch (Exception ignored) {
            return Collections.emptyMap();
        }
    }

    private int arraySize(String json) {
        if (!StringUtils.hasText(json)) return 0;
        try {
            JsonNode node = objectMapper.readTree(json);
            return node.isArray() ? node.size() : 0;
        } catch (Exception ignored) {
            return 0;
        }
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private BudgetAuthorizationSummary budgetSummary(AuthorizationView source) {
        BudgetAuthorizationSummary view = new BudgetAuthorizationSummary();
        view.setId(source.getId());
        view.setRunId(source.getRuntimeRunId());
        view.setPayerUserId(source.getPayerUserId());
        view.setRevision(source.getRevision());
        view.setApprovedTotal(source.getApprovedTotal());
        view.setReservedAmount(source.getReservedAmount());
        view.setSettledAmount(source.getSettledAmount());
        view.setCurrencyUnit(source.getCurrencyUnit());
        view.setStatus(source.getStatus());
        view.setExpiresAt(source.getExpiresAt());
        view.setPolicyDigest(source.getPolicyDigest());
        view.setCreateTime(source.getCreateTime());
        view.setUpdateTime(source.getUpdateTime());
        return view;
    }

    private BudgetReservationSummary reservationSummary(ReservationView source) {
        BudgetReservationSummary view = new BudgetReservationSummary();
        view.setId(source.getId());
        view.setAuthorizationRevision(source.getAuthorizationRevision());
        view.setLogicalCallKey(source.getLogicalCallKey());
        view.setAttemptNo(source.getAttemptNo());
        view.setOperationKind(source.getOperationKind());
        view.setApprovalId(source.getApprovalId());
        view.setRuntimeStepId(source.getRuntimeStepId());
        view.setMediaTaskId(source.getMediaTaskId());
        view.setBillingTraceId(source.getBillingTraceId());
        view.setRequestDigest(source.getRequestDigest());
        view.setQuoteDigest(source.getQuoteDigest());
        view.setQuotedUpperBound(source.getQuotedUpperBound());
        view.setReservedAmount(source.getReservedAmount());
        view.setWalletFrozenAmount(source.getWalletFrozenAmount());
        view.setSettledAmount(source.getSettledAmount());
        view.setReleasedAmount(source.getReleasedAmount());
        view.setWalletRefundedAmount(source.getWalletRefundedAmount());
        view.setState(source.getState());
        view.setSettlementKey(source.getSettlementKey());
        view.setCreateTime(source.getCreateTime());
        view.setUpdateTime(source.getUpdateTime());
        return view;
    }

    private void normalize(PageRequest request) {
        request.setPageNum(request.getPageNum() == null || request.getPageNum() < 1 ? 1 : request.getPageNum());
        request.setPageSize(
                request.getPageSize() == null || request.getPageSize() < 1
                        ? 20
                        : Math.min(request.getPageSize(), MAX_PAGE_SIZE));
    }

    private String normalized(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private <T> List<T> safe(List<T> list) {
        return list == null ? Collections.emptyList() : list;
    }

    private <T> PageView<T> page(List<T> items, PageInfo<?> pageInfo, PageRequest request) {
        PageView<T> page = new PageView<>();
        page.setItems(items);
        page.setTotal(pageInfo.getTotal());
        page.setPageNum(request.getPageNum());
        page.setPageSize(request.getPageSize());
        return page;
    }

    private <T> PageView<T> emptyPage(PageRequest request) {
        PageView<T> page = new PageView<>();
        page.setItems(Collections.emptyList());
        page.setTotal(0);
        page.setPageNum(request.getPageNum());
        page.setPageSize(request.getPageSize());
        return page;
    }

    private record QuestionMetadata(String id, String kind, boolean required) {}
}
