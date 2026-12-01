import { apiRequest } from "./api";

// [FLOW-09.02] Gọi GET snapshot trận bằng ID.
export function getGameState(matchId) {
    return apiRequest(`/matches/${encodeURIComponent(matchId)}`);
}

// [FLOW-15.02] Gọi API lịch sử bằng Bearer.
export function getMatchHistory() {
    return apiRequest("/matches/history");
}

// [FLOW-10.03] Gửi cặp chỉ số đổi ô qua HTTP.
export function swapBoardPositions(matchId, from, to) {
    return apiRequest(`/matches/${encodeURIComponent(matchId)}/board/swap`, {
        method: "POST",
        body: { from, to },
    });
}
