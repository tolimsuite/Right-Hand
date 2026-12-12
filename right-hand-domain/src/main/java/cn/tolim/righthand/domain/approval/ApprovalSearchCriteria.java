package cn.tolim.righthand.domain.approval;

public record ApprovalSearchCriteria(ApprovalStatus status) {

    public boolean filtersByStatus() {
        return status != null;
    }
}
