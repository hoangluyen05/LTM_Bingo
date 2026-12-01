
import { apiRequest } from "./api";

// API đăng nhập
// [FLOW-03.02] Gửi thông tin đăng nhập dạng JSON.
export function login(data) {
  return apiRequest("/auth/login", {
    method: "POST",
    body: {
      username: data.username.trim(),
      password: data.password,
    },
  });
}

// API đăng ký
// [FLOW-02.02] Gửi username và password đăng ký qua REST.
export function register(data) {
  return apiRequest("/auth/register", {
    method: "POST",
    body: {
      username: data.username.trim(),
      password: data.password,
    },
  });
}
