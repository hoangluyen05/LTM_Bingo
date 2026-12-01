
package com.bingo.arena;

import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final Auth auth;

    public AuthController(Auth auth) {
        this.auth = auth;
    }

    // Đăng ký chỉ cần username và password
    record Register(
        String username,
        String password
    ) {}

    // Đăng nhập
    record Login(
        String username,
        String password
    ) {}

    // @RequestBody ánh xạ JSON thành record. Spring chuyển Map kết quả thành JSON.
    // [FLOW-02.03] Nhận JSON đăng ký.
    @PostMapping("/register")
    public Map<String, String> register(
            @RequestBody Register request) {

        auth.register(
            request.username(),
            request.password()
        );

        return Map.of(
            "message", "Đăng ký thành công!"
        );
    }

    // [FLOW-03.03] Chuyển thông tin đăng nhập cho Auth.
    @PostMapping("/login")
    public Map<String, Object> login(
            @RequestBody Login request) {

        return auth.login(
            request.username(),
            request.password()
        );
    }
}
