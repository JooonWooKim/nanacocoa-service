package com.nanacocoa.server.support.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nanacocoa.server.support.entity.Inquiry;
import java.time.LocalDateTime;
import java.util.List;

public final class SupportResponses {
    private SupportResponses() {}
    public record Faq(String id, String question, String answer, String policyHref) {}
    public record FaqDraftView(long revision, String catalogRevision, String draftCatalogRevision,
                               List<Faq> items, List<Faq> published) {}
    public record Summary(Long id, String title, Inquiry.Status status, LocalDateTime createdAt,
                          @JsonInclude(JsonInclude.Include.NON_NULL) Inquiry.FollowUpStatus followUpStatus) {
        public static Summary from(Inquiry i) {
            return new Summary(i.getId(), i.getTitle(), i.getStatus(), i.getCreatedAt(), i.followUpStatus());
        }
    }
    public record Page(List<Summary> items, int page, boolean hasNext) {}
    public record FollowUp(String question, LocalDateTime askedAt, String reply, LocalDateTime repliedAt) {}
    public record Attachment(String mediaType, byte[] content) {}
    public record Detail(Long id, String title, String body, String orderId, Inquiry.Status status,
                         LocalDateTime createdAt, String replyBody, LocalDateTime repliedAt,
                         @JsonInclude(JsonInclude.Include.NON_NULL) FollowUp followUp,
                         @JsonInclude(JsonInclude.Include.NON_NULL) Boolean hasAttachment) {
        public static Detail from(Inquiry i, String orderId, boolean hasAttachment) {
            FollowUp followUp = i.getFollowUpQuestionAt() == null ? null : new FollowUp(i.getFollowUpQuestion(),
                    i.getFollowUpQuestionAt(), i.getFollowUpReply(), i.getFollowUpRepliedAt());
            return new Detail(i.getId(), i.getTitle(), i.getBody(), orderId, i.getStatus(),
                    i.getCreatedAt(), i.getReplyBody(), i.getRepliedAt(), followUp, hasAttachment ? true : null);
        }
    }
    public record Receipt(Detail inquiry, boolean replayed) {}
}
