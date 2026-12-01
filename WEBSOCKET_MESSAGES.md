# Thông điệp WebSocket

Ứng dụng sử dụng một endpoint WebSocket tại `/ws/game`. Mỗi frame có định dạng JSON sau.

```json
{
  "type": "TEN_THONG_DIEP",
  "payload": {}
}
```

Endpoint được đăng ký tại `bingo-arena-backend/src/main/java/com/bingo/arena/WebConfig.java`. Backend tiếp nhận frame trong `GameSocket.handleTextMessage()` và phát frame thông qua `GameSocket.send()`.

Các comment trong mã dùng quy ước `[WS <thông_điệp>.<thứ_tự>]`. Số thứ tự mô tả chiều đi của một luồng, ví dụ `auth.1` đến `auth.4`.

## Xác thực WebSocket

1. `[WS auth.1]` Frontend mở socket và gửi `AUTH` cùng `payload.token`.
2. `[WS auth.2]` Backend nhận `AUTH` và gọi `Auth.verify()`.
3. `[WS auth.3]` Backend gửi `AUTH_OK` cùng `payload.userId`.
4. `[WS auth.4]` Frontend nhận `AUTH_OK`, rồi bắt đầu đăng ký phòng hoặc trận đấu.

Vị trí mã nguồn

- Frontend phòng chờ tại `bingo-arena-fe/src/services/roomRealtime.js`
- Frontend trận đấu tại `bingo-arena-fe/src/services/gameRealtime.js`
- Backend tại `bingo-arena-backend/src/main/java/com/bingo/arena/GameSocket.java`

## Phòng chờ

| Thông điệp | Hướng | Payload | Trình tự |
| --- | --- | --- | --- |
| `SUBSCRIBE_ROOM` | Frontend → Backend | `roomCode` | `subscribe_room.1` gửi, `subscribe_room.2` nhận |
| `ROOM_UPDATED` | Backend → Frontend | `room` | `room_updated.1` gửi, `room_updated.2` nhận |
| `GAME_STARTED` | Backend → Frontend | `roomCode`, `matchId` | `game_started.1` gửi, `game_started.2` nhận |
| `ROOM_CLOSED` | Backend → Frontend | `roomCode` | `room_closed.1` gửi, `room_closed.2` nhận |

`ROOM_UPDATED` được gửi ngay sau khi đăng ký phòng và sau các thay đổi của phòng. Khi chủ phòng bắt đầu ván, `GAME_STARTED` cung cấp `matchId` để frontend chuyển sang theo dõi trận.

## Trận đấu

| Thông điệp | Hướng | Payload | Trình tự |
| --- | --- | --- | --- |
| `SUBSCRIBE_MATCH` | Frontend → Backend | `matchId` | `subscribe_match.1` gửi, `subscribe_match.2` nhận |
| `MATCH_STATE` | Backend → Frontend | `state` | `match_state.1` gửi, `match_state.2` nhận |
| `CALL_NUMBER` | Frontend → Backend | `matchId`, `number` | `call_number.1` gửi, `call_number.2` nhận |
| `GAME_FINISHED` | Backend → Frontend | `state` | `game_finished.1` gửi, `game_finished.2` nhận |
| `SWAP_BOARD` | Frontend → Backend | `matchId`, `from`, `to` | `swap_board.1` backend có hỗ trợ |

`MATCH_STATE` là snapshot riêng cho từng người chơi. `CALL_NUMBER` sẽ làm backend cập nhật trận và phát `MATCH_STATE`. Frontend hiện đổi vị trí các ô bảng bằng HTTP API, dù backend đã có nhánh nhận `SWAP_BOARD` qua WebSocket.

## Chat trong trận

| Thông điệp | Hướng | Payload | Trình tự |
| --- | --- | --- | --- |
| `CHAT_SEND` | Frontend → Backend | `matchId`, `messageType`, `content` | `chat_send.1` gửi, `chat_send.2` nhận và lưu |
| `CHAT_HISTORY` | Backend → Frontend | `messages` | `chat_history.1` gửi, `chat_history.2` nhận |
| `CHAT_MESSAGE` | Backend → Frontend | `message` | `chat_message.1` phát, `chat_message.2` nhận |
| `CHAT_ERROR` | Backend → Frontend | `message` | `chat_error.1` gửi, `chat_error.2` nhận |

Sau `SUBSCRIBE_MATCH`, backend gửi lịch sử bằng `CHAT_HISTORY`. Khi nhận `CHAT_SEND`, backend lưu tin và phát `CHAT_MESSAGE` đến mọi phiên đang theo dõi trận, gồm cả người gửi.

## Lỗi

| Thông điệp | Hướng | Payload | Trình tự |
| --- | --- | --- | --- |
| `ERROR` | Backend → Frontend | `message` | `error.1` gửi, `error.2` nhận |

`ERROR` được dùng cho frame không hợp lệ, lỗi xử lý nghiệp vụ, hoặc xác thực thất bại. Frontend cũng có nhánh nhận `AUTH_ERROR`, tuy nhiên `GameSocket` hiện trả `ERROR` cho lỗi xác thực.
