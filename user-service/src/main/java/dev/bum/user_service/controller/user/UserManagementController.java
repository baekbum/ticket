package dev.bum.user_service.controller.user;

import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.service.user.user.dto.*;
import dev.bum.user_service.service.user.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@Slf4j
@RequestMapping("/api/v1/manage")
@RestController
@RequiredArgsConstructor
public class UserManagementController {

    private final UserService userService;

    /**
     * 유저 등록 기능
     * @param info
     * @return
     */
    @PostMapping("/insert")
    public ResponseEntity<UserResponse> insert(@Valid @RequestBody InsertUserRequest info) {

        return ResponseEntity.ok(userService.insert(info));
    }

    /**
     * ID 중복 체크 기능
     * @param userId
     * @return
     */
    @GetMapping("/check/duplication/{userId}")
    public ResponseEntity<Void> isDuplicated(@PathVariable("userId") String userId) {

        userService.validateIsUserIdDuplicated(userId);
        log.info("[ID 중복 체크 완료 userId: {}]", userId);
        return ResponseEntity.ok().build();
    }

    /**
     * ID로 유저 정보를 검색하는 기능
     * @param userId
     * @return
     */
    @GetMapping("/select/id/{userId}")
    public ResponseEntity<UserResponse> selectById(@PathVariable("userId") String userId) {

        return ResponseEntity.ok(userService.selectById(userId));
    }

    /**
     * 조건에 따라 유저를 검색하는 기능
     * @param cond
     * @return
     */
    @PostMapping("/select")
    public ResponseEntity<CustomPageResponse<UserResponse>> selectByCond(@RequestBody UserCondRequest cond) {

        return ResponseEntity.ok(userService.selectByCond(cond));
    }

    /**
     * 자기 자신의 정보만 조회 가능
     * @param currentUserId
     * @return
     */
    @GetMapping("/select/me")
    public ResponseEntity<UserResponse> selectMyInfo(@AuthenticationPrincipal String currentUserId) {

        // Principal에 저장된 '현재 로그인한 유저의 ID'로만 조회하므로 남의 정보를 볼 방법이 없음!
        return ResponseEntity.ok(userService.selectById(currentUserId));
    }

    /**
     * 자기 자신의 정보만 수정 가능
     * @param currentUserId
     * @param info
     * @return
     */
    @PutMapping("/update/me")
    public ResponseEntity<UserResponse> updateMyInfo(
            @AuthenticationPrincipal String currentUserId,
            @Valid @RequestBody UpdateUserRequest info
    ) {

        if (info.getStatus() != null || info.getWithdrawAt() != null) {
            throw new IllegalArgumentException("계정 상태는 관리자만 변경할 수 있습니다.");
        }
        // 내 아이디로만 업데이트를 수행
        return ResponseEntity.ok(userService.update(currentUserId, info));
    }

    /**
     * 유저 정보를 업데이트 하는 기능
     * @param userId
     * @param info
     * @return
     */
    @PutMapping("/update/id/{userId}")
    public ResponseEntity<UserResponse> update(
            @PathVariable("userId") String userId,
            @Valid @RequestBody UpdateUserRequest info
    ) {

        return ResponseEntity.ok(userService.update(userId, info));
    }

    @PutMapping("/blacklist/id/{userId}")
    public ResponseEntity<UserResponse> blacklist(
            @PathVariable String userId,
            @RequestBody BlacklistRequest request
    ) {

        return ResponseEntity.ok(userService.blacklist(userId, request.until()));
    }

    public record BlacklistRequest(LocalDate until) {
    }

    /**
     * 패스워드 초기화
     * @param userId
     * @return
     */
    @PutMapping("/init/password/{userId}")
    public ResponseEntity<Void> initPassword(@PathVariable("userId") String userId) {

        userService.initPassword(userId);
        return ResponseEntity.ok().build();
    }

    /**
     * 유저를 삭제하는 기능
     * @param userId
     * @return
     */
    @DeleteMapping("/delete/id/{userId}")
    public ResponseEntity<UserResponse> delete(@PathVariable("userId") String userId) {

        return ResponseEntity.ok(userService.delete(userId));
    }

    @DeleteMapping("/delete/bulk")
    public ResponseEntity<Void> deleteBulk(@Valid @RequestBody DeleteUserBulkRequest info) {

        userService.deleteBulk(info);
        return ResponseEntity.ok().build();
    }

    /**
     * 비밀번호가 일치하는지 확인
     * @param info
     * @return
     */
    @PostMapping("/validate/info")
    public ResponseEntity<Void> validateInfo(@Valid @RequestBody ValidatePasswordRequest info) {

        userService.validateInfo(info);
        return ResponseEntity.ok().build();
    }
}
