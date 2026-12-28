-- Rollback for 2026-12-28-right-hand-canvas-history-stack.sql
-- Removes only the redo history stack table; operation/audit rows are untouched.
BEGIN;
DROP TABLE IF EXISTS right_hand_canvas_history_stack;
COMMIT;
