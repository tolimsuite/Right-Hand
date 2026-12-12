package cn.tolim.righthand.request.config;

import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.task.approval.ApprovalExecutionService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ApprovalExecutionConfiguration {

    @Bean
    public ApprovalExecutionService approvalExecutionService(TaskRepository taskRepository,
                                                             ApprovalRepository approvalRepository,
                                                             CanvasOperationApplier canvasOperationApplier,
                                                             BillingGateway billingGateway,
                                                             TaskProgressPublisher progressPublisher) {
        return new ApprovalExecutionService(taskRepository, approvalRepository, canvasOperationApplier,
                billingGateway, progressPublisher);
    }
}
