const WS_URL = import.meta.env.VITE_WS_URL || `${location.protocol === "https:" ? "wss" : "ws"}://${location.host}/ws/game`;
// [FLOW-07.05] Xác thực WebSocket rồi đăng ký phòng.
export function subscribeRoom(roomCode, { onRoom, onStarted, onClosed, onStatus, onError } = {}) {
  const token = sessionStorage.getItem("bingo_access_token");
  if (!token) { onError?.("Vui lòng đăng nhập lại."); onStatus?.("disconnected"); return () => {}; }
  onStatus?.("connecting");
  const socket = new WebSocket(WS_URL);
  let disposed = false;
  // onopen báo kênh đã mở. Chờ AUTH_OK rồi mới gửi mã phòng cần theo dõi.
  // [WS auth.1] Frontend gửi AUTH khi mở socket phòng.
  socket.onopen = () => socket.send(JSON.stringify({ type: "AUTH", payload: { token } }));
  socket.onmessage = (event) => {
    if (disposed) return;
    let message;
    try { message = JSON.parse(event.data); } catch { onError?.("Dữ liệu WebSocket không hợp lệ."); return; }
    const { type, payload = {} } = message;
    // [WS auth.4] Frontend phòng nhận AUTH_OK.
    if (type === "AUTH_OK") {
      // [WS subscribe_room.1] Frontend gửi mã phòng cần theo dõi.
      socket.send(JSON.stringify({ type: "SUBSCRIBE_ROOM", payload: { roomCode } }));
      onStatus?.("connected");
    // [WS room_updated.2] Frontend phòng nhận trạng thái phòng.
    } else if (type === "ROOM_UPDATED") {
      onRoom?.(payload.room || payload);
    // [WS game_started.2] Frontend phòng nhận mã trận vừa bắt đầu.
    } else if (type === "GAME_STARTED") {
      onStarted?.(payload);
    // [WS room_closed.2] Frontend phòng nhận thông báo đóng phòng.
    } else if (type === "ROOM_CLOSED") {
      onClosed?.();
    // [WS error.2] Frontend phòng nhận ERROR.
    } else if (type === "ERROR" || type === "AUTH_ERROR") {
      onError?.(payload.message || "Server xử lý thất bại.");
      if (type === "AUTH_ERROR") socket.close();
    }
  };
  socket.onerror = () => { if (!disposed) onError?.("Không thể kết nối WebSocket."); };
  socket.onclose = () => { if (!disposed) onStatus?.("disconnected"); };
  return () => { disposed = true; socket.close(); };
}
