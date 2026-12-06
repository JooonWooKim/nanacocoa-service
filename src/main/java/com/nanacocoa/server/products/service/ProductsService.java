package com.nanacocoa.server.products.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.nanacocoa.server.products.dto.reqeust.InventoryCsvReconcileRequest;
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
import com.nanacocoa.server.products.dto.response.InventoryActivationCandidate;
import com.nanacocoa.server.products.dto.response.InventoryAcceptanceReconcileResponse;
import com.nanacocoa.server.products.dto.response.InventoryCsvReconcileResponse;
import com.nanacocoa.server.products.dto.response.InventoryCsvReconcileResponse.Reason;
import com.nanacocoa.server.products.dto.response.InventoryCsvReconcileResponse.Status;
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

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.nanacocoa.server.common.exception.ErrorCode.ALREADY_EXIST_PRODUCTS;
import static com.nanacocoa.server.common.exception.ErrorCode.AUTHENTICATION_REQUIRED;
import static com.nanacocoa.server.common.exception.ErrorCode.INVALID_REQUEST;
import static com.nanacocoa.server.common.exception.ErrorCode.NOT_FOUND_PRODUCTS;

@Service
@AllArgsConstructor
public class ProductsService {
	private static final int MAX_INVENTORY_CSV_FIELD_LENGTH = 64;
	private static final Pattern INVENTORY_CSV_INTEGER = Pattern.compile("[0-9]+");
	private static final Set<String> INVENTORY_AVAILABILITY = Set.of("ON_SALE", "SOLD_OUT", "STOPPED");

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
		return modifyInventory(productId, userDetails,
			product -> product.updateInventory(request.stockQuantity(), request.saleStatus(), request.expectedVersion()));
	}

	@Transactional
	public InventoryResponse activateInventorySale(Long productId, long expectedVersion, UserDetailsImpl userDetails) {
		return modifyInventory(productId, userDetails, product -> product.activateSale(expectedVersion));
	}

	private InventoryResponse modifyInventory(Long productId, UserDetailsImpl userDetails, Consumer<Products> change) {
		Member operator = requireInventoryAdmin(userDetails);
		Products product = productsRepository.findByIdForUpdate(productId)
			.orElseThrow(() -> new NanacocoaException(NOT_FOUND_PRODUCTS));
		long previousStock = product.getStockQuantity();
		var previousStatus = product.getSaleStatus();
		change.accept(product);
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
		String term = inventorySearchTerm(query, page, size);
		if (availability != null && !INVENTORY_AVAILABILITY.contains(availability)) {
			throw new NanacocoaException(INVALID_REQUEST);
		}
		var result = productsRepository.searchInventory(term, availability, PageRequest.of(page, size))
			.map(InventoryResponse::from);
		return new InventoryResponse.InventoryPage(result.getContent(), page, size,
			result.getTotalElements(), result.getTotalPages());
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public InventoryActivationCandidate.CandidatePage inventoryActivationCandidates(String query, int page, int size,
			UserDetailsImpl userDetails) {
		requireInventoryAdmin(userDetails);
		String term = inventorySearchTerm(query, page, size);
		var result = productsRepository.findActivationCandidates(term, PageRequest.of(page, size))
			.map(InventoryActivationCandidate::from);
		return new InventoryActivationCandidate.CandidatePage(result.getContent(), page, size,
			result.getTotalElements(), result.getTotalPages());
	}

	private static String inventorySearchTerm(String query, int page, int size) {
		String term = query.strip().toLowerCase(Locale.ROOT);
		if (term.length() > 255 || size < 1 || size > 100 || page < 0 || (long) page * size > Integer.MAX_VALUE) {
			throw new NanacocoaException(INVALID_REQUEST);
		}
		return term;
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

	@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
	public InventoryCsvReconcileResponse reconcileInventoryCsv(InventoryCsvReconcileRequest request,
			UserDetailsImpl userDetails) {
		requireInventoryAdmin(userDetails);
		var batch = loadInventoryCsv(request, false);
		var counts = new EnumMap<Status, Integer>(Status.class);
		for (Status status : Status.values()) counts.put(status, 0);
		var results = new ArrayList<InventoryCsvReconcileResponse.Row>(batch.rows().size());
		for (var row : batch.rows()) {
			var result = inventoryCsvResult(row, batch);
			counts.merge(result.status(), 1, Integer::sum);
			results.add(result);
		}
		return new InventoryCsvReconcileResponse(results, counts);
	}

	@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
	public InventoryAcceptanceReconcileResponse reconcileInventoryAcceptance(InventoryCsvReconcileRequest request,
			UserDetailsImpl userDetails) {
		requireInventoryAdmin(userDetails);
		var batch = loadInventoryCsv(request, true);
		Instant checkedAt = Instant.now();
		var counts = new EnumMap<InventoryAcceptanceReconcileResponse.Status, Integer>(InventoryAcceptanceReconcileResponse.Status.class);
		for (var status : InventoryAcceptanceReconcileResponse.Status.values()) counts.put(status, 0);
		var results = new ArrayList<InventoryAcceptanceReconcileResponse.Row>(batch.rows().size());
		for (var row : batch.rows()) {
			var result = inventoryAcceptanceResult(row, batch);
			counts.merge(result.status(), 1, Integer::sum);
			results.add(result);
		}
		return new InventoryAcceptanceReconcileResponse(checkedAt, results, counts);
	}

	private InventoryCsvBatch loadInventoryCsv(InventoryCsvReconcileRequest request, boolean checkAvailability) {
		var lineNumbers = new HashSet<Integer>();
		var occurrences = new HashMap<Long, Integer>();
		var rows = new ArrayList<InventoryCsvRow>(request.rows().size());
		for (var row : request.rows()) {
			JsonNode line = row.rowNumber();
			if (line == null || !line.isIntegralNumber() || !line.canConvertToInt()
					|| line.intValue() < 2 || !lineNumbers.add(line.intValue())) {
				throw new NanacocoaException(INVALID_REQUEST);
			}
			Long productId = inventoryCsvNumber(row.productId(), 1, Long.MAX_VALUE);
			Long quantity = inventoryCsvNumber(row.stockQuantity(), 0, UpdateInventoryRequest.MAX_STOCK_QUANTITY);
			String availability = checkAvailability ? inventoryCsvText(row.expectedAvailability()) : null;
			if (availability != null && !INVENTORY_AVAILABILITY.contains(availability)) availability = null;
			rows.add(new InventoryCsvRow(line.intValue(), productId, quantity, availability));
			if (productId != null) occurrences.merge(productId, 1, Integer::sum);
		}

		var ids = rows.stream().filter(row -> row.productId() != null && row.stockQuantity() != null
			&& occurrences.get(row.productId()) == 1 && (!checkAvailability || row.acceptanceError() == null))
			.map(InventoryCsvRow::productId).toList();
		Map<Long, Products> currentProducts = ids.isEmpty() ? Map.of() : productsRepository.findAllById(ids).stream()
			.collect(Collectors.toMap(Products::getId, product -> product));

		rows.sort(Comparator.comparingInt(InventoryCsvRow::rowNumber));
		return new InventoryCsvBatch(rows, occurrences, currentProducts);
	}

	private static String inventoryCsvText(JsonNode field) {
		if (field == null || field.isNull()) return null;
		if (!field.isTextual() || field.textValue().length() > MAX_INVENTORY_CSV_FIELD_LENGTH) {
			throw new NanacocoaException(INVALID_REQUEST);
		}
		return field.textValue().strip();
	}

	private static Long inventoryCsvNumber(JsonNode field, long min, long max) {
		String text = inventoryCsvText(field);
		if (text == null || !INVENTORY_CSV_INTEGER.matcher(text).matches()) return null;
		try {
			long value = Long.parseLong(text);
			return value >= min && value <= max ? value : null;
		} catch (NumberFormatException ignored) {
			return null;
		}
	}

	private static InventoryCsvReconcileResponse.Row inventoryCsvResult(InventoryCsvRow row, InventoryCsvBatch batch) {
		Long productId = row.productId();
		if (productId == null) return row.result(Status.INVALID_FIELDS, Reason.INVALID_PRODUCT_ID, null);
		if (batch.isDuplicate(productId)) return row.result(Status.DUPLICATE_PRODUCT, null, null);
		if (row.stockQuantity() == null) return row.result(Status.INVALID_FIELDS, Reason.INVALID_STOCK_QUANTITY, null);
		Products current = batch.currentProducts().get(productId);
		if (current == null) return row.result(Status.PRODUCT_NOT_FOUND, null, null);
		return row.result(row.stockQuantity() == current.getStockQuantity() ? Status.MATCHED : Status.MISMATCHED, null, current);
	}

	private static InventoryAcceptanceReconcileResponse.Row inventoryAcceptanceResult(InventoryCsvRow row, InventoryCsvBatch batch) {
		if (batch.isDuplicate(row.productId())) {
			return row.acceptanceResult(InventoryAcceptanceReconcileResponse.Status.DUPLICATE_PRODUCT, null, null);
		}
		var error = row.acceptanceError();
		if (error != null) return row.acceptanceResult(InventoryAcceptanceReconcileResponse.Status.INVALID_FIELDS, error, null);
		Products current = batch.currentProducts().get(row.productId());
		if (current == null) return row.acceptanceResult(InventoryAcceptanceReconcileResponse.Status.PRODUCT_NOT_FOUND, null, null);
		boolean stockMatches = row.stockQuantity() == current.getStockQuantity();
		boolean stateMatches = row.expectedAvailability().equals(current.getAvailability());
		if (stockMatches) {
			var status = stateMatches ? InventoryAcceptanceReconcileResponse.Status.MATCHED
				: InventoryAcceptanceReconcileResponse.Status.AVAILABILITY_MISMATCH;
			return row.acceptanceResult(status, null, current);
		}
		var status = stateMatches ? InventoryAcceptanceReconcileResponse.Status.STOCK_MISMATCH
			: InventoryAcceptanceReconcileResponse.Status.STOCK_AND_AVAILABILITY_MISMATCH;
		return row.acceptanceResult(status, null, current);
	}

	private record InventoryCsvBatch(List<InventoryCsvRow> rows, Map<Long, Integer> occurrences,
			Map<Long, Products> currentProducts) {
		boolean isDuplicate(Long productId) {
			return productId != null && occurrences.get(productId) > 1;
		}
	}

	private record InventoryCsvRow(int rowNumber, Long productId, Long stockQuantity, String expectedAvailability) {
		InventoryCsvReconcileResponse.Row result(Status status, Reason reason, Products product) {
			Long current = product == null ? null : product.getStockQuantity();
			Long difference = current == null ? null : stockQuantity - current;
			boolean mismatch = status == Status.MISMATCHED;
			return new InventoryCsvReconcileResponse.Row(rowNumber, productId == null ? null : productId.toString(),
				stockQuantity, current, difference, status, reason,
				mismatch ? Long.toString(product.getStockVersion()) : null, mismatch ? product.getSaleStatus() : null);
		}

		InventoryAcceptanceReconcileResponse.Reason acceptanceError() {
			if (productId == null) return InventoryAcceptanceReconcileResponse.Reason.INVALID_PRODUCT_ID;
			if (stockQuantity == null) return InventoryAcceptanceReconcileResponse.Reason.INVALID_STOCK_QUANTITY;
			if (expectedAvailability == null) return InventoryAcceptanceReconcileResponse.Reason.INVALID_EXPECTED_AVAILABILITY;
			if (("ON_SALE".equals(expectedAvailability) && stockQuantity == 0)
					|| ("SOLD_OUT".equals(expectedAvailability) && stockQuantity > 0)) {
				return InventoryAcceptanceReconcileResponse.Reason.INCONSISTENT_EXPECTATION;
			}
			return null;
		}

		InventoryAcceptanceReconcileResponse.Row acceptanceResult(InventoryAcceptanceReconcileResponse.Status status,
				InventoryAcceptanceReconcileResponse.Reason reason, Products current) {
			return new InventoryAcceptanceReconcileResponse.Row(rowNumber, productId == null ? null : productId.toString(),
				stockQuantity, expectedAvailability, current == null ? null : current.getStockQuantity(),
				current == null ? null : current.getAvailability(), status, reason);
		}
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
