// Ported from open-ai-canvas (MIT), backend/internal/canvas/edit_leases.go
package cn.tolim.righthand.canvas.lease;

import cn.tolim.righthand.communal.validation.Validate;

public sealed interface LeaseToken {

    record Granted(String token) implements LeaseToken {

        public Granted {
            Validate.notBlank(token, "token");
        }
    }

    record Conflict(String holder) implements LeaseToken {

        public Conflict {
            Validate.notBlank(holder, "holder");
        }
    }
}
