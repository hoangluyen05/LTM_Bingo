
package com.bingo.arena;

import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api")
public class GameController {
    private final GameService game;
    private final Auth auth;

    public GameController(GameService game, Auth auth) {
        this.game = game;
        this.auth = auth;
    }

    // Lấy danh tính từ token đã xác thực, thay vì nhận userId do client tự khai.
    private long uid(String token) {
        return auth.requestUser(token);
    }

    // Kích thước bảng đến từ query string, mặc định 5 khi tham số bị bỏ qua.
    // [FLOW-04.03] Đọc Bearer và cỡ bảng từ request.
    @PostMapping("/rooms")
    public Map<String, Object> create(
            @RequestHeader("Authorization") String token,
            @RequestParam(defaultValue = "5") int boardSize
    ) {
        return game.create(uid(token), boardSize);
    }

    // [FLOW-06.03] Lấy mã phòng từ URL và ID từ token.
    @PostMapping("/rooms/{code}/join")
    public Map<String, Object> join(
            @PathVariable String code,
            @RequestHeader("Authorization") String token
    ) {
        return game.join(code, uid(token));
    }

    // [FLOW-07.03] Chuyển yêu cầu đọc phòng sang service.
    @GetMapping("/rooms/{code}")
    public Map<String, Object> room(
            @PathVariable String code,
            @RequestHeader("Authorization") String token
    ) {
        return game.getRoom(code, uid(token));
    }

    // [FLOW-13.06] Xác thực rồi rời phòng được chỉ định.
    @PostMapping("/rooms/{code}/leave")
    public Map<String, String> leave(
            @PathVariable String code,
            @RequestHeader("Authorization") String token
    ) {
        game.leave(code, uid(token));
        return Map.of("message", "Đã rời phòng.");
    }

    // [FLOW-13.07] Xác thực rồi rời phòng theo tài khoản.
    @PostMapping("/rooms/leave-current")
    public Map<String, String> leaveCurrent(
            @RequestHeader("Authorization") String token
    ) {
        game.leaveCurrent(uid(token));
        return Map.of(
            "message",
            "Đã rời các phòng đang hoạt động."
        );
    }

    // [FLOW-08.03] Xác thực yêu cầu bắt đầu trận.
    @PostMapping("/rooms/{code}/start")
    public Map<String, Object> start(
            @PathVariable String code,
            @RequestHeader("Authorization") String token
    ) {
        return game.start(code, uid(token));
    }

    // Hai chỉ số ô trong JSON được tính từ 0 theo thứ tự từng hàng.
    public record SwapRequest(int from, int to) {}

    // [FLOW-10.04] Đọc ID trận và hai chỉ số từ body.
    @PostMapping("/matches/{id}/board/swap")
    public Map<String, Object> swapBoard(
            @PathVariable long id,
            @RequestHeader("Authorization") String token,
            @RequestBody SwapRequest request
    ) {
        return game.swapBoard(id, uid(token), request.from(), request.to());
    }

    // [FLOW-15.03] Lấy lịch sử riêng theo uid.
    @GetMapping("/matches/history")
    public List<Map<String, Object>> history(
            @RequestHeader("Authorization") String token
    ) {
        return game.history(uid(token));
    }

    // [FLOW-09.03] Xác thực và chuyển yêu cầu đọc trận.
    @GetMapping("/matches/{id}")
    public Map<String, Object> match(
            @PathVariable long id,
            @RequestHeader("Authorization") String token
    ) {
        return game.matchView(id, uid(token));
    }
}
