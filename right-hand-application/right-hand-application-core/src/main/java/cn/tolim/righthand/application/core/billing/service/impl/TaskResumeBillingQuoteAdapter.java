package cn.tolim.righthand.application.core.billing.service.impl;

import cn.tolim.righthand.application.core.billing.service.BusinessBillingQuoteAdapter;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.rps.dto.TaskResumeRequest;
import cn.tolim.righthand.application.core.rps.service.ITaskResumeService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TaskResumeBillingQuoteAdapter implements BusinessBillingQuoteAdapter {
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final ITaskResumeService taskResumeService;

    @Override
    public boolean supports(String quoteType) {
        return "TASK_RESUME".equals(quoteType);
    }

    @Override
    public BillingQuoteVO quote(String quoteType, JsonNode payload, Long userId) {
        try {
            if (payload == null || !payload.isObject() || payload.size() != 1 || !payload.has("taskId")) {
                throw new ServiceException(Messages.get(
                        "error.application_core.billing.service.impl.asset_extract_billing_quote_adapter.1"));
            }
            TaskResumeRequest request = objectMapper.treeToValue(payload, TaskResumeRequest.class);
            ConstraintViolation<TaskResumeRequest> violation = validator.validate(request).stream()
                    .sorted(java.util.Comparator.comparing(
                            item -> item.getPropertyPath().toString()))
                    .findFirst()
                    .orElse(null);
            if (violation != null) {
                throw new ServiceException(violation.getMessage());
            }
            return taskResumeService.quoteResume(request.getTaskId(), userId);
        } catch (JsonProcessingException e) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.asset_extract_billing_quote_adapter.1"));
        }
    }
}
