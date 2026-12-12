package cn.tolim.righthand.task.error;

import cn.tolim.righthand.communal.error.ErrorCode;
import cn.tolim.righthand.communal.error.ErrorCodeDomain;
import cn.tolim.righthand.communal.error.ErrorMessageResolver;
import cn.tolim.righthand.communal.error.HttpStatus;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskErrorCodeTest {

    @Test
    void codesAreValidAndUniqueWithinTheTaskDomain() {
        Set<String> codes = new HashSet<>();
        Set<Integer> numbers = new HashSet<>();
        for (TaskErrorCode errorCode : TaskErrorCode.values()) {
            ErrorCode.validate(errorCode);
            assertTrue(codes.add(errorCode.code()), "duplicate code: " + errorCode.code());
            assertTrue(numbers.add(errorCode.number()), "duplicate number: " + errorCode.number());
            assertTrue(errorCode.code().matches("TASK_\\d{4}"));
            assertTrue(ErrorCodeDomain.TASK.contains(errorCode.number()));
        }
    }

    @Test
    void mapsCodesToHttpStatuses() {
        assertEquals(HttpStatus.NOT_FOUND, TaskErrorCode.TASK_NOT_FOUND.httpStatus());
        assertEquals(404, TaskErrorCode.TASK_NOT_FOUND.httpStatus().code());
        assertEquals(HttpStatus.CONFLICT, TaskErrorCode.INVALID_TRANSITION.httpStatus());
        assertEquals(409, TaskErrorCode.INVALID_TRANSITION.httpStatus().code());
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, TaskErrorCode.ATTEMPTS_EXHAUSTED.httpStatus());
        assertEquals(422, TaskErrorCode.ATTEMPTS_EXHAUSTED.httpStatus().code());
        assertEquals(HttpStatus.BAD_REQUEST, TaskErrorCode.INVALID_ESTIMATE.httpStatus());
        assertEquals(400, TaskErrorCode.INVALID_ESTIMATE.httpStatus().code());
        assertEquals(HttpStatus.CONFLICT, TaskErrorCode.CANCEL_CONFLICT.httpStatus());
        assertEquals(409, TaskErrorCode.CANCEL_CONFLICT.httpStatus().code());
        assertEquals(HttpStatus.CONFLICT, TaskErrorCode.APPROVAL_CONFLICT.httpStatus());
        assertEquals(409, TaskErrorCode.APPROVAL_CONFLICT.httpStatus().code());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, TaskErrorCode.MODEL_ADMISSION_REJECTED.httpStatus());
        assertEquals(429, TaskErrorCode.MODEL_ADMISSION_REJECTED.httpStatus().code());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, TaskErrorCode.MEDIA_MODEL_UNAVAILABLE.httpStatus());
        assertEquals(503, TaskErrorCode.MEDIA_MODEL_UNAVAILABLE.httpStatus().code());
    }

    @Test
    void messagesResolveFromTheTaskBundlePerLocale() {
        for (Locale locale : List.of(Locale.SIMPLIFIED_CHINESE, Locale.ENGLISH)) {
            ResourceBundle bundle = ResourceBundle.getBundle("i18n.task.messages", locale);
            for (TaskErrorCode errorCode : TaskErrorCode.values()) {
                assertTrue(bundle.containsKey(errorCode.messageKey()),
                        "missing " + errorCode.messageKey() + " for " + locale);
            }
        }
        assertEquals("任务不存在",
                ErrorMessageResolver.DEFAULT.resolve(Locale.SIMPLIFIED_CHINESE, TaskErrorCode.TASK_NOT_FOUND));
        assertEquals("Task not found",
                ErrorMessageResolver.DEFAULT.resolve(Locale.ENGLISH, TaskErrorCode.TASK_NOT_FOUND));
        assertEquals("Invalid task transition: PENDING to SUCCEEDED",
                ErrorMessageResolver.DEFAULT.resolve(Locale.ENGLISH, TaskErrorCode.INVALID_TRANSITION,
                        "PENDING", "SUCCEEDED"));
        assertEquals("任务已结束，无法取消：SUCCEEDED",
                ErrorMessageResolver.DEFAULT.resolve(Locale.SIMPLIFIED_CHINESE,
                        TaskErrorCode.CANCEL_CONFLICT, "SUCCEEDED"));
        assertEquals("Task already finished and cannot be cancelled: SUCCEEDED",
                ErrorMessageResolver.DEFAULT.resolve(Locale.ENGLISH, TaskErrorCode.CANCEL_CONFLICT, "SUCCEEDED"));
        assertEquals("审批无法处理，审批已决策或任务不在运行中：SUCCEEDED",
                ErrorMessageResolver.DEFAULT.resolve(Locale.SIMPLIFIED_CHINESE,
                        TaskErrorCode.APPROVAL_CONFLICT, "SUCCEEDED"));
        assertEquals("Approval cannot be processed, already decided or task not running: SUCCEEDED",
                ErrorMessageResolver.DEFAULT.resolve(Locale.ENGLISH, TaskErrorCode.APPROVAL_CONFLICT, "SUCCEEDED"));
    }
}
