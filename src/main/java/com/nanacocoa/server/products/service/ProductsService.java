package com.nanacocoa.server.products.service;

import com.nanacocoa.server.products.dto.reqeust.UpdateInventoryRequest;
import com.nanacocoa.server.common.exception.NanacocoaException;
import com.nanacocoa.server.common.userdetails.UserDetailsImpl;
import com.nanacocoa.server.member.entity.Member;
import com.nanacocoa.server.member.repository.MemberRepository;
import com.nanacocoa.server.products.config.RestockNotificationSettings;
import com.nanacocoa.server.products.dto.reqeust.RegisterProductsRequest;
import com.nanacocoa.server.products.dto.response.ProductsResponse;
import com.nanacocoa.server.products.dto.response.InventoryResponse;
import com.nanacocoa.server.products.dto.response.InventoryAdjustmentResponse;
import com.nanacocoa.server.products.entity.InventoryAdjustment;
import com.nanacocoa.server.products.entity.Products;
import com.nanacocoa.server.products.repository.InventoryAdjustmentRepository;
import com.nanacocoa.server.products.repository.ProductsRepository;
import com.nanacocoa.server.products.storage.ProductImageFormat;
import com.nanacocoa.server.products.storage.ProductImageStorage;
import com.nanacocoa.server.products.storage.ProductImageValidator;
import com.nanacocoa.server.products.storage.StoredProductImage;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static com.nanacocoa.server.common.exception.ErrorCode.ALREADY_EXIST_PRODUCTS;
import static com.nanacocoa.server.common.exception.ErrorCode.AUTHENTICATION_REQUIRED;
import static com.nanacocoa.server.common.exception.ErrorCode.INVALID_REQUEST;
import static com.nanacocoa.server.common.exception.ErrorCode.NOT_FOUND_PRODUCTS;

@Service
@AllArgsConstructor
public class ProductsService {
	private final ProductsRepository productsRepository;
	private final MemberRepository memberRepository;
	private final ProductImageStorage productImageStorage;
	private final ProductImageValidator productImageValidator;
	private final ProductDiscoveryService discovery;
	private final RestockEventRecorder restockEvents;
	private final RestockNotificationSettings restockSettings;
	private final InventoryAdjustmentRepository inventoryAdjustments;

	@Transactional
	public ProductsResponse registerProducts(RegisterProductsRequest request, UserDetailsImpl userDetails) {
		validateRegistration(request, userDetails);

		Products product = request.toProducts();
		if (request.getCategoryId() != null) product.assignCategory(discovery.validatedCategory(request.getCategoryId()));
		Products savedProduct = productsRepository.save(product);
		return ProductsResponse.from(savedProduct);
	}

	@Transactional
	public ProductsResponse registerProducts(
			RegisterProductsRequest request,
			MultipartFile image,
			UserDetailsImpl userDetails) {
		validateRegistration(request, userDetails);

		ProductImageFormat format = productImageValidator.validate(image);
		StoredProductImage storedImage = productImageStorage.upload(image, format);
		registerImageRollback(storedImage.objectKey());

		Products product = request.toProducts(storedImage.publicUrl());
		if (request.getCategoryId() != null) product.assignCategory(discovery.validatedCategory(request.getCategoryId()));
		Products savedProduct = productsRepository.saveAndFlush(product);
		return ProductsResponse.from(savedProduct);
	}

	@Transactional
	public InventoryResponse updateInventory(Long productId,
			UpdateInventoryRequest request, UserDetailsImpl userDetails) {
		Member operator = requireInventoryAdmin(userDetails);
		Products product = productsRepository.findByIdForUpdate(productId)
			.orElseThrow(() -> new NanacocoaException(NOT_FOUND_PRODUCTS));
		long previousStock = product.getStockQuantity();
		var previousStatus = product.getSaleStatus();
		product.updateInventory(request.stockQuantity(), request.saleStatus(), request.expectedVersion());
		restockEvents.recordIfAvailable(product, previousStock);
		if (previousStock != product.getStockQuantity() || previousStatus != product.getSaleStatus()) {
			inventoryAdjustments.save(new InventoryAdjustment(product, operator.getId(), previousStock,
				previousStatus, LocalDateTime.now(ZoneOffset.UTC)));
		}
		productsRepository.flush();
		return InventoryResponse.from(product);
	}

