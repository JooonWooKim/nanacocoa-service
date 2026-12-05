package com.nanacocoa.server.support.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nanacocoa.server.common.exception.NanacocoaException;
import com.nanacocoa.server.common.userdetails.UserDetailsImpl;
import com.nanacocoa.server.member.repository.MemberRepository;
import com.nanacocoa.server.support.dto.reqeust.SupportRequests.SaveFaqDraft;
import com.nanacocoa.server.support.dto.response.SupportResponses.Faq;
import com.nanacocoa.server.support.dto.response.SupportResponses.FaqDraftView;
import com.nanacocoa.server.support.entity.FaqDraft;
import com.nanacocoa.server.support.repository.FaqDraftRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.nanacocoa.server.common.exception.ErrorCode.*;

@Service
@RequiredArgsConstructor
public class FaqDraftService {
    private static final Pattern NEW_ID = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");
    private static final TypeReference<List<Faq>> ENTRIES = new TypeReference<>() {};
    private final FaqCatalog catalog;
    private final FaqDraftRepository drafts;
    private final MemberRepository members;
    private final ObjectMapper json;

    @Transactional(readOnly = true)
    public FaqDraftView get(UserDetailsImpl user) {
        requireAdmin(user, null);
        return view(load(), catalog.entries());
    }

    @Transactional
    public FaqDraftView save(SaveFaqDraft request, String account, UserDetailsImpl user) {
        requireAdmin(user, account);
        List<Faq> published = catalog.entries();
        String catalogRevision = fingerprint(published);
        if (request.revision() == null || request.revision() < 0 || request.catalogRevision() == null) {
            throw new NanacocoaException(INVALID_REQUEST);
        }
        if (!catalogRevision.equals(request.catalogRevision())) throw new NanacocoaException(FAQ_DRAFT_CONFLICT);
        String contents = exportJson(validate(request.items(), published));

        var draft = drafts.findForUpdate(FaqDraft.SHARED_ID).orElseThrow(() -> new NanacocoaException(FAQ_UNAVAILABLE));
        if (draft.getRevision() != request.revision()) throw new NanacocoaException(FAQ_DRAFT_CONFLICT);
        draft.replace(catalogRevision, contents);
        return view(draft, published);
    }

    @Transactional(readOnly = true)
    public String export(Long revision, UserDetailsImpl user) {
        requireAdmin(user, null);
        var draft = load();
        var view = view(draft, catalog.entries());
        if (revision == null || view.revision() != revision || draft.getItemsJson() == null
                || !view.catalogRevision().equals(view.draftCatalogRevision())) {
            throw new NanacocoaException(FAQ_DRAFT_CONFLICT);
        }
        return exportJson(validate(view.items(), view.published()));
    }

    private FaqDraft load() {
        return drafts.findById(FaqDraft.SHARED_ID).orElseThrow(() -> new NanacocoaException(FAQ_UNAVAILABLE));
    }

    private FaqDraftView view(FaqDraft draft, List<Faq> published) {
        String currentRevision = fingerprint(published);
        if (draft.getItemsJson() == null) {
            return new FaqDraftView(draft.getRevision(), currentRevision, currentRevision, published, published);
        }
        try {
            List<Faq> items = json.readValue(draft.getItemsJson(), ENTRIES);
            if (!FaqCatalog.validEntries(items)) throw new NanacocoaException(FAQ_UNAVAILABLE);
            String basedOn = items.equals(published) ? currentRevision : draft.getCatalogRevision();
            return new FaqDraftView(draft.getRevision(), currentRevision, basedOn, items, published);
        } catch (JsonProcessingException invalid) {
            throw new NanacocoaException(FAQ_UNAVAILABLE);
        }
    }

    private List<Faq> validate(List<Faq> rows, List<Faq> published) {
        if (rows == null || rows.size() > 24 || !FaqCatalog.validEntries(rows)) {
            throw new NanacocoaException(FAQ_DRAFT_INVALID);
        }
        Map<String, Faq> originals = published.stream().collect(Collectors.toMap(Faq::id, Function.identity()));
        List<Faq> items = new ArrayList<>(rows.size());
        for (Faq row : rows) {
            Faq original = originals.remove(row.id());
            if (original == null && (row.id().length() > 64 || !NEW_ID.matcher(row.id()).matches())
                    || original != null && original.policyHref() != null && !original.policyHref().equals(row.policyHref())) {
                throw new NanacocoaException(FAQ_DRAFT_INVALID);
            }
            String question = row.question().strip();
            String answer = row.answer().strip();
            if (question.isEmpty() || answer.isEmpty() || question.length() > 120 || answer.length() > 1000) {
                throw new NanacocoaException(FAQ_DRAFT_INVALID);
            }
            items.add(new Faq(row.id(), question, answer, row.policyHref()));
        }
        if (!originals.isEmpty()) throw new NanacocoaException(FAQ_DRAFT_INVALID);
        return items;
    }

    private String fingerprint(List<Faq> items) {
        try {
            byte[] canonical = json.writeValueAsBytes(items);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical));
        } catch (JsonProcessingException | NoSuchAlgorithmException unavailable) {
            throw new NanacocoaException(FAQ_UNAVAILABLE);
        }
    }

    private String exportJson(List<Faq> items) {
        try {
            String contents = json.writerWithDefaultPrettyPrinter().writeValueAsString(items) + "\n";
            if (contents.getBytes(StandardCharsets.UTF_8).length > 60_000) throw new NanacocoaException(FAQ_DRAFT_INVALID);
            return contents;
        } catch (JsonProcessingException invalid) {
            throw new NanacocoaException(FAQ_DRAFT_INVALID);
        }
    }

    private void requireAdmin(UserDetailsImpl user, String account) {
        if (user == null || user.getMemberId() == null) throw new NanacocoaException(AUTHENTICATION_REQUIRED);
        var member = members.findById(user.getMemberId()).orElseThrow(() -> new NanacocoaException(AUTHENTICATION_REQUIRED));
        member.checkAdmin();
        if (account != null && !account.equals(member.checkoutAccount())) throw new NanacocoaException(SUPPORT_ACCOUNT_CHANGED);
    }
}
