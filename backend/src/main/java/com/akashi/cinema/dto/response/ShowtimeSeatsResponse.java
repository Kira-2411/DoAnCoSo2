package com.akashi.cinema.dto.response;

import java.util.List;

public class ShowtimeSeatsResponse {

    private Integer showId;
    private Integer roomId;
    private String roomName;
    private List<ShowtimeSeatItemResponse> seats;

    public ShowtimeSeatsResponse() {
    }

    public ShowtimeSeatsResponse(Integer showId, Integer roomId, String roomName, List<ShowtimeSeatItemResponse> seats) {
        this.showId = showId;
        this.roomId = roomId;
        this.roomName = roomName;
        this.seats = seats;
    }

    public Integer getShowId() {
        return showId;
    }

    public void setShowId(Integer showId) {
        this.showId = showId;
    }

    public Integer getRoomId() {
        return roomId;
    }

    public void setRoomId(Integer roomId) {
        this.roomId = roomId;
    }

    public String getRoomName() {
        return roomName;
    }

    public void setRoomName(String roomName) {
        this.roomName = roomName;
    }

    public List<ShowtimeSeatItemResponse> getSeats() {
        return seats;
    }

    public void setSeats(List<ShowtimeSeatItemResponse> seats) {
        this.seats = seats;
    }
}
