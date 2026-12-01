package com.bingo.arena;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class GameSocket extends TextWebSocketHandler {
    private final Auth auth;
    private final ObjectMapper json;
    private final ChatService chat;
    private final org.springframework.beans.factory.ObjectProvider<GameService> gameProvider;
    private final Map<String, Client> clients = new ConcurrentHashMap<>();

    record Client(WebSocketSession session, long uid, String room, Long match) {
    }

    public GameSocket(Auth auth, ObjectMapper json,
            org.springframework.beans.factory.ObjectProvider<GameService> gameProvider, ChatService chat) {
        this.auth = auth;
        this.json = json;
        this.gameProvider = gameProvider;
        this.chat = chat;
    }

    private GameService game() {
        return gameProvider.getObject();
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession s) {
        // HTTP Upgrade chỉ mở kênh. Phiên mang uid = 0 cho đến khi lệnh AUTH thành công.
        clients.put(s.getId(), new Client(s, 0, null, null));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession s, CloseStatus status) {
        clients.remove(s.getId());
    }

    private void send(WebSocketSession s, String type, Object payload) {
        try {
            // Tuần tự hóa thao tác ghi khi nhiều luồng cùng phát sự kiện cho một phiên.
            synchronized (s) {
                if (s.isOpen()) {
                    s.sendMessage(new TextMessage(json.writeValueAsString(Map.of("type", type, "payload", payload))));
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void error(WebSocketSession s, String type, String message) {
        send(s, type, Map.of("message", message));
    }

    @Override
    protected void handleTextMessage(WebSocketSession s, TextMessage msg) {
        try {
            JsonNode m = json.readTree(msg.getPayload());
            String type = m.path("type").asText();
            JsonNode p = m.path("payload");
            Client c = clients.get(s.getId());
            if (c == null)
                return;
            // [FLOW-07.06] Xác thực phiên WebSocket bằng token.
            // [WS auth.2] Backend nhận AUTH và gọi Auth.verify().
            if ("AUTH".equals(type)) {
                long uid = auth.verify(p.path("token").asText());
                clients.put(s.getId(), new Client(s, uid, null, null));
                // [WS auth.3] Backend gửi AUTH_OK kèm userId.
                send(s, "AUTH_OK", Map.of("userId", uid));
                return;
            }
            if (c.uid() == 0)
                throw new ApiError(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Bạn chưa xác thực.");
            // Mỗi phiên theo dõi một phòng hoặc một trận. Đăng ký mới thay thế đăng ký cũ.
            switch (type) {
                // [FLOW-07.07] Gắn phiên đã xác thực với mã phòng.
                // [WS subscribe_room.2] Backend nhận yêu cầu theo dõi phòng.
                case "SUBSCRIBE_ROOM" -> {
                    String code = p.path("roomCode").asText().toUpperCase(Locale.ROOT);
                    var room = game().getRoom(code, c.uid());
                    clients.put(s.getId(), new Client(s, c.uid(), code, null));
                    // [WS room_updated.1] Backend gửi trạng thái phòng khi đăng ký.
                    send(s, "ROOM_UPDATED", Map.of("room", room));
                }
                // [FLOW-09.06] Đăng ký trận và gửi snapshot cùng lịch sử chat.
                // [WS subscribe_match.2] Backend nhận yêu cầu theo dõi trận.
                case "SUBSCRIBE_MATCH" -> {
                    long mid = p.path("matchId").asLong();
                    var state = game().matchView(mid, c.uid());
                    clients.put(s.getId(), new Client(s, c.uid(), null, mid));
                    // [WS match_state.1] Backend gửi trạng thái trận khi đăng ký.
                    send(s, "MATCH_STATE", Map.of("state", state));
                    // Tải lịch sử chat riêng để một lỗi chat không làm mất trạng thái trận đã gửi.
                    try {
                        // [WS chat_history.1] Backend gửi lịch sử chat.
                        send(s, "CHAT_HISTORY", Map.of("messages", chat.history(mid, c.uid())));
                    } catch (Exception e) {
                        // [WS chat_error.1] Backend báo lỗi tải lịch sử chat.
                        error(s, "CHAT_ERROR", "Chat tạm thời chưa sẵn sàng. Vui lòng kết nối lại sau.");
                    }
                }
                // [FLOW-12.04] Lưu tin rồi broadcast đến các phiên cùng trận.
                // [WS chat_send.2] Backend nhận và lưu tin nhắn.
                case "CHAT_SEND" -> {
                    try {
                        long mid = p.path("matchId").asLong();
                        if (c.match() == null || c.match() != mid)
                            throw new ApiError(HttpStatus.FORBIDDEN, "FORBIDDEN", "Chưa theo dõi trận này.");
                        var message = chat.post(mid, c.uid(), p.path("messageType").asText(), p.path("content").asText());
                        // Phát tin đã lưu cho mọi phiên theo dõi trận, kể cả phiên của người gửi.
                        // [WS chat_message.1] Backend phát tin mới cho các phiên theo dõi trận.
                        for (Client receiver : clients.values())
                            if (receiver.match() != null && receiver.match() == mid)
                                send(receiver.session(), "CHAT_MESSAGE", Map.of("message", message));
                    } catch (ApiError e) {
                        // [WS chat_error.1] Backend báo lỗi từ nghiệp vụ gửi chat.
                        error(s, "CHAT_ERROR", e.getMessage());
                    } catch (Exception e) {
                        // [WS chat_error.1] Backend báo lỗi xử lý khi gửi chat.
                        error(s, "CHAT_ERROR", "Không gửi được tin nhắn. Vui lòng thử lại.");
                    }
                }
                // [FLOW-10.05] Hỗ trợ đổi ô qua WebSocket cho phiên đúng trận.
                // [WS swap_board.1] Backend hỗ trợ nhận qua WebSocket. Frontend hiện đổi ô qua HTTP.
                case "SWAP_BOARD" -> {
                    long mid = p.path("matchId").asLong();
                    if (c.match() == null || c.match() != mid)
                        throw new ApiError(HttpStatus.FORBIDDEN, "FORBIDDEN", "Chưa theo dõi trận này.");
                    game().swapBoard(mid, c.uid(), p.path("from").asInt(-1), p.path("to").asInt(-1));
                }
                // [FLOW-11.04] Kiểm phiên theo dõi đúng trận trước khi gọi số.
                // [WS call_number.2] Backend nhận yêu cầu gọi số.
                case "CALL_NUMBER" -> {
                    long mid = p.path("matchId").asLong();
                    if (c.match() == null || c.match() != mid)
                        throw new ApiError(HttpStatus.FORBIDDEN, "FORBIDDEN", "Chưa theo dõi trận này.");
                    game().call(mid, c.uid(), p.path("number").asInt(-1));
                }
                // [WS error.1] Backend báo loại thông điệp không hợp lệ.
                default -> error(s, "ERROR", "Loại thông điệp không hợp lệ.");
            }
        } catch (ApiError e) {
            // [WS error.1] Backend trả lỗi nghiệp vụ, gồm lỗi xác thực.
            error(s, "ERROR", e.getMessage());
        } catch (Exception e) {
            // [WS error.1] Backend báo lỗi đọc hoặc xử lý thông điệp.
            error(s, "ERROR", "Thông điệp không hợp lệ hoặc xử lý thất bại.");
        }
    }

    // [FLOW-07.08] Phát phòng mới cho các phiên theo dõi.
    // [WS room_updated.1] Backend phát trạng thái phòng khi có thay đổi.
    public void publishRoom(String code) {
        for (Client c : clients.values())
            if (code.equalsIgnoreCase(c.room()))
                try {
                    send(c.session(), "ROOM_UPDATED", Map.of("room", game().getRoom(code, c.uid())));
                } catch (Exception ignored) {
                }
    }

    // [WS room_closed.1] Backend phát thông báo đóng phòng.
    public void publishRoomClosed(String code) {
        for (Client c : clients.values())
            if (code.equalsIgnoreCase(c.room()))
                send(c.session(), "ROOM_CLOSED", Map.of("roomCode", code));
    }

    // [FLOW-08.06] Báo mã trận đến các phiên phòng chờ.
    // [WS game_started.1] Backend phát mã trận cho các phiên theo dõi phòng.
    public void publishGameStarted(String code, long mid) {
        for (Client c : clients.values())
            if (code.equalsIgnoreCase(c.room()))
                send(c.session(), "GAME_STARTED", Map.of("roomCode", code, "matchId", mid));
    }

    // Tạo snapshot theo từng uid để mỗi người chỉ nhận bảng của chính mình.
    // [FLOW-10.08] Đẩy snapshot cá nhân đến các phiên trong trận.
    // [WS match_state.1] Backend phát trạng thái trận khi có thay đổi.
    public void publishMatch(long mid) {
        for (Client c : clients.values())
            if (c.match() != null && c.match() == mid)
                try {
                    send(c.session(), "MATCH_STATE", Map.of("state", game().matchView(mid, c.uid())));
                } catch (Exception ignored) {
                }
    }

    // [FLOW-14.01] Đẩy kết quả riêng cho từng phiên trận.
    // [WS game_finished.1] Backend phát kết quả trận.
    public void publishFinished(long mid) {
        for (Client c : clients.values())
            if (c.match() != null && c.match() == mid)
                try {
                    send(c.session(), "GAME_FINISHED", Map.of("state", game().matchView(mid, c.uid())));
                } catch (Exception ignored) {
                }
    }
}
