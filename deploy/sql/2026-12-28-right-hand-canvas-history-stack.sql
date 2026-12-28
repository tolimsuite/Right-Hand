-- 2026-12-28 right_hand_canvas_history_stack
-- DEF-BASIC-01 shared canvas redo: persistent per-user undo/redo stacks.
-- Repository has no migration framework; execute manually in filename date order after backup.
BEGIN;

CREATE TABLE IF NOT EXISTS right_hand_canvas_history_stack (
  id BIGSERIAL PRIMARY KEY,
  project_id BIGINT NOT NULL,
  workspace_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  stack_type VARCHAR(8) NOT NULL,
  operation_row_id BIGINT NOT NULL,
  operation_id VARCHAR(64) NOT NULL,
  sequence BIGINT NOT NULL,
  create_time TIMESTAMP NOT NULL DEFAULT NOW(),
  CONSTRAINT ck_rh_canvas_history_stack_type CHECK (stack_type IN ('UNDO', 'REDO')),
  CONSTRAINT uq_rh_canvas_history_stack_seq UNIQUE (workspace_id, user_id, stack_type, sequence),
  CONSTRAINT uq_rh_canvas_history_stack_op UNIQUE (workspace_id, user_id, stack_type, operation_row_id)
);

CREATE INDEX IF NOT EXISTS idx_rh_canvas_history_stack_top
  ON right_hand_canvas_history_stack (workspace_id, user_id, stack_type, sequence DESC);

-- Undo/redo needs the operation's after-state to validate multi-step history.
-- Existing rows keep NULL and fall back to version checks; new writes populate it.
ALTER TABLE right_hand_canvas_operation_object
  ADD COLUMN IF NOT EXISTS after_content_json TEXT;

COMMENT ON TABLE right_hand_canvas_history_stack IS 'Per-user persistent undo/redo stack entries for shared canvas operations.';
COMMENT ON COLUMN right_hand_canvas_history_stack.stack_type IS 'UNDO = operation can be undone; REDO = undo operation can be redone.';
COMMENT ON COLUMN right_hand_canvas_history_stack.operation_row_id IS 'right_hand_canvas_operation.id of the applied/undo/redo operation.';
COMMENT ON COLUMN right_hand_canvas_history_stack.sequence IS 'Monotonic per workspace+user+stack_type; max(sequence) is stack top.';
COMMENT ON COLUMN right_hand_canvas_operation_object.after_content_json IS 'Content snapshot after the operation; used by multi-step undo/redo semantic checks.';

COMMIT;
