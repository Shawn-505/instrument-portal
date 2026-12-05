package com.instrument.portal.service;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import com.instrument.common.annotation.DataScope;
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
    private final long departmentId;
    private final String privacyVersion;
    private final List<String> blockedWords;

    public VisitorMessageService(VisitorMessageMapper messages, ProductService products, MessagePrivacy privacy,
            MessageGate gate, @Value("${portal.messages.department-id:0}") long departmentId,
            @Value("${portal.messages.privacy-version:2026-11-v1}") String privacyVersion,
            @Value("${portal.messages.blocked-words:}") String blockedWords)
    {
        this.messages = messages;
        this.products = products;
        this.privacy = privacy;
        this.gate = gate;
        this.departmentId = departmentId;
        this.privacyVersion = privacyVersion;
        this.blockedWords = Arrays.stream(blockedWords.split(",")).map(VisitorMessageService::normalizeText)
            .filter(word -> !word.isEmpty()).toList();
    }

    public String privacyVersion()
    {
        return privacyVersion;
    }

    public String ipKey(String ip)
    {
        return privacy.digest("message-ip", ip);
    }

    @Transactional
    public void submit(Submission input, String ip)
    {
        if (!privacyVersion.equals(input.privacyVersion()))
        {
            throw new ApiException(400, "PRIVACY_VERSION_CHANGED", "隐私说明已更新，请重新确认");
        }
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
        if (departmentId <= 0 || !messages.validDepartment(departmentId))
        {
            throw new ApiException(503, "TEMPORARILY_UNAVAILABLE", "留言服务暂时不可用");
        }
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
        String masked = phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
        String sourcePage = input.productId() == null ? "/contact" : "/products/" + input.productId();
        messages.insert(new MessageSubmission(guestName, privacy.encrypt(phone), phoneKey, masked, input.company(),
            input.productId(), productName, sourcePage,
            ip, original, privacyVersion, departmentId));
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

    @DataScope(deptAlias = "m")
    @Transactional(readOnly = true)
    public Page list(MessageQuery query, int pageNum, int pageSize)
    {
        return new Page(messages.list(query, pageSize, (pageNum - 1L) * pageSize), messages.count(query));
    }

    @DataScope(deptAlias = "m")
    public VisitorMessage detail(MessageQuery query, long id)
    {
        VisitorMessage row = messages.detail(query, id);
        if (row == null)
        {
            throw notFound();
        }
        return row;
    }

    @DataScope(deptAlias = "m")
    public List<VisitorMessage> export(MessageQuery query)
    {
        return messages.list(query, null, 0);
    }

    @DataScope(deptAlias = "m")
    @Transactional
    public int handle(MessageQuery query, List<VersionedId> ids, Integer status, String remark, String operator)
    {
        if (status == null && remark == null)
        {
            throw new ApiException(400, "BAD_REQUEST", "请提供状态或处理备注");
        }
        List<VersionedId> sorted = ids.stream().sorted(Comparator.comparingLong(VersionedId::id)).toList();
        for (VersionedId item : sorted)
        {
            long current = lockVersion(query, item.id());
            if (current != item.version())
            {
                throw stale(current);
            }
        }
        for (VersionedId item : sorted)
        {
            if (messages.handle(item.id(), item.version(), status, remark, operator) != 1)
            {
                throw stale(item.version());
            }
        }
        return sorted.size();
    }

    @DataScope(deptAlias = "m")
    @Transactional
    public int delete(MessageQuery query, List<Long> ids, String operator)
    {
        List<Long> sorted = ids.stream().sorted().toList();
        sorted.forEach(id -> lockVersion(query, id));
        sorted.forEach(id -> messages.delete(id, operator));
        return sorted.size();
    }

    private long lockVersion(MessageQuery query, long id)
    {
        Long version = messages.lockVersion(query, id);
        if (version == null)
        {
            throw notFound();
        }
        return version;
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

    private ApiException stale(long current)
    {
        return new ApiException(409, "STALE_VERSION", "记录已更新，请重新读取", Map.of("currentVersion", current));
    }

    public record Page(List<VisitorMessage> rows, long total)
    {
    }

    public record VersionedId(long id, long version)
    {
    }

    public record Submission(String guestName, String phone, String company, Long productId, String productName,
        String content, String captchaId, String captchaCode, String privacyVersion)
    {
    }
}
