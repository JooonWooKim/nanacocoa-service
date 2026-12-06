package com.nanacocoa.server.products.controller;

import org.springframework.web.bind.annotation.PutMapping;
import com.nanacocoa.server.products.dto.reqeust.ActivateInventorySaleRequest;
import com.nanacocoa.server.products.dto.reqeust.InventoryCsvReconcileRequest;
import com.nanacocoa.server.products.dto.reqeust.UpdateInventoryRequest;
import com.nanacocoa.server.common.response.SuccessMessage;
import com.nanacocoa.server.common.userdetails.UserDetailsImpl;
import com.nanacocoa.server.products.dto.reqeust.RegisterProductsRequest;
import com.nanacocoa.server.products.dto.response.ProductsResponse;
import com.nanacocoa.server.products.dto.response.InventoryResponse;
import com.nanacocoa.server.products.dto.response.InventoryAdjustmentResponse;
import com.nanacocoa.server.products.dto.response.InventoryActivationCandidate;
import com.nanacocoa.server.products.dto.response.InventoryAcceptanceReconcileResponse;
import com.nanacocoa.server.products.dto.response.InventoryCsvReconcileResponse;
import com.nanacocoa.server.products.service.ProductsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductsController {
	private final ProductsService productsService;

	@PostMapping(value = {"", "/"}, consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<SuccessMessage<ProductsResponse>> registerProducts(
			@Valid @RequestBody RegisterProductsRequest request,
			@AuthenticationPrincipal UserDetailsImpl userDetails) {
		ProductsResponse response = productsService.registerProducts(request, userDetails);
		return new ResponseEntity<>(new SuccessMessage<>("상품등록성공", response), HttpStatus.CREATED);
	}

	@PostMapping(value = {"", "/"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<SuccessMessage<ProductsResponse>> registerProductsWithImage(
			@Valid @RequestPart("product") RegisterProductsRequest request,
			@RequestPart("image") MultipartFile image,
			@AuthenticationPrincipal UserDetailsImpl userDetails) {
		ProductsResponse response = productsService.registerProducts(request, image, userDetails);
		return new ResponseEntity<>(new SuccessMessage<>("상품등록성공", response), HttpStatus.CREATED);
	}

	@PutMapping("/{productId}/inventory")
	public ResponseEntity<SuccessMessage<InventoryResponse>> updateInventory(
			@PathVariable Long productId,
			@Valid @RequestBody UpdateInventoryRequest request,
			@AuthenticationPrincipal UserDetailsImpl userDetails) {
		return ResponseEntity.ok(new SuccessMessage<>("재고변경성공", productsService.updateInventory(productId, request, userDetails)));
	}

	@PostMapping(value = "/{productId}/inventory/activate", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<SuccessMessage<InventoryResponse>> activateInventorySale(@PathVariable Long productId,
			@Valid @RequestBody ActivateInventorySaleRequest request, @AuthenticationPrincipal UserDetailsImpl userDetails) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new SuccessMessage<>("판매활성화성공",
			productsService.activateInventorySale(productId, request.expectedVersion(), userDetails)));
	}

	@GetMapping("/{productId}/inventory/history")
	public ResponseEntity<SuccessMessage<InventoryAdjustmentResponse.HistoryPage>> inventoryHistory(
			@PathVariable Long productId, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size, @AuthenticationPrincipal UserDetailsImpl userDetails) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new SuccessMessage<>("재고조정이력조회성공",
			productsService.inventoryHistory(productId, page, size, userDetails)));
	}

	@GetMapping("/inventory")
	public ResponseEntity<SuccessMessage<List<InventoryResponse>>> getInventory(
			@AuthenticationPrincipal UserDetailsImpl userDetails) {
		return ResponseEntity.ok(new SuccessMessage<>("재고조회성공", productsService.getInventory(userDetails)));
	}

	@GetMapping("/inventory/search")
	public ResponseEntity<SuccessMessage<InventoryResponse.InventoryPage>> searchInventory(
			@RequestParam(defaultValue = "") String q,
			@RequestParam(required = false) String availability,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "24") int size,
			@AuthenticationPrincipal UserDetailsImpl userDetails) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new SuccessMessage<>("재고검색성공",
			productsService.searchInventory(q, availability, page, size, userDetails)));
	}

	@GetMapping("/inventory/activation-candidates")
	public ResponseEntity<SuccessMessage<InventoryActivationCandidate.CandidatePage>> inventoryActivationCandidates(
			@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "24") int size, @AuthenticationPrincipal UserDetailsImpl userDetails) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new SuccessMessage<>("판매활성화대상조회성공",
			productsService.inventoryActivationCandidates(q, page, size, userDetails)));
	}

	@PostMapping(value = "/inventory/csv-reconcile", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<SuccessMessage<InventoryCsvReconcileResponse>> reconcileInventoryCsv(
			@Valid @RequestBody InventoryCsvReconcileRequest request,
			@AuthenticationPrincipal UserDetailsImpl userDetails) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new SuccessMessage<>("실재고대조성공",
			productsService.reconcileInventoryCsv(request, userDetails)));
	}

	@PostMapping(value = "/inventory/acceptance-reconcile", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<SuccessMessage<InventoryAcceptanceReconcileResponse>> reconcileInventoryAcceptance(
			@Valid @RequestBody InventoryCsvReconcileRequest request,
			@AuthenticationPrincipal UserDetailsImpl userDetails) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new SuccessMessage<>("재고판매인수대조성공",
			productsService.reconcileInventoryAcceptance(request, userDetails)));
	}

	@GetMapping({"", "/"})
	public ResponseEntity<SuccessMessage<List<ProductsResponse>>> getProducts() {
		List<ProductsResponse> response = productsService.getProducts();
		return new ResponseEntity<>(new SuccessMessage<>("상품목록조회성공", response), HttpStatus.OK);
	}

	@GetMapping("/{productId}")
	public ResponseEntity<SuccessMessage<ProductsResponse>> getProduct(@PathVariable Long productId) {
		ProductsResponse response = productsService.getProduct(productId);
		return new ResponseEntity<>(new SuccessMessage<>("상품조회성공", response), HttpStatus.OK);
	}
}
