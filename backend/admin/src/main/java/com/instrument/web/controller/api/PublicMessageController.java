package com.instrument.web.controller.api;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.google.code.kaptcha.Producer;
import com.instrument.common.core.domain.ApiResponse;
import com.instrument.common.utils.ApiIds;
import com.instrument.portal.service.MessageGate;
import com.instrument.portal.service.VisitorMessageService;

@RestController
@RequestMapping("/api/public/messages")
public class PublicMessageController
{
    private final VisitorMessageService messages;
    private final MessageGate gate;
    private final Producer captcha;
    private final int captchaRequestsPerMinute;

    public PublicMessageController(VisitorMessageService messages, MessageGate gate,
        @Qualifier("captchaProducer") Producer captcha,
        @Value("${portal.messages.captcha-per-minute:30}") int captchaRequestsPerMinute)
    {
        this.messages = messages;
        this.gate = gate;
        this.captcha = captcha;
        this.captchaRequestsPerMinute = captchaRequestsPerMinute;
    }

    @ModelAttribute
    void disableCaching(HttpServletResponse response)
    {
        response.setHeader("Cache-Control", "no-store");
    }

    @GetMapping("/captcha")
    public ApiResponse<Challenge> captcha(HttpServletRequest request) throws IOException
    {
        gate.limitCaptcha(messages.ipKey(request.getRemoteAddr()), captchaRequestsPerMinute);
        String id = UUID.randomUUID().toString();
        String answer = captcha.createText();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(captcha.createImage(answer), "png", bytes);
        gate.challenge(id, answer);
        return ApiResponse.ok(new Challenge(id, "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes.toByteArray()),
            MessageGate.CAPTCHA_SECONDS, messages.privacyVersion()));
    }

    @PostMapping
    public ApiResponse<Map<String, Object>> submit(@Valid @RequestBody Submission body, HttpServletRequest request)
    {
        Long product = body.productId() == null ? null : ApiIds.parse(body.productId());
        messages.submit(new VisitorMessageService.Submission(body.guestName(), body.phone(), body.company(),
            product, body.productName(), body.content(), body.captchaId(), body.captchaCode(), body.privacyVersion()),
            request.getRemoteAddr());
        return ApiResponse.ok();
    }

    public record Challenge(String captchaId, String imageDataUrl, int expiresIn, String privacyVersion)
    {
    }

    public record Submission(@NotBlank @Size(min = 2, max = 20) String guestName, @NotBlank @Size(max = 20) String phone,
        @Size(max = 50) String company, String productId, @Size(max = 100) String productName,
        @NotBlank @Size(min = 10, max = 500) String content, @NotBlank @Size(max = 100) String captchaId,
        @NotBlank @Size(max = 16) String captchaCode, @NotNull @AssertTrue Boolean privacyAccepted,
        @NotBlank @Size(max = 50) String privacyVersion)
    {
    }
}
