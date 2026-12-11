package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TaskSearchCriteriaTest {

    @Test
    void copiesTheStatusFilterAndKeepsAbsentFiltersAbsent() {
        Set<TaskStatus> statuses = new LinkedHashSet<>();
        statuses.add(TaskStatus.RUNNING);
        TaskSearchCriteria criteria = new TaskSearchCriteria(Id.generate(), statuses, null, null);

        statuses.clear();

        assertEquals(Set.of(TaskStatus.RUNNING), criteria.statuses());
        assertNull(criteria.providerId());
        assertNull(criteria.modelId());
    }

    @Test
    void treatsAMissingStatusSetAsNoFilter() {
        assertEquals(Set.of(), new TaskSearchCriteria(Id.generate(), null, "openai", "gpt-image-1").statuses());
    }

    @Test
    void rejectsAMissingCanvas() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new TaskSearchCriteria(null, Set.of(), null, null)).errorCode());
    }

    @Test
    void rejectsBlankProviderOrModelNames() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new TaskSearchCriteria(Id.generate(), Set.of(), " ", null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new TaskSearchCriteria(Id.generate(), Set.of(), null, "")).errorCode());
    }

    @Test
    void equalityCoversEveryFilter() {
        Id canvasId = Id.generate();
        TaskSearchCriteria criteria = new TaskSearchCriteria(canvasId, Set.of(TaskStatus.RUNNING), "openai",
                "gpt-image-1");

        assertEquals(new TaskSearchCriteria(canvasId, Set.of(TaskStatus.RUNNING), "openai", "gpt-image-1"), criteria);
        assertEquals(new TaskSearchCriteria(canvasId, Set.of(TaskStatus.RUNNING), "openai", "gpt-image-1").hashCode(),
                criteria.hashCode());
    }
}
