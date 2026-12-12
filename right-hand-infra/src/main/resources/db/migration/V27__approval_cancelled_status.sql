alter table agent_approvals drop constraint chk_agent_approvals_status;
alter table agent_approvals
    add constraint chk_agent_approvals_status
    check (status in ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'));

alter table agent_approvals drop constraint chk_agent_approvals_decision;
alter table agent_approvals
    add constraint chk_agent_approvals_decision
    check (
        (status = 'PENDING' and decided_at is null and decided_by is null)
        or (status in ('APPROVED', 'REJECTED', 'CANCELLED')
            and decided_at is not null and decided_by is not null)
    );
