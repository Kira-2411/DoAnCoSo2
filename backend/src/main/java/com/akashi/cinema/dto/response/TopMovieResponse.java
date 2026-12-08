package com.akashi.cinema.dto.response;

public record TopMovieResponse(
        Integer movieId,
        String title,
        String posterUrl,
        Long ticketCount,
        Long bookingCount,
        Long ticketRevenue
) {
}
