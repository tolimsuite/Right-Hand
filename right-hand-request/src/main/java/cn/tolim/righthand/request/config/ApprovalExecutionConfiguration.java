package cn.tolim.righthand.request.config;

import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.notification.NotificationPublisher;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.task.approval.ApprovalExecutionService;
import cn.tolim.righthand.task.approval.ApprovalService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class ApprovalExecutionConfiguration {

    @Bean
    public ApprovalExecutionService approvalExecutionService(TaskRepository taskRepository,
                                                             ApprovalRepository approvalRepository,
                                                             CanvasOperationApplier canvasOperationApplier,
                                                             BillingGateway billingGateway,
                                                             TaskProgressPublisher progressPublisher,
                                                             NotificationPublisher notificationPublisher) {
        return new ApprovalExecutionService(taskRepository, approvalRepository, canvasOperationApplier,
                billingGateway, progressPublisher, notificationPublisher);
    }

    @Bean
    public ApprovalService approvalService(TaskRepository taskRepository, ApprovalRepository approvalRepository,
                                           NotificationPublisher notificationPublisher) {
        return new ApprovalService(taskRepository, approvalRepository, Clock.systemUTC(), notificationPublisher);
    }
}