	@Transactional(readOnly = true)
	public List<InventoryResponse> getInventory(UserDetailsImpl userDetails) {
		requireInventoryAdmin(userDetails);
		return productsRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
			.map(InventoryResponse::from).toList();
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public InventoryResponse.InventoryPage searchInventory(String query, String availability, int page, int size,
			UserDetailsImpl userDetails) {
		requireInventoryAdmin(userDetails);
		String term = query.strip().toLowerCase(Locale.ROOT);
		if (term.length() > 255 || size < 1 || size > 100 || page < 0 || (long) page * size > Integer.MAX_VALUE
				|| availability != null && !Set.of("ON_SALE", "SOLD_OUT", "STOPPED").contains(availability)) {
			throw new NanacocoaException(INVALID_REQUEST);
		}
		var result = productsRepository.searchInventory(term, availability, PageRequest.of(page, size))
			.map(InventoryResponse::from);
		return new InventoryResponse.InventoryPage(result.getContent(), page, size,
			result.getTotalElements(), result.getTotalPages());
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public InventoryAdjustmentResponse.HistoryPage inventoryHistory(Long productId, int page, int size,
			UserDetailsImpl userDetails) {
		requireInventoryAdmin(userDetails);
		if (size < 1 || size > 100 || page < 0 || (long) page * size > Integer.MAX_VALUE) {
			throw new NanacocoaException(INVALID_REQUEST);
		}
		if (!productsRepository.existsById(productId)) throw new NanacocoaException(NOT_FOUND_PRODUCTS);
		var history = inventoryAdjustments.findByProductIdOrderByAdjustedAtDescIdDesc(productId, PageRequest.of(page, size))
			.map(InventoryAdjustmentResponse::from);
		return new InventoryAdjustmentResponse.HistoryPage(history.getContent(), page, size, history.getTotalElements(),
			history.getTotalPages());
	}

	private Member requireInventoryAdmin(UserDetailsImpl userDetails) {
		if (userDetails == null) throw new NanacocoaException(AUTHENTICATION_REQUIRED);
		Member member = memberRepository.findByEmail(userDetails.getUsername())
			.orElseThrow(() -> new NanacocoaException(AUTHENTICATION_REQUIRED));
		member.checkAdmin();
		return member;
	}

	private void validateRegistration(RegisterProductsRequest request, UserDetailsImpl userDetails) {
		if (userDetails == null) {
			throw new NanacocoaException(AUTHENTICATION_REQUIRED);
		}

		Member member = memberRepository.findByEmail(userDetails.getUsername()).orElseThrow(
				() -> new NanacocoaException(AUTHENTICATION_REQUIRED)
		);
		member.checkAdmin();

		if (productsRepository.existsByName(request.getName())) {
			throw new NanacocoaException(ALREADY_EXIST_PRODUCTS);
		}
	}

	private void registerImageRollback(String objectKey) {
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				if (status != STATUS_COMMITTED) {
					productImageStorage.delete(objectKey);
				}
			}
		});
	}

	@Transactional(readOnly = true)
	public List<ProductsResponse> getProducts() {
		return productsRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
				.map(ProductsResponse::from)
				.toList();
	}

	@Transactional(readOnly = true)
	public ProductsResponse getProduct(Long productId) {
		Products product = productsRepository.findById(productId).orElseThrow(
				() -> new NanacocoaException(NOT_FOUND_PRODUCTS)
		);
		return ProductsResponse.detail(product, restockSettings.enabled());
	}
}
