package com.nanacocoa.server.support.controller;

import com.nanacocoa.server.common.response.SuccessMessage;
import com.nanacocoa.server.common.userdetails.UserDetailsImpl;
import com.nanacocoa.server.support.dto.reqeust.SupportRequests.SaveFaqDraft;
import com.nanacocoa.server.support.dto.response.SupportResponses.FaqDraftView;
import com.nanacocoa.server.support.service.FaqDraftService;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/support/faq/draft")
@RequiredArgsConstructor
public class FaqDraftController {
    private final FaqDraftService drafts;

    @GetMapping
    public ResponseEntity<SuccessMessage<FaqDraftView>> get(@AuthenticationPrincipal UserDetailsImpl user) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new SuccessMessage<>("FAQ 초안 조회 성공", drafts.get(user)));
    }

    @PutMapping
    public ResponseEntity<SuccessMessage<FaqDraftView>> save(@RequestBody SaveFaqDraft input,
            @RequestHeader(value = "X-Checkout-Account", required = false) String account,
            @AuthenticationPrincipal UserDetailsImpl user) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new SuccessMessage<>("FAQ 초안 저장 성공", drafts.save(input, account, user)));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam Long revision, @AuthenticationPrincipal UserDetailsImpl user) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"faq.json\"")
                .body(drafts.export(revision, user).getBytes(StandardCharsets.UTF_8));
    }
}
