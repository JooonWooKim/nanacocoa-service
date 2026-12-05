package com.nanacocoa.server.support.dto.reqeust;

import com.nanacocoa.server.support.dto.response.SupportResponses.Faq;
import java.util.List;

public final class SupportRequests {
    private SupportRequests() {}
    public record Create(String title, String body, String orderId) {}
    public record Reply(String body) {}
    public record SaveFaqDraft(Long revision, String catalogRevision, List<Faq> items) {}
}
