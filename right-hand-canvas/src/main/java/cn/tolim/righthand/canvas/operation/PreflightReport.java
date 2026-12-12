// Ported from open-ai-canvas (MIT), backend/internal/app/cloud_agent_preflight.go
package cn.tolim.righthand.canvas.operation;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.List;

public record PreflightReport(List<OpFinding> findings, Summary summary) {

    public record Summary(int ok, int preconditionFailed, int unknownType, int invalid) {
    }

    public PreflightReport {
        findings = List.copyOf(Validate.notNull(findings, "findings"));
        Validate.notNull(summary, "summary");
    }

    static PreflightReport of(List<OpFinding> findings) {
        int ok = 0;
        int preconditionFailed = 0;
        int unknownType = 0;
        int invalid = 0;
        for (OpFinding finding : findings) {
            switch (finding.status()) {
                case OK -> ok++;
                case PRECONDITION_FAILED -> preconditionFailed++;
                case UNKNOWN_TYPE -> unknownType++;
                case INVALID -> invalid++;
            }
        }
        return new PreflightReport(findings, new Summary(ok, preconditionFailed, unknownType, invalid));
    }
}
