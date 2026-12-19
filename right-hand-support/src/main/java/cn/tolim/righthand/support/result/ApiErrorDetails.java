package cn.tolim.righthand.support.result;

import java.math.BigDecimal;
import java.util.List;

public class ApiErrorDetails {
    private String errorCode;
    private String field;
    private String suppliedValue;
    private String reason;
    private List<String> allowedValues;
    private String catalogPath;
    private boolean retryable;
    private Long totalReferences;
    private List<DependencyReference> references;
    private List<String> resourceIds;
    private List<ReferenceImageIssue> referenceImageIssues;

    public String getErrorCode() {
        return errorCode;
    }

    public void setErrorCode(String errorCode) {
        this.errorCode = errorCode;
    }

    public String getField() {
        return field;
    }

    public void setField(String field) {
        this.field = field;
    }

    public String getSuppliedValue() {
        return suppliedValue;
    }

    public void setSuppliedValue(String suppliedValue) {
        this.suppliedValue = suppliedValue;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public List<String> getAllowedValues() {
        return allowedValues;
    }

    public void setAllowedValues(List<String> allowedValues) {
        this.allowedValues = allowedValues;
    }

    public String getCatalogPath() {
        return catalogPath;
    }

    public void setCatalogPath(String catalogPath) {
        this.catalogPath = catalogPath;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public void setRetryable(boolean retryable) {
        this.retryable = retryable;
    }

    public Long getTotalReferences() {
        return totalReferences;
    }

    public void setTotalReferences(Long totalReferences) {
        this.totalReferences = totalReferences;
    }

    public List<DependencyReference> getReferences() {
        return references;
    }

    public void setReferences(List<DependencyReference> references) {
        this.references = references;
    }

    public List<String> getResourceIds() {
        return resourceIds;
    }

    public void setResourceIds(List<String> resourceIds) {
        this.resourceIds = resourceIds;
    }

    public List<ReferenceImageIssue> getReferenceImageIssues() {
        return referenceImageIssues;
    }

    public void setReferenceImageIssues(List<ReferenceImageIssue> referenceImageIssues) {
        this.referenceImageIssues = referenceImageIssues;
    }

    public record ReferenceImageIssue(
            String resourceId,
            int index,
            String kind,
            BigDecimal actual,
            BigDecimal minimum,
            BigDecimal maximum,
            int width,
            int height) {}

    public static class DependencyReference {
        private String type;
        private String id;
        private String code;
        private String name;
        private String version;
        private String purpose;
        private String modelId;
        private String capabilityCode;
        private String reason;
        private String managementPath;

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getCode() {
            return code;
        }

        public void setCode(String code) {
            this.code = code;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getVersion() {
            return version;
        }

        public void setVersion(String version) {
            this.version = version;
        }

        public String getPurpose() {
            return purpose;
        }

        public void setPurpose(String purpose) {
            this.purpose = purpose;
        }

        public String getModelId() {
            return modelId;
        }

        public void setModelId(String modelId) {
            this.modelId = modelId;
        }

        public String getCapabilityCode() {
            return capabilityCode;
        }

        public void setCapabilityCode(String capabilityCode) {
            this.capabilityCode = capabilityCode;
        }

        public String getReason() {
            return reason;
        }

        public void setReason(String reason) {
            this.reason = reason;
        }

        public String getManagementPath() {
            return managementPath;
        }

        public void setManagementPath(String managementPath) {
            this.managementPath = managementPath;
        }
    }
}
