package com.akashi.cinema.service;

import com.akashi.cinema.exception.AppException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;
    private final String fromEmail;
    private final String mailScriptUrl;
    private final String mailScriptSecret;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public EmailService(JavaMailSender mailSender,
                        @Value("${spring.mail.username:}") String fromEmail,
                        @Value("${akashi.mail-script.url:}") String mailScriptUrl,
                        @Value("${akashi.mail-script.secret:}") String mailScriptSecret) {
        this.mailSender = mailSender;
        this.fromEmail = fromEmail;
        this.mailScriptUrl = mailScriptUrl != null ? mailScriptUrl.trim() : "";
        this.mailScriptSecret = mailScriptSecret != null ? mailScriptSecret.trim() : "";
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.objectMapper = new ObjectMapper();
    }

    public void sendRegistrationOtp(String toEmail, String otpCode, int expiryMinutes) {
        try {
            String subject = "Mã xác thực đăng ký tài khoản - Akashi Cinema";
            String body = "Chào bạn,\n\n"
                    + "Mã xác thực (OTP) đăng ký tài khoản Akashi Cinema của bạn là: " + otpCode + "\n"
                    + "Mã này có hiệu lực trong vòng " + expiryMinutes + " phút.\n"
                    + "Vui lòng không chia sẻ mã này với bất kỳ ai.\n\n"
                    + "Trân trọng,\n"
                    + "Đội ngũ Akashi Cinema";
            sendPlainTextEmail(toEmail, subject, body);
        } catch (Exception ex) {
            log.error("Failed to send OTP email to recipient: {}", maskEmail(toEmail), ex);
            throw new AppException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_SEND_FAILED", "Không gửi được email, vui lòng thử lại sau");
        }
    }

    @Async
    public void sendPasswordResetOtp(String toEmail, String otpCode, int expiryMinutes) {
        try {
            String subject = "Mã đặt lại mật khẩu Akashi Cinema";
            String body = "Chào bạn,\n\n"
                    + "Mã xác thực (OTP) đặt lại mật khẩu Akashi Cinema của bạn là: " + otpCode + "\n"
                    + "Mã này có hiệu lực trong vòng " + expiryMinutes + " phút.\n"
                    + "Vui lòng không chia sẻ mã này với bất kỳ ai.\n\n"
                    + "Trân trọng,\n"
                    + "Đội ngũ Akashi Cinema";
            sendPlainTextEmail(toEmail, subject, body);
        } catch (Exception ex) {
            log.error("Failed to send password reset OTP email to recipient: {}", maskEmail(toEmail), ex);
        }
    }

    @Async
    public void sendBookingTicketEmail(String toEmail, String bookingCode, String movieTitle,
                                       String roomName, String showtimeFormatted, String seatsText,
                                       long totalPrice) {
        if (toEmail == null || toEmail.isBlank()) {
            return;
        }
        try {
            String subject = "Vé điện tử Akashi Cinema - Mã đơn " + bookingCode;
            String body = "Chào bạn,\n\n"
                    + "Cảm ơn bạn đã đặt vé tại Akashi Cinema! Đơn hàng của bạn đã được thanh toán thành công.\n\n"
                    + "THÔNG TIN VÉ ĐIỆN TỬ:\n"
                    + "- Mã đặt vé: " + bookingCode + "\n"
                    + "- Phim: " + movieTitle + "\n"
                    + "- Suất chiếu: " + showtimeFormatted + "\n"
                    + "- Phòng chiếu: " + roomName + "\n"
                    + "- Ghế ngồi: " + seatsText + "\n"
                    + "- Tổng thanh toán: " + String.format("%,d", totalPrice) + " đ\n\n"
                    + "Vui lòng xuất trình mã đặt vé " + bookingCode + " tại quầy soát vé trước giờ chiếu.\n\n"
                    + "Chúc bạn có buổi xem phim thật vui vẻ!\n"
                    + "Đội ngũ Akashi Cinema";
            sendPlainTextEmail(toEmail, subject, body);
        } catch (Exception ex) {
            log.error("Failed to send booking ticket email for code={} to={}", bookingCode, maskEmail(toEmail), ex);
        }
    }

    private void sendPlainTextEmail(String toEmail, String subject, String textContent) throws Exception {
        if (!mailScriptUrl.isEmpty()) {
            sendViaMailScript(toEmail, subject, textContent);
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        if (fromEmail != null && !fromEmail.isBlank()) {
            message.setFrom(fromEmail);
        }
        message.setTo(toEmail);
        message.setSubject(subject);
        message.setText(textContent);
        mailSender.send(message);
    }

    private void sendViaMailScript(String toEmail, String subject, String textContent) throws Exception {
        Map<String, Object> payload = Map.of(
                "secret", mailScriptSecret,
                "to", toEmail,
                "subject", subject,
                "body", textContent
        );

        String jsonBody = objectMapper.writeValueAsString(payload);
        HttpRequest request = HttpRequest.newBuilder(URI.create(mailScriptUrl))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        int statusCode = response.statusCode();
        if (statusCode < 200 || statusCode >= 300) {
            throw new IllegalStateException("Mail script returned HTTP " + statusCode + " for recipient " + maskEmail(toEmail));
        }

        String responseBody = response.body();
        if (responseBody != null && !responseBody.isBlank()) {
            JsonNode json = objectMapper.readTree(responseBody);
            if (json.has("ok") && !json.get("ok").asBoolean(false)) {
                throw new IllegalStateException("Mail script rejected request for recipient " + maskEmail(toEmail));
            }
        }
    }

    private String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        int atIdx = email.indexOf('@');
        if (atIdx <= 1) return "*@" + email.substring(atIdx + 1);
        return email.charAt(0) + "***" + email.substring(atIdx);
    }
}
