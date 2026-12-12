package cn.tolim.righthand.communal.dictionary;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TaskStatusTest {

    @Test
    void wireCodesMatchTheFrozenContract() {
        assertEquals(List.of("PENDING", "RUNNING", "RETRYING", "SUCCEEDED", "FAILED", "CANCELLED"),
                Arrays.stream(TaskStatus.values()).map(CodedEnum::code).toList());
        assertEquals(List.of("llm", "image", "video", "audio", "embedding"),
                Arrays.stream(ChannelCapability.values()).map(CodedEnum::code).toList());
    }

    @Test
    void resolvesCodesAndRejectsUnknownOnes() {
        assertSame(TaskStatus.RETRYING, TaskStatus.fromCode("RETRYING"));
        assertSame(TaskStatus.CANCELLED, TaskStatus.fromCode("CANCELLED"));
        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE,
                assertThrows(BizException.class, () -> TaskStatus.fromCode("UNKNOWN")).errorCode());
    }

    @Test
    void resolvesDictionaryLabelsPerLocale() {
        List<EnumOption> zh = Dictionaries.options(TaskStatus.class, Locale.SIMPLIFIED_CHINESE);
        assertEquals(new EnumOption("PENDING", "待处理"), zh.get(0));
        assertEquals("失败", zh.get(4).label());

        List<EnumOption> en = Dictionaries.options(TaskStatus.class, Locale.ENGLISH);
        assertEquals(new EnumOption("PENDING", "Pending"), en.get(0));

        List<EnumOption> enCapabilities = Dictionaries.options(ChannelCapability.class, Locale.ENGLISH);
        assertEquals("Large language model", enCapabilities.get(0).label());
        assertEquals(List.of("llm", "image", "video", "audio", "embedding"),
                enCapabilities.stream().map(EnumOption::code).toList());
    }
}
