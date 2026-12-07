package com.instrument.portal.service;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import com.instrument.common.exception.ApiException;
import com.instrument.portal.domain.MessageQuery;
import com.instrument.portal.domain.MessageSubmission;
import com.instrument.portal.domain.VisitorMessage;
import com.instrument.portal.mapper.VisitorMessageMapper;
import com.instrument.portal.service.MessageGate.Reservation;

@Service
public class VisitorMessageService
{
    private static final Pattern PHONE = Pattern.compile("(?:1[3-9][0-9]{9}|0[1-9][0-9]{1,2}[1-9][0-9]{6,7})");

    private final VisitorMessageMapper messages;
    private final ProductService products;
    private final MessagePrivacy privacy;
    private final MessageGate gate;
    private final List<String> blockedWords;

    public VisitorMessageService(VisitorMessageMapper messages, ProductService products, MessagePrivacy privacy,
            MessageGate gate,
            @Value("${portal.messages.blocked-words:}") String blockedWords)
    {
        this.messages = messages;
        this.products = products;
        this.privacy = privacy;
        this.gate = gate;
        this.blockedWords = Arrays.stream(blockedWords.split(",")).map(VisitorMessageService::normalizeText)
            .filter(word -> !word.isEmpty()).toList();
    }

    public String ipKey(String ip)
    {
        return privacy.digest("message-ip", ip);
    }

    @Transactional
    public void submit(Submission input, String ip)
    {
        String guestName = input.guestName().trim();
        String original = input.content().trim();
        if (guestName.length() < 2 || original.length() < 10 || original.codePoints().noneMatch(Character::isLetterOrDigit))
        {
            throw new ApiException(400, "BAD_REQUEST", "请检查访客姓名与留言长度");
        }
        String normalized = normalizeText(original);
        if (blockedWords.stream().anyMatch(normalized::contains))
        {
            throw new ApiException(400, "CONTENT_REJECTED", "请修改留言内容");
        }
        String phone = normalizePhone(input.phone());
        String phoneKey = privacy.digest("message-phone", phone);
        // 先完成验证码与防刷预留，再查产品目录，避免未过验证码的请求触发数据库探测。
        // 后续校验失败回滚时由 afterCompletion 释放预留额度；验证码为一次性，前端出错后会刷新。
        Reservation reservation = gate.reserve(input.captchaId(), input.captchaCode(),
            privacy.digest("message-duplicate", phone + "\u0000" + normalized), ipKey(ip), phoneKey);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization()
        {
            @Override
            public void afterCompletion(int status)
            {
                if (status == STATUS_ROLLED_BACK)
                {
                    gate.release(reservation);
                }
            }
        });
        String productName = input.productName();
        if (input.productId() != null)
        {
            String catalogName = productName(input.productId());
            if (productName == null)
            {
                productName = catalogName;
            }
        }
        if (productName != null && productName.isBlank())
        {
            productName = null;
        }
        String masked = phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
        String sourcePage = input.productId() == null ? "/contact" : "/products/" + input.productId();
        messages.insert(new MessageSubmission(guestName, privacy.encrypt(phone), phoneKey, masked, input.company(),
            input.productId(), productName, sourcePage, ip, original));
    }

    private String productName(long id)
    {
        try
        {
            return products.publicDetail(id).product().name();
        }
        catch (ApiException error)
        {
            if (error.getStatus() != 404)
            {
                throw error;
            }
            throw new ApiException(404, "PRODUCT_NOT_FOUND", "所选产品不可用");
        }
    }

    public String phoneLookup(String phone)
    {
        return privacy.digest("message-phone", normalizePhone(phone));
    }

    public String revealPhone(VisitorMessage message)
    {
        return privacy.decrypt(message.phoneCiphertext());
    }

    @Transactional(readOnly = true)
    public Page list(MessageQuery query, int pageNum, int pageSize)
    {
        return new Page(messages.list(query, pageSize, (pageNum - 1L) * pageSize), messages.count(query));
    }

    public VisitorMessage detail(long id)
    {
        VisitorMessage row = messages.detail(id);
        if (row == null)
        {
            throw notFound();
        }
        return row;
    }

    public List<VisitorMessage> export(MessageQuery query)
    {
        return messages.list(query, null, 0);
    }

    @Transactional
    public int handle(List<Long> ids, Integer status, String remark, String operator)
    {
        if (status == null && remark == null)
        {
            throw new ApiException(400, "BAD_REQUEST", "请提供状态或处理备注");
        }
        List<Long> locked = lockMessages(ids);
        locked.forEach(id -> messages.handle(id, status, remark, operator));
        return locked.size();
    }

    @Transactional
    public int delete(List<Long> ids, String operator)
    {
        List<Long> locked = lockMessages(ids);
        locked.forEach(id -> messages.delete(id, operator));
        return locked.size();
    }

    private List<Long> lockMessages(List<Long> ids)
    {
        List<Long> sorted = ids.stream().sorted().toList();
        for (long id : sorted)
        {
            if (messages.lockMessage(id) == null)
            {
                throw notFound();
            }
        }
        return sorted;
    }

    private String normalizePhone(String raw)
    {
        String normalized = Normalizer.normalize(raw, Normalizer.Form.NFKC).replaceAll("[\\s()\\-]", "");
        if (normalized.startsWith("+86"))
        {
            normalized = normalized.substring(3);
        }
        if (!PHONE.matcher(normalized).matches())
        {
            throw new ApiException(400, "BAD_REQUEST", "请输入有效的手机号或座机号码",
                Map.of("fields", Map.of("phone", "请输入有效的手机号或座机号码")));
        }
        return normalized;
    }

    private static String normalizeText(String text)
    {
        return Normalizer.normalize(text, Normalizer.Form.NFKC).replaceAll("(?U)\\s+", " ").strip()
            .toLowerCase(Locale.ROOT);
    }

    private ApiException notFound()
    {
        return new ApiException(404, "NOT_FOUND", "留言不存在");
    }

    public record Page(List<VisitorMessage> rows, long total)
    {
    }

    public record Submission(String guestName, String phone, String company, Long productId, String productName,
        String content, String captchaId, String captchaCode)
    {
    }
}
