package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.domain.identity.IdentityAdministrationService;
import cn.tolim.righthand.request.dto.UserPageView;
import cn.tolim.righthand.request.dto.UserStatusUpdateRequest;
import cn.tolim.righthand.request.dto.UserView;
import cn.tolim.righthand.request.web.ApiRoutes;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.function.Function;

@RestController
@RequestMapping(ApiRoutes.USERS)
public class UserAdminController {

    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final IdentityAdministrationService administrationService;

    public UserAdminController(IdentityAdministrationService administrationService) {
        this.administrationService = administrationService;
    }

    @Operation(summary = "分页查询用户列表")
    @GetMapping
    public UserPageView list(@RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                             @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        return UserPageView.of(administrationService.pageUsers(PageRequest.of(
                parseNumber(page, "page", Integer::parseInt),
                parseNumber(size, "size", Integer::parseInt))));
    }

    @Operation(summary = "更新用户状态")
    @PatchMapping("/{userId}/status")
    public UserView changeStatus(@PathVariable("userId") String userId,
                                 @Valid @RequestBody UserStatusUpdateRequest request) {
        return UserView.of(administrationService.changeStatus(Id.of(userId), request.status()));
    }

    @Operation(summary = "为用户分配角色")
    @PutMapping("/{userId}/roles/{roleCode}")
    public UserView assignRole(@PathVariable("userId") String userId,
                               @PathVariable("roleCode") String roleCode) {
        return UserView.of(administrationService.assignRole(Id.of(userId), roleCode));
    }

    @Operation(summary = "撤销用户角色")
    @DeleteMapping("/{userId}/roles/{roleCode}")
    public ResponseEntity<Void> revokeRole(@PathVariable("userId") String userId,
                                           @PathVariable("roleCode") String roleCode) {
        administrationService.revokeRole(Id.of(userId), roleCode);
        return ResponseEntity.noContent().build();
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }
}
