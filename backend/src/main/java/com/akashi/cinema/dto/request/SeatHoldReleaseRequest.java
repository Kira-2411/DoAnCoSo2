package com.akashi.cinema.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public class SeatHoldReleaseRequest {

    @NotNull(message = "Suất chiếu không được để trống")
    private Integer showId;

    @NotBlank(message = "holderToken không được để trống")
    @Size(max = 64, message = "holderToken không hợp lệ")
    private String holderToken;

    private List<Integer> seatIds;

    public SeatHoldReleaseRequest() {
    }

    public SeatHoldReleaseRequest(Integer showId, String holderToken, List<Integer> seatIds) {
        this.showId = showId;
        this.holderToken = holderToken;
        this.seatIds = seatIds;
    }

    public Integer getShowId() {
        return showId;
    }

    public void setShowId(Integer showId) {
        this.showId = showId;
    }

    public String getHolderToken() {
        return holderToken;
    }

    public void setHolderToken(String holderToken) {
        this.holderToken = holderToken;
    }

    public List<Integer> getSeatIds() {
        return seatIds;
    }

    public void setSeatIds(List<Integer> seatIds) {
        this.seatIds = seatIds;
    }
}
