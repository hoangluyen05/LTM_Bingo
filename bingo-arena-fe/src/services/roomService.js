
import { apiRequest } from "./api";

const ROOM_KEY = "bingo_current_room";

export function getCachedRoom() {
    try {
        const room = JSON.parse(
            sessionStorage.getItem(ROOM_KEY) || "null"
        );

        const user = JSON.parse(
            sessionStorage.getItem("bingo_user") || "null"
        );

        if (!room || !user) {
            return null;
        }

        return room.host?.id === user.id ||
            room.guest?.id === user.id
            ? room
            : null;
    } catch {
        return null;
    }
}

export function clearCachedRoom() {
    sessionStorage.removeItem(ROOM_KEY);
}

export function cacheRoom(room) {
    sessionStorage.setItem(
        ROOM_KEY,
        JSON.stringify(room)
    );
}

// [FLOW-04.02] Gửi cỡ bảng qua query string.
export async function createRoom(boardSize = 5) {
    const room = await apiRequest(`/rooms?boardSize=${boardSize}`, {
        method: "POST",
    });

    cacheRoom(room);
    return room;
}

// [FLOW-06.02] Chuẩn hóa mã và gửi yêu cầu tham gia.
export async function joinRoom(roomCode) {
    const code = String(roomCode || "")
        .trim()
        .toUpperCase();

    if (!/^BG-[0-9]{4}$/.test(code)) {
        throw new Error(
            "Mã phòng phải có dạng BG-1234."
        );
    }

    const room = await apiRequest(
        `/rooms/${encodeURIComponent(code)}/join`,
        { method: "POST" }
    );

    cacheRoom(room);
    return room;
}

// [FLOW-07.02] Gửi GET lấy phòng theo mã.
export async function getRoomState(roomCode) {
    const code = String(roomCode || "")
        .trim()
        .toUpperCase();

    const room = await apiRequest(
        `/rooms/${encodeURIComponent(code)}`
    );

    cacheRoom(room);
    return room;
}

// [FLOW-08.02] Gửi POST bắt đầu trận theo mã phòng.
export async function startGame(roomCode) {
    const code = String(roomCode || "")
        .trim()
        .toUpperCase();

    const room = await apiRequest(
        `/rooms/${encodeURIComponent(code)}/start`,
        { method: "POST" }
    );

    cacheRoom(room);
    return room;
}

// [FLOW-13.04] POST rời một phòng theo mã.
export async function leaveRoom(roomCode) {
    const code = String(roomCode || "")
        .trim()
        .toUpperCase();

    await apiRequest(
        `/rooms/${encodeURIComponent(code)}/leave`,
        { method: "POST" }
    );

    clearCachedRoom();
}

// Rời tất cả phòng đang hoạt động của tài khoản.
// Không phụ thuộc vào mã phòng lưu trên trình duyệt.
// [FLOW-13.05] POST rời các phòng hoạt động của tài khoản.
export async function leaveCurrentRoom() {
    await apiRequest("/rooms/leave-current", {
        method: "POST",
    });

    clearCachedRoom();
}
