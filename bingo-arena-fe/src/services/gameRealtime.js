import { getGameState } from "./gameService";
const WS_URL = import.meta.env.VITE_WS_URL || `${location.protocol === "https:" ? "wss" : "ws"}://${location.host}/ws/game`;
// [FLOW-09.05] Mở WebSocket để theo dõi trận.
export function subscribeGame(matchId, { onState, onStatus, onError, onChatMessage, onChatHistory, onChatError } = {}) {
  const token = sessionStorage.getItem("bingo_access_token");
  if (!token) {
    onError?.("Vui lòng đăng nhập lại."); onStatus?.("disconnected");
    return { sendNumber: async () => { throw new Error("Vui lòng đăng nhập lại."); }, unsubscribe: () => {} };
  }
  onStatus?.("connecting");
  const socket = new WebSocket(WS_URL);
  let disposed = false, subscribed = false;
  // [WS auth.1] Frontend gửi AUTH khi mở socket trận.
  socket.onopen = () => socket.send(JSON.stringify({ type: "AUTH", payload: { token } }));
  socket.onmessage = async (event) => {
    if (disposed) return;
    let message;
    try { message = JSON.parse(event.data); } catch { onError?.("Dữ liệu WebSocket không hợp lệ."); return; }
    const { type, payload = {} } = message;
    // [WS auth.4] Frontend trận nhận AUTH_OK.
    if (type === "AUTH_OK") {
      // [WS subscribe_match.1] Frontend gửi mã trận cần theo dõi.
      socket.send(JSON.stringify({ type: "SUBSCRIBE_MATCH", payload: { matchId: Number(matchId) } }));
    // [WS match_state.2] Frontend trận nhận trạng thái trận.
    } else if (type === "MATCH_STATE") {
      // MATCH_STATE đầu tiên xác nhận server đã chấp nhận theo dõi trận.
      subscribed = true; onStatus?.("connected"); onState?.(payload.state || payload);
    // [WS game_finished.2] Frontend trận nhận kết quả.
    } else if (type === "GAME_FINISHED") {
      if (payload.state) onState?.(payload.state);
      else try { onState?.(await getGameState(matchId)); } catch (e) { onError?.(e.message); }
    // [WS chat_message.2] Frontend trận nhận tin nhắn mới.
    } else if (type === "CHAT_MESSAGE") {
      onChatMessage?.(payload.message);
    // [WS chat_history.2] Frontend trận nhận lịch sử chat.
    } else if (type === "CHAT_HISTORY") {
      onChatHistory?.(payload.messages || []);
    // [WS chat_error.2] Frontend trận nhận lỗi chat.
    } else if (type === "CHAT_ERROR") {
      onChatError?.(payload.message || "Không gửi được tin nhắn.");
    // [WS error.2] Frontend trận nhận ERROR.
    } else if (type === "ERROR" || type === "AUTH_ERROR") {
      onError?.(payload.message || "Server xử lý thất bại.");
      if (type === "AUTH_ERROR") socket.close();
    }
  };
  socket.onerror = () => { if (!disposed) onError?.("Không thể kết nối WebSocket."); };
  socket.onclose = () => { subscribed = false; if (!disposed) onStatus?.("disconnected"); };
  return {
    // [FLOW-12.03] Gửi CHAT_SEND qua socket trận.
    sendChat: (messageType, content) => {
      if (socket.readyState !== WebSocket.OPEN || !subscribed) throw new Error("Chat đang mất kết nối. Hãy kết nối lại.");
      // [WS chat_send.1] Frontend gửi nội dung chat hoặc mã sticker.
      socket.send(JSON.stringify({ type: "CHAT_SEND", payload: { matchId: Number(matchId), messageType, content } }));
    },
    // [FLOW-11.03] Gửi frame CALL_NUMBER khi socket đã sẵn sàng.
    sendNumber: async (number) => {
      if (socket.readyState !== WebSocket.OPEN || !subscribed) throw new Error("Chưa kết nối trận đấu.");
      // [WS call_number.1] Frontend gửi số người chơi đã chọn.
      socket.send(JSON.stringify({ type: "CALL_NUMBER", payload: { matchId: Number(matchId), number } }));
      return null;
    },
    unsubscribe: () => { disposed = true; socket.close(); },
  };
}
