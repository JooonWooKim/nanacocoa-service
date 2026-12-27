package com.nanacocoa.server.order.service;

import com.nanacocoa.server.cart.service.CartCheckoutService;
import com.nanacocoa.server.common.exception.NanacocoaException;
import com.nanacocoa.server.common.userdetails.UserDetailsImpl;
import com.nanacocoa.server.member.entity.Member;
import com.nanacocoa.server.member.repository.MemberRepository;
import com.nanacocoa.server.order.config.CheckoutIntakeProperties;
import com.nanacocoa.server.order.config.CheckoutShippingProperties;
import com.nanacocoa.server.order.dto.reqeust.CreateOrderRequest;
import com.nanacocoa.server.order.dto.reqeust.OrderItemRequest;
import com.nanacocoa.server.order.dto.response.OrderResponse;
import com.nanacocoa.server.order.entity.Order;
import com.nanacocoa.server.order.repository.OrderRepository;
import com.nanacocoa.server.payment.repository.PaymentCancellationRepository;
import com.nanacocoa.server.payment.repository.PaymentRepository;
import com.nanacocoa.server.products.entity.Products;
import com.nanacocoa.server.products.repository.ProductsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static com.nanacocoa.server.common.exception.ErrorCode.AUTHENTICATION_REQUIRED;
import static com.nanacocoa.server.common.exception.ErrorCode.INVALID_ORDER_ITEMS;
import static com.nanacocoa.server.common.exception.ErrorCode.ORDER_SHIPPING_FEE_CHANGED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {
	private static final String KEY = "cb4d6f79-9d52-49fb-b32b-6cd48faf3be9";
	@Mock
	private OrderRepository orderRepository;
	@Mock
	private ProductsRepository productsRepository;
	@Mock
	private MemberRepository memberRepository;

	@Mock
	private PaymentRepository paymentRepository;
	@Mock
	private PaymentCancellationRepository paymentCancellationRepository;

	@Mock
	private ShippingService shippingService;
	@Mock
	private CartCheckoutService cartCheckout;
	private OrderService orderService;
	private final CheckoutShippingProperties checkoutShipping = new CheckoutShippingProperties();
	private Member member;
	private UserDetailsImpl userDetails;

	@BeforeEach
	void setUp() {
		orderService = new OrderService(cartCheckout, orderRepository, productsRepository, memberRepository,
				new OrderInventoryService(productsRepository, org.mockito.Mockito.mock(com.nanacocoa.server.order.repository.ReturnRequestRepository.class), new com.nanacocoa.server.order.config.ReturnPolicy(), org.mockito.Mockito.mock(com.nanacocoa.server.products.service.RestockEventRecorder.class)), paymentRepository, paymentCancellationRepository, shippingService, org.mockito.Mockito.mock(ReturnRequestService.class), checkoutShipping, new CheckoutIntakeProperties());
		member = Member.builder()
				.email("buyer@example.com")
				.name("구매자")
				.password("encoded")
				.build();
		userDetails = new UserDetailsImpl(member.getId(), member.getEmail(), member.getAuthenticationGeneration());
	}

	@Test
	void storesOneShippingFeeAndReplaysTheSameAmountAfterTheFeeChanges() {
		checkoutShipping.setFlatFeeWon(3_000L);
		assertThat(orderService.checkoutFee(userDetails).shippingFee()).isEqualTo(3_000L);
		Products cocoa = product("코코아", 41_000L);
		setId(cocoa, 1L);
		when(memberRepository.findByEmailForUpdate(member.getEmail())).thenReturn(Optional.of(member));
		when(productsRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(cocoa));
		var saved = ArgumentCaptor.forClass(Order.class);
		when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));
		var request = new CreateOrderRequest("구매자", "010-0000-0000", "테스트 주소", null,
				List.of(new OrderItemRequest(1L, 2)), null, 3_000L);

		var created = orderService.createOrder(request, KEY, null, userDetails);
		assertThat(created.order().getTotalAmount()).isEqualTo(85_000L);
		assertThat(created.order().getShippingFee()).isEqualTo(3_000L);
		verify(orderRepository).saveAndFlush(saved.capture());

		checkoutShipping.setFlatFeeWon(4_000L);
		when(orderRepository.findByMemberIdAndSubmissionKey(member.getId(), KEY)).thenReturn(Optional.of(saved.getValue()));
		when(cartCheckout.matches(saved.getValue(), request)).thenReturn(true);
		var replay = orderService.createOrder(request, KEY, null, userDetails);
		assertThat(replay.created()).isFalse();
		assertThat(replay.order().getOrderId()).isEqualTo(created.order().getOrderId());
		assertThat(replay.order().getTotalAmount()).isEqualTo(85_000L);
		assertThat(replay.order().getShippingFee()).isEqualTo(3_000L);
		verify(productsRepository).findByIdForUpdate(1L);
	}

	@Test
	void rejectsMissingOrStaleShippingFeeBeforeTakingStock() {
		checkoutShipping.setFlatFeeWon(3_000L);
		when(memberRepository.findByEmailForUpdate(member.getEmail())).thenReturn(Optional.of(member));
		var locked = product("코코아", 41_000L);
		when(productsRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(locked));
		var items = List.of(new OrderItemRequest(1L, 2));
		var missing = new CreateOrderRequest("구매자", "010-0000-0000", "테스트 주소", null, items);
		var stale = new CreateOrderRequest("구매자", "010-0000-0000", "테스트 주소", null, items, null, 1_000L);

		for (var request : List.of(missing, stale)) {
			assertThatThrownBy(() -> orderService.createOrder(request, KEY, null, userDetails))
					.isInstanceOfSatisfying(NanacocoaException.class,
							error -> assertThat(error.getErrorCode()).isEqualTo(ORDER_SHIPPING_FEE_CHANGED));
		}
		assertThat(locked.getReservedQuantity()).isZero();
		verify(orderRepository, never()).saveAndFlush(any(Order.class));
	}

	@org.junit.jupiter.params.ParameterizedTest
	@org.junit.jupiter.params.provider.CsvSource({"17999,3000", "18000,0", "18001,0"})
	void calculatesFeeFromLockedSubtotalAndRejectsStaleFee(long extra, long fee) {
		checkoutShipping.setFlatFeeWon(3_000L);
		checkoutShipping.setFreeShippingThresholdWon(100_000L);
		var cocoa = product("코코아", 41_000L);
		var cake = product("케이크", extra);
		setId(cocoa, 1L);
		setId(cake, 2L);
		when(memberRepository.findByEmailForUpdate(member.getEmail())).thenReturn(Optional.of(member));
		when(productsRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(cocoa));
		when(productsRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(cake));
		var items = List.of(new OrderItemRequest(1L, 2), new OrderItemRequest(2L, 1));
		var stale = new CreateOrderRequest("구매자", "010-0000-0000", "테스트 주소", null, items, null, 3000L - fee);
		assertThatThrownBy(() -> orderService.createOrder(stale, KEY, null, userDetails))
				.isInstanceOfSatisfying(NanacocoaException.class,
						error -> assertThat(error.getErrorCode()).isEqualTo(ORDER_SHIPPING_FEE_CHANGED));
		assertThat(cocoa.getReservedQuantity()).isZero();
		var current = new CreateOrderRequest("구매자", "010-0000-0000", "테스트 주소", null, items, null, fee);
		var order = orderService.createOrder(current, KEY, null, userDetails).order();
		assertThat(order.getShippingFee()).isEqualTo(fee);
		assertThat(order.getTotalAmount()).isEqualTo(82_000L + extra + fee);
	}

	@Test
	void rejectsOverflowBeforeReservingStock() {
		when(memberRepository.findByEmailForUpdate(member.getEmail())).thenReturn(Optional.of(member));
		var huge = product("코코아", Long.MAX_VALUE);
		when(productsRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(huge));
		when(productsRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(product("케이크", 1)));
		for (var items : List.of(List.of(new OrderItemRequest(1L, 2)),
				List.of(new OrderItemRequest(1L, 1), new OrderItemRequest(2L, 1)))) {
			assertThatThrownBy(() -> orderService.createOrder(request(null, items), KEY, null, userDetails))
					.isInstanceOfSatisfying(NanacocoaException.class, error -> assertThat(error.getErrorCode())
							.isEqualTo(com.nanacocoa.server.common.exception.ErrorCode.ORDER_AMOUNT_OVERFLOW));
		}
		assertThat(huge.getReservedQuantity()).isZero();
	}

	@Test
	void createsMultiItemOrderUsingServerPrices() {
		Products cocoa = product("코코아", 12000L);
		Products cake = product("케이크", 18000L);
		setId(cocoa, 1L);
		setId(cake, 2L);
		when(memberRepository.findByEmailForUpdate(member.getEmail())).thenReturn(Optional.of(member));
		when(productsRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(cocoa));
		when(productsRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(cake));
		when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

		OrderResponse response = orderService.createOrder(
				request(
						"문 앞에 놓아주세요.",
						List.of(new OrderItemRequest(1L, 2), new OrderItemRequest(2L, 1))
				),
				KEY, null, userDetails
		).order();

		assertThat(response.getOrderId()).startsWith("NC_");
		assertThat(response.getRecipientName()).isEqualTo("구매자");
		assertThat(response.getPhoneNumber()).isEqualTo("010-1234-5678");
		assertThat(response.getShippingAddress()).isEqualTo("서울시 성동구 성수동");
		assertThat(response.getCustomerRequest()).isEqualTo("문 앞에 놓아주세요.");
		assertThat(response.getTotalAmount()).isEqualTo(42000L);
		assertThat(response.getItems()).hasSize(2);
		assertThat(response.getItems().get(0).getUnitPrice()).isEqualTo(12000L);
	}

	@Test
	void rejectsDuplicateProductIdsBeforeRepositoryLookup() {
		when(memberRepository.findByEmailForUpdate(member.getEmail())).thenReturn(Optional.of(member));
		CreateOrderRequest request = request(
				null,
				List.of(new OrderItemRequest(1L, 1), new OrderItemRequest(1L, 2))
		);

		assertThatThrownBy(() -> orderService.createOrder(request, KEY, null, userDetails))
				.isInstanceOfSatisfying(NanacocoaException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(INVALID_ORDER_ITEMS));

		verify(productsRepository, never()).findByIdForUpdate(any());
	}

	@Test
	void rejectsOrderWhenRequestedProductDoesNotExist() {
		when(memberRepository.findByEmailForUpdate(member.getEmail())).thenReturn(Optional.of(member));
		when(productsRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> orderService.createOrder(
				request(null, List.of(new OrderItemRequest(999L, 1))),
				KEY, null, userDetails
		))
				.isInstanceOfSatisfying(NanacocoaException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(INVALID_ORDER_ITEMS));

		verify(orderRepository, never()).save(any());
	}

	@Test
	void requiresAuthenticatedMember() {
		CreateOrderRequest request = request(null, List.of(new OrderItemRequest(1L, 1)));

		assertThatThrownBy(() -> orderService.createOrder(request, KEY, null, null))
				.isInstanceOfSatisfying(NanacocoaException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(AUTHENTICATION_REQUIRED));
	}

	@Test
	void storesNullWhenOptionalCustomerRequestIsBlank() {
		Products product = product("코코아", 12000L);
		setId(product, 1L);
		when(memberRepository.findByEmailForUpdate(member.getEmail())).thenReturn(Optional.of(member));
		when(productsRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(product));
		when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

		OrderResponse response = orderService.createOrder(
				request("   ", List.of(new OrderItemRequest(1L, 1))),
				KEY, null, userDetails
		).order();

		assertThat(response.getCustomerRequest()).isNull();
	}

	private CreateOrderRequest request(String customerRequest, List<OrderItemRequest> items) {
		return new CreateOrderRequest(
				" 구매자 ",
				" 010-1234-5678 ",
				" 서울시 성동구 성수동 ",
				customerRequest,
				items
		);
	}

	private Products product(String name, long price) {
		Products product = Products.builder()
				.name(name)
				.price(price)
				.summary("요약")
				.detailTitle("상세")
				.description("설명")
				.build();
		product.updateInventory(10, com.nanacocoa.server.products.entity.SaleStatus.ON_SALE, 0);
		return product;
	}

	private void setId(Products product, Long id) {
		product.setId(id);
	}
}
