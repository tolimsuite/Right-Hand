package cn.tolim.righthand.support.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.tolim.righthand.support.constant.HttpStatus;
import cn.tolim.righthand.support.page.TableDataInfo;
import java.util.List;
import org.junit.jupiter.api.Test;

class ResultContractTest {

    @Test
    void rBuildsSuccessAndFailureResponses() {
        R<String> ok = R.ok("payload");
        assertEquals(HttpStatus.SUCCESS, ok.getCode());
        assertEquals("操作成功", ok.getMsg());
        assertEquals("payload", ok.getData());
        assertTrue(R.isSuccess(ok));
        assertFalse(R.isError(ok));

        R<Void> failed = R.fail(422, "参数不合法");
        assertEquals(422, failed.getCode());
        assertEquals("参数不合法", failed.getMsg());
        assertTrue(R.isError(failed));
        assertFalse(R.isSuccess(failed));
    }

    @Test
    void ajaxResultKeepsSuccessShapeAndSanitizesErrors() {
        AjaxResult ok = AjaxResult.success((Object) "data");
        assertTrue(ok.isSuccess());
        assertEquals(HttpStatus.SUCCESS, ok.get(AjaxResult.CODE_TAG));
        assertEquals("操作成功", ok.get(AjaxResult.MSG_TAG));
        assertEquals("data", ok.get(AjaxResult.DATA_TAG));

        AjaxResult quota = AjaxResult.error("insufficient balance on upstream account");
        assertEquals("模型额度不足，请联系管理员", quota.get(AjaxResult.MSG_TAG));
        AjaxResult credentials = AjaxResult.error("invalid api key");
        assertEquals("当前生成服务暂不可用", credentials.get(AjaxResult.MSG_TAG));
        AjaxResult chinese = AjaxResult.error("业务校验失败");
        assertEquals("业务校验失败", chinese.get(AjaxResult.MSG_TAG));
        AjaxResult english = AjaxResult.error("unexpected failure");
        assertEquals("操作失败", english.get(AjaxResult.MSG_TAG));
        assertTrue(quota.isError());

        AjaxResult warning = AjaxResult.warn("注意");
        assertTrue(warning.isWarn());
        assertEquals(warning, warning.put("extra", 1));
        assertEquals(1, warning.get("extra"));

        AjaxResult custom = AjaxResult.error(429, "稍后重试");
        assertEquals(429, custom.get(AjaxResult.CODE_TAG));
        assertNull(custom.get(AjaxResult.DATA_TAG));
    }

    @Test
    void pageAndErrorDetailsCarryStructuredValues() {
        TableDataInfo page = new TableDataInfo(List.of("a", "b"), 20L);
        page.setCode(HttpStatus.SUCCESS);
        page.setMsg("ok");
        assertEquals(20L, page.getTotal());
        assertEquals(List.of("a", "b"), page.getRows());
        assertEquals(HttpStatus.SUCCESS, page.getCode());
        assertEquals("ok", page.getMsg());

        ApiErrorDetails details = new ApiErrorDetails();
        details.setErrorCode("model_disabled");
        details.setField("modelId");
        details.setSuppliedValue("m-1");
        details.setReason("disabled");
        details.setAllowedValues(List.of("m-2"));
        details.setCatalogPath("/models/m-1");
        details.setRetryable(true);
        details.setTotalReferences(2L);
        details.setResourceIds(List.of("resource-1"));
        ApiErrorDetails.DependencyReference reference = new ApiErrorDetails.DependencyReference();
        reference.setType("model");
        reference.setId("m-1");
        reference.setCapabilityCode("video.generate");
        details.setReferences(List.of(reference));
        details.setReferenceImageIssues(List.of());

        assertEquals("model_disabled", details.getErrorCode());
        assertEquals("modelId", details.getField());
        assertEquals("m-1", details.getSuppliedValue());
        assertEquals("disabled", details.getReason());
        assertEquals(List.of("m-2"), details.getAllowedValues());
        assertEquals("/models/m-1", details.getCatalogPath());
        assertTrue(details.isRetryable());
        assertEquals(2L, details.getTotalReferences());
        assertEquals(List.of("resource-1"), details.getResourceIds());
        assertEquals("m-1", details.getReferences().get(0).getId());
        assertEquals("video.generate", details.getReferences().get(0).getCapabilityCode());
        assertTrue(details.getReferenceImageIssues().isEmpty());
    }
}
