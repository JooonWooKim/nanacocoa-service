package com.nanacocoa.server.payment.controller;

import com.nanacocoa.server.common.response.SuccessMessage;
import com.nanacocoa.server.payment.dto.response.PaymentCheckoutStatusResponse;
import com.nanacocoa.server.payment.dto.response.PaymentClientConfigResponse;
import com.nanacocoa.server.payment.service.PaymentClientConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentClientConfigController {
	private final PaymentClientConfigService paymentClientConfigService;

	@GetMapping("/client-config")
	public ResponseEntity<SuccessMessage<PaymentClientConfigResponse>> getClientConfig() {
		PaymentClientConfigResponse response = paymentClientConfigService.getClientConfig();
		return ResponseEntity.ok(new SuccessMessage<>("결제설정조회성공", response));
	}

	@GetMapping("/checkout-status")
	public ResponseEntity<SuccessMessage<PaymentCheckoutStatusResponse>> getCheckoutStatus() {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(new SuccessMessage<>("결제설정상태조회성공", paymentClientConfigService.getCheckoutStatus()));
	}
}
