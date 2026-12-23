package cn.tolim.righthand.application.core.canvas.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import cn.tolim.righthand.support.exception.ServiceException;
import java.util.List;
import org.junit.jupiter.api.Test;

class CanvasAudioSplitInstructionTest {
    private static List<CanvasAudioSplitInstruction.Range> parse(String instruction, double duration) {
        return CanvasAudioSplitInstruction.parse(instruction, duration);
    }

    @Test
    void extractsOneOrSeveralRequestedRanges() {
        assertEquals(List.of(new CanvasAudioSplitInstruction.Range(0, 2)), parse("截取0–2秒", 10));
        assertEquals(
                List.of(new CanvasAudioSplitInstruction.Range(0, 3), new CanvasAudioSplitInstruction.Range(8, 12)),
                parse("分别截取0–3秒和8–12秒", 30));
        assertEquals(List.of(new CanvasAudioSplitInstruction.Range(0.5, 1.25)), parse("裁剪 0.5-1.25s", 10));
    }

    @Test
    void subtractsDeletedRangesAndMergesOverlaps() {
        assertEquals(
                List.of(new CanvasAudioSplitInstruction.Range(0, 10), new CanvasAudioSplitInstruction.Range(15, 30)),
                parse("删除10–15秒", 30));
        assertEquals(
                List.of(new CanvasAudioSplitInstruction.Range(0, 5), new CanvasAudioSplitInstruction.Range(12, 20)),
                parse("删除5到8秒和8到12秒", 20));
    }

    @Test
    void splitsAtTimestampsAndAtEqualIntervals() {
        assertEquals(
                List.of(
                        new CanvasAudioSplitInstruction.Range(0, 5),
                        new CanvasAudioSplitInstruction.Range(5, 12),
                        new CanvasAudioSplitInstruction.Range(12, 20)),
                parse("在第5秒和第12秒处切开", 20));
        assertEquals(
                List.of(
                        new CanvasAudioSplitInstruction.Range(0, 4),
                        new CanvasAudioSplitInstruction.Range(4, 8),
                        new CanvasAudioSplitInstruction.Range(8, 10)),
                parse("每4秒切分", 10));
        assertEquals(
                List.of(new CanvasAudioSplitInstruction.Range(0, 5), new CanvasAudioSplitInstruction.Range(5, 10)),
                parse("在00:05切开", 10));
    }

    @Test
    void rejectsUnknownOrOutOfRangeInstructions() {
        assertThrows(ServiceException.class, () -> parse("请帮我看看", 10));
        assertThrows(ServiceException.class, () -> parse("截取20–25秒", 10));
        assertThrows(ServiceException.class, () -> parse("在第15秒处切开", 10));
        assertThrows(ServiceException.class, () -> parse("删除全部", 10));
        assertThrows(ServiceException.class, () -> parse("", 10));
    }

    @Test
    void limitsTheNumberOfOutputs() {
        assertThrows(ServiceException.class, () -> parse("每0.1秒切分", 10));
        assertThrows(ServiceException.class, () -> parse("截取0–2秒", 0));
    }
}
